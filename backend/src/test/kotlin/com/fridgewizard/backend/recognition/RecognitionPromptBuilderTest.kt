package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.llm.LlmContent
import com.fridgewizard.backend.llm.LlmInlineData
import com.fridgewizard.backend.llm.LlmPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [RecognitionPromptBuilder] onarım konuşması birim testleri. */
class RecognitionPromptBuilderTest {

    @Test
    fun `buildRepairContents gorseli cikarir ve metin baglamini sirali kurar`() {
        val userContent = RecognitionPromptBuilder.buildUserContent(
            imageBase64 = "aGVsbG8td29ybGQ=",
            language = "tr",
        )

        val contents = RecognitionPromptBuilder.buildRepairContents(
            userContent = userContent,
            previousResponse = "{ bozuk json",
            reason = "Yanıt JSON olarak çözümlenemedi",
        )

        assertEquals(listOf("user", "model", "user"), contents.map { it.role })

        val allParts = contents.flatMap { it.parts }
        assertTrue("Onarım parçalarında inlineData olmamalı", allParts.all { it.inlineData == null })
        assertTrue("Tüm onarım parçaları metin taşımalı", allParts.all { !it.text.isNullOrBlank() })

        val userText = contents[0].parts.joinToString("\n") { it.text.orEmpty() }
        assertTrue("Dil talimatı korunmalı: $userText", userText.contains("Türkçe"))

        assertEquals("{ bozuk json", contents[1].parts.single().text)

        val repairText = contents[2].parts.single().text.orEmpty()
        assertTrue("Hata nedeni talimatta yer almalı: $repairText", repairText.contains("Yanıt JSON olarak çözümlenemedi"))
        assertTrue("Önceki yanıtı düzeltme yaklaşımı korunmalı: $repairText", repairText.contains("düzelt"))
        assertFalse("Görsel yokken fotoğrafı yeniden işleme istenmemeli: $repairText", repairText.contains("Aynı fotoğraf için"))
    }

    @Test
    fun `buildRepairContents metinsiz kullanici iceriginde bos user mesaji eklemez`() {
        val imageOnlyUserContent = LlmContent(
            role = "user",
            parts = listOf(
                LlmPart(inlineData = LlmInlineData(mimeType = "image/jpeg", data = "aGVsbG8=")),
            ),
        )

        val contents = RecognitionPromptBuilder.buildRepairContents(
            userContent = imageOnlyUserContent,
            previousResponse = "{ bozuk json",
            reason = "Şema hatası",
        )

        assertEquals(listOf("model", "user"), contents.map { it.role })
        assertEquals("{ bozuk json", contents[0].parts.single().text)
        assertTrue(contents.flatMap { it.parts }.all { it.inlineData == null })
    }
}
