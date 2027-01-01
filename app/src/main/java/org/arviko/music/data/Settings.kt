package org.arviko.music.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val FONDO_OSCURECER = 52

object Settings {
    private lateinit var prefs: SharedPreferences

    private val _hideShort = MutableStateFlow(true)
    val hideShort: StateFlow<Boolean> = _hideShort
    private val _minSeconds = MutableStateFlow(30)
    val minSeconds: StateFlow<Int> = _minSeconds
    private val _lowCovers = MutableStateFlow(false)
    val lowCovers: StateFlow<Boolean> = _lowCovers

    private val _coloresPortada = MutableStateFlow(true)
    val coloresPortada: StateFlow<Boolean> = _coloresPortada
    private val _portadaVibra = MutableStateFlow(true)
    val portadaVibra: StateFlow<Boolean> = _portadaVibra
    private val _cristal = MutableStateFlow(false)
    val cristal: StateFlow<Boolean> = _cristal
    private val _fondo = MutableStateFlow(Fondo.Negro)
    val fondo: StateFlow<Fondo> = _fondo
    private val _colorPrincipal = MutableStateFlow(ColorPrincipal.Azul)
    val colorPrincipal: StateFlow<ColorPrincipal> = _colorPrincipal
    private val _acentoDelFondo = MutableStateFlow(false)
    val acentoDelFondo: StateFlow<Boolean> = _acentoDelFondo
    /** El último color que dio el fondo de pantalla: se guarda para abrir ya con él, sin un salto de azul a otro color. */
    private val _acentoVisto = MutableStateFlow<Int?>(null)
    val acentoVisto: StateFlow<Int?> = _acentoVisto
    private val _fotoFondo = MutableStateFlow<String?>(null)
    /** La copia de la foto que la persona puso de fondo; null si no hay. */
    val fotoFondo: StateFlow<String?> = _fotoFondo
    private val _fondoOscurecer = MutableStateFlow(FONDO_OSCURECER)
    val fondoOscurecer: StateFlow<Int> = _fondoOscurecer
    private val _fondoDifuminar = MutableStateFlow(0)
    val fondoDifuminar: StateFlow<Int> = _fondoDifuminar
    private val _defaultTab = MutableStateFlow(0)
    val defaultTab: StateFlow<Int> = _defaultTab
    private val _ordenPistas = MutableStateFlow(OrdenPistas.Fecha)
    val ordenPistas: StateFlow<OrdenPistas> = _ordenPistas

    private val _eqPreset = MutableStateFlow(0)
    val eqPreset: StateFlow<Int> = _eqPreset
    private val _eqCustom = MutableStateFlow(List(5) { 0f })
    val eqCustom: StateFlow<List<Float>> = _eqCustom
    private val _normalize = MutableStateFlow(true)
    val normalize: StateFlow<Boolean> = _normalize
    private val _fadeSeconds = MutableStateFlow(0)
    val fadeSeconds: StateFlow<Int> = _fadeSeconds
    private val _fadePause = MutableStateFlow(true)
    val fadePause: StateFlow<Boolean> = _fadePause
    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence

    private val _volumenAvisoAceptado = MutableStateFlow(false)
    val volumenAvisoAceptado: StateFlow<Boolean> = _volumenAvisoAceptado

    private val _tgAuto = MutableStateFlow(true)
    val tgAuto: StateFlow<Boolean> = _tgAuto
    private val _tgSoloWifi = MutableStateFlow(true)
    val tgSoloWifi: StateFlow<Boolean> = _tgSoloWifi
    private val _descargasSoloWifi = MutableStateFlow(false)
    val descargasSoloWifi: StateFlow<Boolean> = _descargasSoloWifi
    /** Venir apagado de fábrica solo vale para bajar canciones: lo que suena no pasa del Wi-Fi a los datos si la persona no lo apagó. */
    val aceptoGastarDatos: Boolean get() = !_descargasSoloWifi.value && prefs.contains("descargasSoloWifi")
    private val _seguirLargos = MutableStateFlow(true)
    val seguirLargos: StateFlow<Boolean> = _seguirLargos

    private val _estiloClip = MutableStateFlow(org.arviko.music.clip.EstiloClip.Reproductor)
    val estiloClip: StateFlow<org.arviko.music.clip.EstiloClip> = _estiloClip
    private val _formaClip = MutableStateFlow(org.arviko.music.clip.FormaClip.Vertical)
    val formaClip: StateFlow<org.arviko.music.clip.FormaClip> = _formaClip
    private val _saleEdit = MutableStateFlow(org.arviko.music.clip.SaleLetra.Suave)
    val saleEdit: StateFlow<org.arviko.music.clip.SaleLetra> = _saleEdit
    private val _duraClip = MutableStateFlow(30_000L)
    val duraClip: StateFlow<Long> = _duraClip

    private val _autoAuriculares = MutableStateFlow(false)
    val autoAuriculares: StateFlow<Boolean> = _autoAuriculares
    private val _oldPhone = MutableStateFlow(false)
    val oldPhone: StateFlow<Boolean> = _oldPhone

