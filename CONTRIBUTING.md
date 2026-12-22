# Guía para desarrolladores

ARVIKO Music es una app Android nativa: Kotlin, Jetpack Compose, Media3 y Room. Todo está en el módulo `app/`.

## Qué necesitas

- JDK 17 para compilar y, para las pruebas, JDK 21 (Robolectric con Android 16 lo pide).
- Gradle 9.9.3, o `./gradlew`, que lo descarga la primera vez.
- Android SDK con la plataforma 37.1. Pon su ruta en `local.properties` con `sdk.dir=`.
- TDLib para Android con la interfaz Java. No va en este repositorio porque pesa mucho.

## TDLib

Se compila con los scripts oficiales de [tdlib/td](https://github.com/tdlib/td) (`example/android`) y OpenSSL 3.
[ARVIKO Shop](https://github.com/SirRozerov/ARVIKO-Shop) tiene el paso automático que usamos, en `.github/workflows/tdlib-android.yml`.
Coloca el resultado así:

```
tdlib/java/org/drinkless/tdlib/Client.java
tdlib/java/org/drinkless/tdlib/TdApi.java
tdlib/libs/arm64-v8a/libtdjni.so
tdlib/libs/armeabi-v7a/libtdjni.so
```

## Tu propia clave de Telegram

Este repositorio no trae claves. Pide las tuyas en [my.telegram.org](https://my.telegram.org) y ponlas en `local.properties`, que no se sube:

```
telegram.api_id=TU_API_ID
telegram.api_hash=TU_API_HASH
```

Sin ellas la app compila y pone tu música; solo falla la parte de Telegram. `-Parviko.claveOficial=true` es para la versión
oficial: necesita la clave y la llave de firma de ARVIKO, que nunca están aquí. Si publicas tu propia versión, usa otra clave,
otro `applicationId`, otro nombre y otro logo.

## Compilar y probar

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

`CapturasTest` deja las capturas en `app/build/capturas`, y `herramientas/fotos-readme.py` las convierte en las imágenes del README.

## Normas

- Privacidad ante todo: nada de estadísticas, ni de datos que salgan del teléfono sin que la persona lo pida.
- Nunca subas claves, sesiones de Telegram, música ni portadas de otros. Los ejemplos usan canciones y artistas inventados.
- Los textos de la app van en español sencillo.
- Cada arreglo lleva su prueba.

Al contribuir aceptas que tu código se publique bajo la [GPL-3.0](LICENSE).
