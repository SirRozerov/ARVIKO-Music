package org.arviko.music.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Cada icono es otra puerta de entrada declarada en el manifiesto. Siempre hay una abierta y solo una. */
object Iconos {
    // Se queda con el nombre que tuvo siempre la pantalla de entrada: así los accesos que la gente ya tiene en su inicio siguen sirviendo.
    private const val DE_SIEMPRE = "org.arviko.music.MainActivity"

    internal fun puerta(i: IconoApp?) = if (i == null) DE_SIEMPRE else "org.arviko.music.Icono${i.name}"

    private fun abierta(pm: PackageManager, c: ComponentName, i: IconoApp?): Boolean = when (pm.getComponentEnabledSetting(c)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> i == null
        else -> false
    }

    /** Verdadero si el icono quedó puesto. Si Android no deja, se queda el que había. */
    fun poner(context: Context, nuevo: IconoApp?): Boolean {
        val pm = context.packageManager
        val todos = listOf<IconoApp?>(null) + IconoApp.entries
        fun de(i: IconoApp?) = ComponentName(context.packageName, puerta(i))
        fun estado(i: IconoApp?) = when {
            i == nuevo -> if (i == null) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            i == null -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        return runCatching {
            // Primero se abre la nueva: si algo se corta en medio, sobra un icono un momento, pero la app nunca desaparece.
            val porCambiar = todos.sortedBy { it != nuevo }.filter { abierta(pm, de(it), it) != (it == nuevo) }
            if (porCambiar.isEmpty()) return true
            if (Build.VERSION.SDK_INT >= 33) pm.setComponentEnabledSettings(porCambiar.map { PackageManager.ComponentEnabledSetting(de(it), estado(it), PackageManager.DONT_KILL_APP) })
            else porCambiar.forEach { pm.setComponentEnabledSetting(de(it), estado(it), PackageManager.DONT_KILL_APP) }
        }.isSuccess
    }

    /** Al abrir la app: si un cambio quedó a medias, o se borraron los datos, deja solo el que toca. */
    fun reparar(context: Context) { poner(context, Monedas.icono.value) }
}
