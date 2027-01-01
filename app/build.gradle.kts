import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/*
 * Clave de Telegram escondida como en ARVIKO Shop: mismo método, con la clave propia de ARVIKO Music.
 * Si el archivo falta o está mal la compilación se para: nunca se usa la de Shop.
 * Solo con -Parviko.claveOficial=true. Se lee de ~/.config/arviko/telegram.properties (fuera del proyecto),
 * se enmascara con un flujo aleatorio distinto en cada compilación y va solo en la biblioteca nativa arvk.
 */
val claveOficialActiva = providers.gradleProperty("arviko.claveOficial").orNull == "true"
val archivoClaveOficial = File(System.getProperty("user.home"), ".config/arviko/telegram.properties")

/*
 * Solo para probar Telegram en Waydroid (-Parviko.waydroid=true): añade la TDLib de PC, que vive fuera de tdlib/libs.
 * Esa APK lleva la clave de Telegram en texto: no debe salir de la laptop. Por eso solo existe en depuración
 * y, al pedirla, la variante de publicar se apaga.
 */
val pruebaWaydroid = providers.gradleProperty("arviko.waydroid").orNull == "true"
val carpetaWaydroid = rootProject.file("prueba-waydroid")
if (pruebaWaydroid) {
    if (claveOficialActiva) throw GradleException("arviko.waydroid y arviko.claveOficial no van juntas.")
    val td = carpetaWaydroid.resolve("x86_64/libtdjni.so")
    if (!td.isFile) throw GradleException("Falta prueba-waydroid/x86_64/libtdjni.so")
    val huella = MessageDigest.getInstance("SHA-256").digest(td.readBytes()).joinToString("") { "%02x".format(it) }
    if (huella != "72dc635905fd2bd997c96492070de8e9ecb0910814663651b0a064fc5abe354f")
        throw GradleException("prueba-waydroid/x86_64/libtdjni.so no es la biblioteca esperada.")
}

abstract class GenerarClaveNativa : DefaultTask() {
    // Interno: como entrada normal, Gradle podría escribir la clave en sus registros e informes.
    @get:Internal abstract val contenido: Property<String>
    @get:OutputDirectory abstract val salida: DirectoryProperty

    @TaskAction fun generar() {
        val dir = salida.get().asFile
        dir.mkdirs()
        val p = Properties()
        contenido.orNull?.let { p.load(it.reader()) }
        val id = p.getProperty("api_id")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        val hash = p.getProperty("api_hash")?.trim()?.lowercase()?.takeIf { Regex("[0-9a-f]{32}").matches(it) }
        if (id == null || hash == null)
            throw GradleException("Falta o está mal ~/.config/arviko/telegram.properties (api_id=números, api_hash=32 hex).")
        val azar = SecureRandom()
        val s = azar.nextInt(); var t = azar.nextInt()
        while (s xor t == 0) t = azar.nextInt()
        var x = s xor t
        fun siguiente(): Int { x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5); return x }
        val bytes = hash.toByteArray()
        val orden = bytes.indices.toList().shuffled(azar)
        val valores = orden.map { ((bytes[it].toInt() and 0xff) xor (siguiente() and 0xff)) }
        val idMasc = id xor siguiente()
        fun hex(v: Int) = "0x" + Integer.toHexString(v) + "u"
        dir.resolve("clave.h").writeText("""
            /* Generado al compilar. NUNCA se guarda en el proyecto. */
            #define ARVK_N ${bytes.size}
            #define ARVK_S ${hex(s)}
            #define ARVK_T ${hex(t)}
            #define ARVK_I ${hex(idMasc)}
            static const uint8_t ARVK_P[${bytes.size}] = {${orden.joinToString(",")}};
            static const uint8_t ARVK_V[${bytes.size}] = {${valores.joinToString(",")}};
        """.trimIndent() + "\n")
    }
}

val generarClaveNativa = tasks.register<GenerarClaveNativa>("generarClaveNativa") {
    if (claveOficialActiva) contenido.set(providers.fileContents(objects.fileProperty().fileValue(archivoClaveOficial)).asText)
    salida.set(layout.buildDirectory.dir("generated/arviko/cpp"))
    outputs.upToDateWhen { false }
}
tasks.matching { it.name.startsWith("configureCMake") || it.name.startsWith("buildCMake") }.configureEach { dependsOn(generarClaveNativa) }

