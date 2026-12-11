package com.example.voice

import com.example.data.local.MemoryIntent
import com.example.data.local.MemoryIntents
import com.example.data.local.UserMemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Slice4VoiceMemoryTest {
    @Test fun wavDecodesToPcm16k() {
        val pcm = ByteArray(3200) { (it % 100).toByte() }
        val wav = VoiceAssistantManager.wrapPcmAsWav(pcm, 16000)
        val decoded = AudioPcmDecoder.decodeToPcm16kMono(wav, "audio/wav")!!
        assertEquals(pcm.size, decoded.size)
    }

    @Test fun downmixAndResample() {
        val stereo = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(1000).putShort(3000).putShort(-1000).putShort(1000).array()
        val mono = AudioPcmDecoder.downmixToMono(stereo, 2)
        assertEquals(4, mono.size)
        val resampled = AudioPcmDecoder.resampleMono(ByteArray(6400), 32000, 16000)
        assertEquals(3200, resampled.size)
    }

    @Test fun memoryIntentsParse() {
        assertTrue(MemoryIntents.parse("تذكّر أن اسمي علي") is MemoryIntent.Remember)
        assertTrue(MemoryIntents.parse("انسَ أن اسمي علي") is MemoryIntent.Forget)
        assertTrue(MemoryIntents.parse("ماذا تتذكر عن اسمي") is MemoryIntent.Recall)
        assertEquals(null, MemoryIntents.parse("افتح واتساب"))
    }

    @Test fun relevanceRanksRelatedFirst() {
        val facts = listOf(
            UserMemoryEntity(id = 1, fact = "يحب القهوة صباحا"),
            UserMemoryEntity(id = 2, fact = "لعبة المفضلة هي الشطرنج")
        )
        val ranked = MemoryIntents.relevantFacts("العب لعبة الشطرنج", facts, 900)
        assertEquals(2L, ranked.first().id)
    }
}
