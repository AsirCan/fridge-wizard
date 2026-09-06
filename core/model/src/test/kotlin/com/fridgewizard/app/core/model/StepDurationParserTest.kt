package com.fridgewizard.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepDurationParserTest {

    @Test
    fun `dakika suresi saniyeye cevrilir`() {
        assertEquals(35 * 60, StepDurationParser.parseSeconds("Fırında 35 dakika pişirin."))
    }

    @Test
    fun `turkce cekim ekleri sureyi bozmaz`() {
        assertEquals(10 * 60, StepDurationParser.parseSeconds("10 dakikada bir karıştırın."))
        assertEquals(2 * 3600, StepDurationParser.parseSeconds("2 saatlik dinlendirme yapın."))
        assertEquals(45, StepDurationParser.parseSeconds("45 saniyeliğine daldırın."))
    }

    @Test
    fun `kisaltmalar taninir`() {
        assertEquals(20 * 60, StepDurationParser.parseSeconds("20 dk kaynatın."))
        assertEquals(30, StepDurationParser.parseSeconds("30 sn bekleyin."))
    }

    @Test
    fun `ingilizce birimler taninir`() {
        assertEquals(25 * 60, StepDurationParser.parseSeconds("Bake for 25 minutes."))
        assertEquals(90, StepDurationParser.parseSeconds("Rest for 90 seconds."))
        assertEquals(3600, StepDurationParser.parseSeconds("Simmer for 1 hour."))
        assertEquals(15 * 60, StepDurationParser.parseSeconds("Chill 15 min."))
    }

    /**
     * Aralıkta alt sınır alınır: sayaç kullanıcıyı yemeği **kontrol etmeye**
     * çağırmalı, fazla pişmiş bir yemeğin geri dönüşü yok.
     */
    @Test
    fun `aralikta alt sinir alinir`() {
        assertEquals(35 * 60, StepDurationParser.parseSeconds("35-40 dakika pişirin."))
        assertEquals(35 * 60, StepDurationParser.parseSeconds("35 – 40 dakika pişirin."))
        assertEquals(20 * 60, StepDurationParser.parseSeconds("Bake 20–25 minutes."))
    }

    @Test
    fun `saat ve dakika bitisikse toplanir`() {
        assertEquals(90 * 60, StepDurationParser.parseSeconds("1 saat 30 dakika pişirin."))
        assertEquals(90 * 60, StepDurationParser.parseSeconds("1 saat ve 30 dakika pişirin."))
    }

    /**
     * Uzak iki süre iki ayrı iştir; toplanırsa sayaç ikisinin toplamına
     * kurulur ve ilk iş kaçırılır.
     */
    @Test
    fun `uzak iki sure toplanmaz`() {
        assertEquals(
            3600,
            StepDurationParser.parseSeconds("1 saat fırında bekletin, ardından 30 dakika soğutun."),
        )
    }

    @Test
    fun `birden fazla sureden ilki alinir`() {
        assertEquals(
            5 * 60,
            StepDurationParser.parseSeconds("5 dakika soteleyin, sonra 20 dakika kısık ateşte pişirin."),
        )
    }

    @Test
    fun `ondalik sure her iki ayracla da okunur`() {
        assertEquals((1.5 * 3600).toInt(), StepDurationParser.parseSeconds("1,5 saat bekletin."))
        assertEquals((1.5 * 3600).toInt(), StepDurationParser.parseSeconds("1.5 saat bekletin."))
    }

    /** Sıcaklık, miktar ve ölçü birimleri süre değildir. */
    @Test
    fun `sure olmayan sayilar yakalanmaz`() {
        assertNull(StepDurationParser.parseSeconds("200 derece fırını önceden ısıtın."))
        assertNull(StepDurationParser.parseSeconds("200 gram kaşar rendeleyin."))
        assertNull(StepDurationParser.parseSeconds("Sebzeleri iri iri doğrayın."))
    }

    @Test
    fun `sicakligin ardindan gelen sure yine bulunur`() {
        assertEquals(
            35 * 60,
            StepDurationParser.parseSeconds("Önceden ısıtılmış 200 derece fırında 35 dakika pişirin."),
        )
    }

    @Test
    fun `sifir sure sayac kurmaz`() {
        assertNull(StepDurationParser.parseSeconds("0 dakika bekletin."))
    }

    /** Bir günü aşan mayalanma/marinasyon adımlarında geri sayım önerilmez. */
    @Test
    fun `bir gunu asan sure onerilmez`() {
        assertNull(StepDurationParser.parseSeconds("48 saat marine edin."))
        assertEquals(StepDurationParser.MAX_SECONDS, StepDurationParser.parseSeconds("24 saat marine edin."))
    }

    @Test
    fun `bos metin null doner`() {
        assertNull(StepDurationParser.parseSeconds(""))
    }
}
