package org.arviko.music.clip

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val EGL_RECORDABLE_ANDROID = 0x3142

/** Lleva cada dibujo al codificador con su tiempo exacto. Pintar directo en su superficie le pondría la hora del reloj. */
internal class LienzoGl(superficie: Surface, private val ancho: Int, private val alto: Int) {
    private val pantalla = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val contexto: android.opengl.EGLContext
    private val ventana: android.opengl.EGLSurface
    private var primera = true
    private var hayVideo = false
    private var delDibujo = 0
    private var delVideo = 0
    private var texturaDibujo = 0
    /** Donde el video va dejando sus cuadros; solo existe si se pide. */
    val texturaVideo by lazy(LazyThreadSafetyMode.NONE) { prepararVideo() }

    init {
        val version = IntArray(2)
        if (!EGL14.eglInitialize(pantalla, version, 0, version, 1)) throw IOException("EGL no arranca")
        val hallados = arrayOfNulls<EGLConfig>(1)
        val cuantos = IntArray(1)
        val pedido = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
        )
        EGL14.eglChooseConfig(pantalla, pedido, 0, hallados, 0, 1, cuantos, 0)
        val config = hallados[0] ?: throw IOException("Sin configuración EGL")
        contexto = EGL14.eglCreateContext(pantalla, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        ventana = EGL14.eglCreateWindowSurface(pantalla, config, superficie, intArrayOf(EGL14.EGL_NONE), 0)
        if (!EGL14.eglMakeCurrent(pantalla, ventana, ventana, contexto)) throw IOException("EGL no deja dibujar")
        preparar()
    }

    private fun programa(vertices: String, colores: String): Int {
        fun parte(tipo: Int, codigo: String) = GLES20.glCreateShader(tipo).also { GLES20.glShaderSource(it, codigo); GLES20.glCompileShader(it) }
        val programa = GLES20.glCreateProgram()
        GLES20.glAttachShader(programa, parte(GLES20.GL_VERTEX_SHADER, vertices))
        GLES20.glAttachShader(programa, parte(GLES20.GL_FRAGMENT_SHADER, colores))
        GLES20.glBindAttribLocation(programa, 0, "p")
        GLES20.glLinkProgram(programa)
        val bien = IntArray(1)
        GLES20.glGetProgramiv(programa, GLES20.GL_LINK_STATUS, bien, 0)
        if (bien[0] == 0) throw IOException("GL: " + GLES20.glGetProgramInfoLog(programa))
        return programa
    }

    private fun textura(tipo: Int): Int {
        val textura = IntArray(1)
        GLES20.glGenTextures(1, textura, 0)
        GLES20.glBindTexture(tipo, textura[0])
        for ((que, como) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE))
            GLES20.glTexParameteri(tipo, que, como)
        return textura[0]
    }

    private fun preparar() {
        delDibujo = programa("attribute vec4 p; varying vec2 t; void main() { gl_Position = vec4(p.xy, 0.0, 1.0); t = p.zw; }", "precision mediump float; varying vec2 t; uniform sampler2D s; void main() { gl_FragColor = texture2D(s, t); }")
        texturaDibujo = textura(GLES20.GL_TEXTURE_2D)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glViewport(0, 0, ancho, alto)
        // El dibujo ya trae su color multiplicado por su transparencia.
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    // Cuatro lecturas por punto: un video 4K reducido con una sola parpadea en los bordes finos.
    private fun prepararVideo(): Int {
        delVideo = programa(
            "attribute vec4 p; uniform mat4 m; varying vec2 t; void main() { gl_Position = vec4(p.xy, 0.0, 1.0); t = (m * vec4(p.zw, 0.0, 1.0)).xy; }",
            "#extension GL_OES_EGL_image_external : require\nprecision highp float; varying vec2 t; uniform samplerExternalOES s; uniform vec2 a; uniform vec2 b;" +
                "void main() { gl_FragColor = vec4((texture2D(s, t + a).rgb + texture2D(s, t - a).rgb + texture2D(s, t + b).rgb + texture2D(s, t - b).rgb) * 0.25, 1.0); }",
        )
        return textura(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
    }

    private fun cuadrado(programa: Int, esquinas: FloatArray) {
        GLES20.glUseProgram(programa)
        val puntos = FloatArray(16) { if (it % 4 < 2) SITIOS[it / 4 * 2 + it % 4] else esquinas[it / 4 * 2 + it % 4 - 2] }
        val datos = ByteBuffer.allocateDirect(puntos.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(puntos).also { it.position(0) }
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, datos)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Pinta el cuadro que hay en [texturaVideo]; lo siguiente que se mande va encima. */
    fun ponerVideo(esquinas: FloatArray, matriz: FloatArray) {
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texturaVideo)
        GLES20.glUseProgram(delVideo)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(delVideo, "m"), 1, false, matriz, 0)
        fun paso(n: Int, dx: Float, dy: Float) = floatArrayOf(matriz[0] * dx + matriz[4] * dy, matriz[1] * dx + matriz[5] * dy).let { GLES20.glUniform2f(GLES20.glGetUniformLocation(delVideo, if (n == 0) "a" else "b"), it[0], it[1]) }
        val ax = (esquinas[2] - esquinas[0]) / ancho / 4; val ay = (esquinas[3] - esquinas[1]) / ancho / 4
        val bx = (esquinas[4] - esquinas[0]) / alto / 4; val by = (esquinas[5] - esquinas[1]) / alto / 4
        paso(0, ax + bx, ay + by); paso(1, ax - bx, ay - by)
        cuadrado(delVideo, esquinas)
        hayVideo = true
    }

    fun mandar(dibujo: Bitmap, nanos: Long) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texturaDibujo)
        if (primera) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, dibujo, 0) else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, dibujo)
        primera = false
        if (hayVideo) GLES20.glEnable(GLES20.GL_BLEND)
        cuadrado(delDibujo, ENTERO)
        GLES20.glDisable(GLES20.GL_BLEND)
        hayVideo = false
        EGLExt.eglPresentationTimeANDROID(pantalla, ventana, nanos)
        if (!EGL14.eglSwapBuffers(pantalla, ventana)) throw IOException("El codificador no recibe el dibujo")
    }

    fun soltar() {
        EGL14.eglMakeCurrent(pantalla, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(pantalla, ventana)
        EGL14.eglDestroyContext(pantalla, contexto)
        EGL14.eglReleaseThread()
    }

    private companion object {
        val SITIOS = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val ENTERO = floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f)
    }
}
