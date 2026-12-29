package org.arviko.music.clip

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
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

    private fun preparar() {
        fun parte(tipo: Int, codigo: String) = GLES20.glCreateShader(tipo).also { GLES20.glShaderSource(it, codigo); GLES20.glCompileShader(it) }
        val programa = GLES20.glCreateProgram()
        GLES20.glAttachShader(programa, parte(GLES20.GL_VERTEX_SHADER, "attribute vec4 p; varying vec2 t; void main() { gl_Position = vec4(p.xy, 0.0, 1.0); t = p.zw; }"))
        GLES20.glAttachShader(programa, parte(GLES20.GL_FRAGMENT_SHADER, "precision mediump float; varying vec2 t; uniform sampler2D s; void main() { gl_FragColor = texture2D(s, t); }"))
        GLES20.glLinkProgram(programa)
        val bien = IntArray(1)
        GLES20.glGetProgramiv(programa, GLES20.GL_LINK_STATUS, bien, 0)
        if (bien[0] == 0) throw IOException("GL: " + GLES20.glGetProgramInfoLog(programa))
        GLES20.glUseProgram(programa)
        val esquinas = floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)
        val datos = ByteBuffer.allocateDirect(esquinas.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(esquinas).also { it.position(0) }
        val p = GLES20.glGetAttribLocation(programa, "p")
        GLES20.glEnableVertexAttribArray(p)
        GLES20.glVertexAttribPointer(p, 4, GLES20.GL_FLOAT, false, 0, datos)
        val textura = IntArray(1)
        GLES20.glGenTextures(1, textura, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura[0])
        for ((que, como) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE))
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, que, como)
        GLES20.glViewport(0, 0, ancho, alto)
    }

    fun mandar(dibujo: Bitmap, nanos: Long) {
        if (primera) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, dibujo, 0) else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, dibujo)
        primera = false
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGLExt.eglPresentationTimeANDROID(pantalla, ventana, nanos)
        if (!EGL14.eglSwapBuffers(pantalla, ventana)) throw IOException("El codificador no recibe el dibujo")
    }

    fun soltar() {
        EGL14.eglMakeCurrent(pantalla, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(pantalla, ventana)
        EGL14.eglDestroyContext(pantalla, contexto)
        EGL14.eglReleaseThread()
    }
}
