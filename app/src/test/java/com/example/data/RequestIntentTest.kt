package com.example.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestIntentTest {
    @Test
    fun zipOnlyRequests() {
        listOf("اعطني zip", "أعطيني الملفات zip", "اضغط الملفات", "give me the zip file please")
            .forEach { assertTrue(it, RequestIntent.isZipOnly(it)) }
        listOf("أضف صفحة دخول واعطني zip", "build a zip code app", "fix the bug and zip it", "اعطني الملفات")
            .forEach { assertFalse(it, RequestIntent.isZipOnly(it)) }
    }

    @Test
    fun smallTalk() {
        listOf("مرحبا", "شكراً لك", "السلام عليكم", "hello").forEach { assertTrue(it, RequestIntent.isSmallTalk(it)) }
        listOf("نعم", "ok", "مرحبا ابني لي موقع", "").forEach { assertFalse(it, RequestIntent.isSmallTalk(it)) }
    }
}
