package org.arviko.music.clip

import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SaltoExactoTest {
    private fun lector(nombre: String) = LectorDeSonido(RuntimeEnvironment.getApplication(), Uri.fromFile(File("src/test/resources/$nombre.mp3")))

    @Test fun trasSaltarEnUnMp3VariableElMinutoEsElDeVerdad() {
        for (n in listOf("variable", "variable-sin-tabla")) {
            val todas = lector(n).use { l -> generateSequence { l.leer() }.toList() }
            assertTrue(todas.map { it.bytes.size }.distinct().size > 3)
            for (us in listOf(0L, 3_300_000L, 9_100_000L, 15_700_000L, 2_000_000L)) lector(n).use { l ->
                l.ir(us)
                val sale = List(5) { l.leer()!! }
                assertTrue("$n $us sale ${sale[0].us}", sale[0].us - us in 0..60_000)
                val k = todas.indices.first { i -> todas[i].us >= us }
                for (j in 0..4) { assertEquals(todas[k + j].us, sale[j].us); assertArrayEquals("$n $us", todas[k + j].bytes, sale[j].bytes) }
            }
        }
    }

    @Test fun loDeInternetNoSeLeeEntero() {
        fun hay(uri: String) = lectoresExactos().createExtractors(Uri.parse(uri), emptyMap()).any { it is androidx.media3.extractor.mp3.Mp3Extractor }
        assertTrue(hay("arviko-escucha://audio/7")); assertFalse(hay("content://media/external/audio/media/7"))
    }
}
