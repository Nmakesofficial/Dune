package com.example.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSentenceStreamerTest {

    @Test
    fun splitsEnglishSentencesAndPreservesDecimalsAndAbbreviations() {
        val streamer = VoiceSentenceStreamer()
        assertTrue(streamer.push("Pi is about 3.14 ").isEmpty())

        val first = streamer.push("Pi is about 3.14 right now. Next sentence follows! ")
        assertEquals(listOf("Pi is about 3.14 right now.", "Next sentence follows!"), first)

        val dr = streamer.push("Pi is about 3.14 right now. Next sentence follows! Ask Dr. Smith today. ")
        assertEquals(listOf("Ask Dr. Smith today."), dr)

        val tail = streamer.flush("Pi is about 3.14 right now. Next sentence follows! Ask Dr. Smith today. Final tail")
        assertEquals(listOf("Final tail"), tail)
    }

    @Test
    fun splitsArabicQuestionsAndEarlyOpeningClause() {
        val streamer = VoiceSentenceStreamer(minFirstClauseChars = 40, minChunkChars = 10)
        val opening = "أهلاً بك يا صديقي العزيز في هذه المحادثة الصوتية السريعة، وسأجيبك فوراً الآن."
        val chunks = streamer.push(opening)
        assertEquals(1, chunks.size)
        assertTrue(chunks.first().endsWith("،"))

        val full = "$opening كيف يمكنني مساعدتك اليوم؟ أنا جاهز تماماً."
        val next = streamer.push(full)
        assertTrue(next.any { it.contains("كيف يمكنني مساعدتك اليوم؟") })

        val tail = streamer.flush(full)
        assertTrue(tail.any { it.contains("أنا جاهز تماماً") })
    }
}
