
# TDLib: el código nativo (JNI) llama a estas clases y campos por nombre.
-keep class org.drinkless.tdlib.** { *; }

# Clave de Telegram: la biblioteca nativa registra N.k por su nombre en JNI_OnLoad.
-keep class org.arviko.music.telegram.oficial.N { native <methods>; }
