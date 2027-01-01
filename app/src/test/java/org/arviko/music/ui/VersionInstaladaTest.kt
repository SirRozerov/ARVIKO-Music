package org.arviko.music.ui

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import org.arviko.music.acerca.Actualizacion
import org.arviko.music.acerca.Enlaces
import org.arviko.music.acerca.EstadoActualizacion
import org.arviko.music.acerca.VersionNueva
import org.arviko.music.acerca.VersionPublicada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers

private const val INSTALADA = 120

abstract class VersionInstaladaPruebas {
    protected val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun instalar() {
        app.getSharedPreferences("version_nueva", Context.MODE_PRIVATE).edit().clear().commit()
        @Suppress("DEPRECATION")
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply { versionCode = INSTALADA; versionName = "0.14.1" }
    }

    private fun publicada(codigo: Int) = """{"versionCode":$codigo,"versionName":"0.$codigo","url":"${Enlaces.PREFIJOS_DESCARGA.first()}m.apk","sha256":"${"a".repeat(64)}"}"""
    private fun respuesta(codigo: Int, instalada: Int?) = Actualizacion.interpretar(200, publicada(codigo), instalada)
    private fun guardar(codigo: Int) = VersionNueva.guardar(app, VersionPublicada(codigo, "0.$codigo", Enlaces.PREFIJOS_DESCARGA.first() + "m.apk", "", "a".repeat(64)))

    @Test fun seLeeLaVersion() {
        assertEquals(INSTALADA, codigoInstalado(app))
        assertEquals("0.14.1 (120)", versionInstalada(app))
    }

    @Test fun conLaMismaVersionNoHayAviso() {
        guardar(INSTALADA)
        assertNull(VersionNueva.pendiente(app, codigoInstalado(app)))
        assertEquals(EstadoActualizacion.AlDia, respuesta(INSTALADA, codigoInstalado(app)))
    }

    @Test fun conUnaVersionMayorHayAviso() {
        guardar(INSTALADA + 1)
        assertEquals("0.121", VersionNueva.pendiente(app, codigoInstalado(app))?.first)
        assertTrue(respuesta(INSTALADA + 1, codigoInstalado(app)) is EstadoActualizacion.Nueva)
    }

    @Test fun siNoSePuedeLeerNoHayAviso() {
        guardar(INSTALADA + 1)
        shadowOf(app.packageManager).removePackage(app.packageName)
        assertNull(codigoInstalado(app))
        assertNull(VersionNueva.pendiente(app, codigoInstalado(app)))
        assertTrue(respuesta(INSTALADA + 1, codigoInstalado(app)) is EstadoActualizacion.NoSePudo)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VersionInstaladaTest : VersionInstaladaPruebas()

@Implements(PackageInfo::class)
class PackageInfoDeAndroid8 {
    @Implementation fun getLongVersionCode(): Long = throw NoSuchMethodError("getLongVersionCode")
}

// Android 9 con lo que le falta a Android 8: así no hay que bajar su imagen para probar.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, shadows = [PackageInfoDeAndroid8::class])
class VersionInstaladaEnAndroid8Test : VersionInstaladaPruebas() {
    @Before fun android8() = ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 26)
}