    private val _lyricsAuto = MutableStateFlow(true)
    val lyricsAuto: StateFlow<Boolean> = _lyricsAuto
    private val _lyricsWifi = MutableStateFlow(true)
    val lyricsWifi: StateFlow<Boolean> = _lyricsWifi

    private val _updAuto = MutableStateFlow(true)
    val updAuto: StateFlow<Boolean> = _updAuto
    private val _updWifi = MutableStateFlow(false)
    val updWifi: StateFlow<Boolean> = _updWifi

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        _hideShort.value = prefs.getBoolean("hideShort", true)
        _minSeconds.value = prefs.getInt("minSeconds", 30)
        _lowCovers.value = prefs.getBoolean("lowCovers", false)
        _coloresPortada.value = prefs.getBoolean("coloresPortada", true)
        _portadaVibra.value = prefs.getBoolean("portadaVibra", true)
        _cristal.value = prefs.getBoolean("cristal", false)
        _fondo.value = Fondo.entries.firstOrNull { it.name == prefs.getString("fondo", null) } ?: Fondo.Negro
        _colorPrincipal.value = ColorPrincipal.entries.firstOrNull { it.name == prefs.getString("colorPrincipal", null) } ?: ColorPrincipal.Azul
        _acentoDelFondo.value = prefs.getBoolean("acentoDelFondo", false)
        _acentoVisto.value = if (prefs.contains("acentoVisto")) prefs.getInt("acentoVisto", 0) else null
        _fotoFondo.value = prefs.getString("fotoFondo", null)?.takeIf { java.io.File(it).isFile }
        _fondoOscurecer.value = prefs.getInt("fondoOscurecer", FONDO_OSCURECER)
        _fondoDifuminar.value = prefs.getInt("fondoDifuminar", 0)
        _defaultTab.value = prefs.getInt("defaultTab", 0)
        _ordenPistas.value = OrdenPistas.entries.firstOrNull { it.name == prefs.getString("ordenPistas", null) } ?: OrdenPistas.Fecha
        _eqPreset.value = prefs.getInt("eqPreset", 0)
        _eqCustom.value = prefs.getString("eqCustom", null)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 5 } ?: List(5) { 0f }
        _normalize.value = prefs.getBoolean("normalize", true)
        _fadeSeconds.value = prefs.getInt("fadeSeconds", 0)
        _fadePause.value = prefs.getBoolean("fadePause", true)
        _skipSilence.value = prefs.getBoolean("skipSilence", false)
        _volumenAvisoAceptado.value = prefs.getBoolean("volumenAvisoAceptado", false)
        _tgAuto.value = prefs.getBoolean("tgAuto", true)
        _tgSoloWifi.value = prefs.getBoolean("tgSoloWifi", true)
        _lyricsAuto.value = prefs.getBoolean("lyricsAuto", true)
        _lyricsWifi.value = prefs.getBoolean("lyricsWifi", true)
        _updAuto.value = prefs.getBoolean("updAuto", true)
        _updWifi.value = prefs.getBoolean("updWifi", false)
        _estiloClip.value = org.arviko.music.clip.EstiloClip.entries.firstOrNull { it.name == prefs.getString("estiloClip", null) } ?: org.arviko.music.clip.EstiloClip.Reproductor
        _formaClip.value = org.arviko.music.clip.FormaClip.entries.firstOrNull { it.name == prefs.getString("formaClip", null) } ?: org.arviko.music.clip.FormaClip.Vertical
        _saleEdit.value = org.arviko.music.clip.SaleLetra.entries.firstOrNull { it.name == prefs.getString("saleEdit", null) } ?: org.arviko.music.clip.SaleLetra.Suave
        _duraClip.value = prefs.getLong("duraClip", 30_000L)
        _oldPhone.value = prefs.getBoolean("oldPhone", false)
        _seguirLargos.value = prefs.getBoolean("seguirLargos", true)
        _autoAuriculares.value = prefs.getBoolean("autoAuriculares", false)
        _descargasSoloWifi.value = prefs.getBoolean("descargasSoloWifi", false)
        // Hasta la 0.7.1 se podía poner una foto de fondo; era una copia dentro de la app. La de ahora va en otra carpeta.
        java.io.File(context.filesDir, "fondo.jpg").delete()
        // La red de casa se quitó en la 0.8.0: su contraseña guardada no debe quedarse en el teléfono.
        context.getSharedPreferences("red_casa", Context.MODE_PRIVATE).let { if (it.all.isNotEmpty()) it.edit().clear().apply() }
        if (prefs.contains("jamendoClave")) prefs.edit().remove("jamendoClave").apply()
    }

    fun setHideShort(v: Boolean) { _hideShort.value = v; prefs.edit().putBoolean("hideShort", v).apply() }
    fun setMinSeconds(v: Int) { _minSeconds.value = v; prefs.edit().putInt("minSeconds", v).apply() }
    fun setLowCovers(v: Boolean) { _lowCovers.value = v; prefs.edit().putBoolean("lowCovers", v).apply() }
    fun setColoresPortada(v: Boolean) { _coloresPortada.value = v; prefs.edit().putBoolean("coloresPortada", v).apply() }
    fun setPortadaVibra(v: Boolean) { _portadaVibra.value = v; prefs.edit().putBoolean("portadaVibra", v).apply() }
    fun setCristal(v: Boolean) { _cristal.value = v; prefs.edit().putBoolean("cristal", v).apply() }
    fun setFondo(v: Fondo) { _fondo.value = v; prefs.edit().putString("fondo", v.name).apply() }
    fun setColorPrincipal(v: ColorPrincipal) { setAcentoDelFondo(false); _colorPrincipal.value = v; prefs.edit().putString("colorPrincipal", v.name).apply() }
    fun setAcentoDelFondo(v: Boolean) { _acentoDelFondo.value = v; prefs.edit().putBoolean("acentoDelFondo", v).apply() }
    fun setAcentoVisto(v: Int) { if (v != _acentoVisto.value) { _acentoVisto.value = v; prefs.edit().putInt("acentoVisto", v).apply() } }
    internal fun setFotoFondo(v: String?) { _fotoFondo.value = v; prefs.edit().putString("fotoFondo", v).apply() }
    fun setFondoOscurecer(v: Int) { _fondoOscurecer.value = v.coerceIn(0, 100); prefs.edit().putInt("fondoOscurecer", _fondoOscurecer.value).apply() }
    fun setFondoDifuminar(v: Int) { _fondoDifuminar.value = v.coerceIn(0, 100); prefs.edit().putInt("fondoDifuminar", _fondoDifuminar.value).apply() }
    fun setDefaultTab(v: Int) { _defaultTab.value = v; prefs.edit().putInt("defaultTab", v).apply() }
    fun setOrdenPistas(v: OrdenPistas) { _ordenPistas.value = v; prefs.edit().putString("ordenPistas", v.name).apply() }
    fun setEqPreset(v: Int) { _eqPreset.value = v; prefs.edit().putInt("eqPreset", v).apply() }
    fun setEqCustom(v: List<Float>) { _eqCustom.value = v; prefs.edit().putString("eqCustom", v.joinToString(",")).apply() }
    fun setNormalize(v: Boolean) { _normalize.value = v; prefs.edit().putBoolean("normalize", v).apply() }
    fun setFadeSeconds(v: Int) { _fadeSeconds.value = v; prefs.edit().putInt("fadeSeconds", v).apply() }
    fun setFadePause(v: Boolean) { _fadePause.value = v; prefs.edit().putBoolean("fadePause", v).apply() }
    fun setSkipSilence(v: Boolean) { _skipSilence.value = v; prefs.edit().putBoolean("skipSilence", v).apply() }
    fun setVolumenAvisoAceptado(v: Boolean) { _volumenAvisoAceptado.value = v; prefs.edit().putBoolean("volumenAvisoAceptado", v).apply() }
    fun setTgAuto(v: Boolean) { _tgAuto.value = v; prefs.edit().putBoolean("tgAuto", v).apply() }
    fun setTgSoloWifi(v: Boolean) { _tgSoloWifi.value = v; prefs.edit().putBoolean("tgSoloWifi", v).apply() }
    fun setSeguirLargos(v: Boolean) { _seguirLargos.value = v; prefs.edit().putBoolean("seguirLargos", v).apply() }
    fun setAutoAuriculares(v: Boolean) { _autoAuriculares.value = v; prefs.edit().putBoolean("autoAuriculares", v).apply() }
    fun setDescargasSoloWifi(v: Boolean) { _descargasSoloWifi.value = v; prefs.edit().putBoolean("descargasSoloWifi", v).apply() }
    fun setEstiloClip(v: org.arviko.music.clip.EstiloClip) { _estiloClip.value = v; prefs.edit().putString("estiloClip", v.name).apply() }
    fun setFormaClip(v: org.arviko.music.clip.FormaClip) { _formaClip.value = v; prefs.edit().putString("formaClip", v.name).apply() }
    fun setSaleEdit(v: org.arviko.music.clip.SaleLetra) { _saleEdit.value = v; prefs.edit().putString("saleEdit", v.name).apply() }
    fun setDuraClip(v: Long) { _duraClip.value = v; prefs.edit().putLong("duraClip", v).apply() }
    fun setOldPhone(v: Boolean) { _oldPhone.value = v; prefs.edit().putBoolean("oldPhone", v).apply() }
    fun setLyricsAuto(v: Boolean) { _lyricsAuto.value = v; prefs.edit().putBoolean("lyricsAuto", v).apply() }
    fun setLyricsWifi(v: Boolean) { _lyricsWifi.value = v; prefs.edit().putBoolean("lyricsWifi", v).apply() }
    fun setUpdAuto(v: Boolean) { _updAuto.value = v; prefs.edit().putBoolean("updAuto", v).apply() }
    fun setUpdWifi(v: Boolean) { _updWifi.value = v; prefs.edit().putBoolean("updWifi", v).apply() }
}