android {
    namespace = "org.arviko.music"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        // Nombre interno definitivo (21 dic 2026): no cambiarlo nunca o el teléfono la verá como otra app.
        applicationId = "app.arviko.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 120
        versionName = "0.14.1"

        val locales = Properties().apply {
            providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull?.let { load(it.reader()) }
        }
        // Con la clave escondida en la biblioteca nativa, la clave en texto no entra en la APK.
        val apiId = if (claveOficialActiva) 0 else locales.getProperty("telegram.api_id")?.trim()?.toIntOrNull() ?: 0
        val apiHash = if (claveOficialActiva) "" else locales.getProperty("telegram.api_hash")?.trim().orEmpty().filter { it.isLetterOrDigit() }
        buildConfigField("boolean", "TG_OFICIAL", claveOficialActiva.toString())
        buildConfigField("int", "TG_API_ID", apiId.toString())
        buildConfigField("String", "TG_API_HASH", "\"$apiHash\"")

        val abis = (if (pruebaWaydroid) "x86_64" else providers.gradleProperty("arviko.abis").orNull ?: "arm64-v8a,armeabi-v7a")
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
        ndk { abiFilters += abis }
    }
    // Los textos de la app están en español; los de las bibliotecas venían en 80 idiomas más.
    androidResources { localeFilters += listOf("es") }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    sourceSets {
        getByName("main") {
            java.srcDir(rootProject.file("tdlib/java"))
            jniLibs.srcDir(rootProject.file("tdlib/libs"))
        }
        if (pruebaWaydroid) getByName("debug") { jniLibs.srcDir(carpetaWaydroid) }
    }
    // Llave de firma de ARVIKO Music. Vive FUERA del proyecto y se crea con herramientas/crear-llave-firma.sh.
    // ~/.config/arviko/firma-music.properties (storeFile, keyAlias y, si se quiere, storePassword);
    // la variable ARVIKO_MUSIC_CLAVE gana al archivo. Sin llave, la release se firma con la de depuración (solo pruebas).
    val firma = Properties().apply {
        val archivo = File(System.getProperty("user.home"), ".config/arviko/firma-music.properties")
        providers.fileContents(objects.fileProperty().fileValue(archivo)).asText.orNull?.let { load(it.reader()) }
    }
    val almacenFirma = firma.getProperty("storeFile")
    val claveFirma = providers.environmentVariable("ARVIKO_MUSIC_CLAVE").orNull ?: firma.getProperty("storePassword")
    val hayFirma = !almacenFirma.isNullOrBlank() && !claveFirma.isNullOrBlank() && File(almacenFirma).isFile
    signingConfigs {
        if (hayFirma) create("definitiva") {
            storeFile = File(almacenFirma!!)
            storePassword = claveFirma
            keyAlias = firma.getProperty("keyAlias", "arviko-music")
            keyPassword = firma.getProperty("keyPassword") ?: claveFirma
        }
    }
    buildTypes {
        // La de depuración se instala aparte y no choca con la de verdad.
        debug { applicationIdSuffix = ".prueba" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            versionNameSuffix = if (hayFirma) "" else "-sin-llave"
            signingConfig = signingConfigs.getByName(if (hayFirma) "definitiva" else "debug")
        }
    }
    if (claveOficialActiva) {
        ndkVersion = "28.2.13676358"
        externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
        defaultConfig { externalNativeBuild { cmake {
            arguments += "-DARVIKO_GEN=" + layout.buildDirectory.dir("generated/arviko/cpp").get().asFile.absolutePath
        } } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources.excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
        // libtdjni.so pesa ~38 MB en dos ABIs; comprimida en el APK la descarga baja a la mitad (se extrae al instalar).
        jniLibs.useLegacyPackaging = true
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { if (pruebaWaydroid) it.enable = false }
}

composeCompiler { includeComposeMappingFile = false }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.work.runtime)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Robolectric con Android 16 (SDK 36) necesita Java 21 para las pruebas (igual que en Shop y Connect); la compilación sigue con el JDK 17.
val java21 = File("/usr/lib/jvm/java-21-openjdk-amd64/bin/java")
tasks.withType<Test>().configureEach {
    if (java21.exists()) executable = java21.path
    maxHeapSize = "1g"
}
