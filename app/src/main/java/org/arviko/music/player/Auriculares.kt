package org.arviko.music.player

import android.media.AudioDeviceInfo

/** Salidas que cuentan como «me puse los audífonos». Los altavoces del teléfono o la TV no. */
fun esAuricular(tipo: Int, sdk: Int): Boolean = when (tipo) {
    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET -> true
    TIPO_BLE_HEADSET -> sdk >= 31
    else -> false
}

/** Solo se arranca si hay algo en la cola y está en pausa: nunca se inventa qué sonar. */
fun debeArrancar(activado: Boolean, hayCola: Boolean, sonando: Boolean, conectados: List<Int>, sdk: Int): Boolean =
    activado && hayCola && !sonando && conectados.any { esAuricular(it, sdk) }

private const val TIPO_BLE_HEADSET = 26
