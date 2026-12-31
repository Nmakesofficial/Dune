package com.example.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountProfilePhotoTest {

    @Test
    fun upgradesGoogleThumbnailSizeTo256() {
        val raw = "https://lh3.googleusercontent.com/a/ACg8ocSamplePhoto=s96-c"
        assertEquals(
            "https://lh3.googleusercontent.com/a/ACg8ocSamplePhoto=s256-c",
            AccountProfile.normalizePhotoUrl(raw)
        )
    }

    @Test
    fun rejectsNonHttpsAndBlankUrls() {
        assertEquals("", AccountProfile.normalizePhotoUrl(null))
        assertEquals("", AccountProfile.normalizePhotoUrl("   "))
        assertEquals("", AccountProfile.normalizePhotoUrl("http://lh3.googleusercontent.com/a/photo=s96-c"))
        assertEquals("", AccountProfile.normalizePhotoUrl("file:///data/user/0/avatar.png"))
        assertEquals("", AccountProfile.normalizePhotoUrl("javascript:alert(1)"))
    }

    @Test
    fun keepsOtherValidHttpsPhotoUrlsIntact() {
        val url = "https://avatars.githubusercontent.com/u/12345?v=4"
        assertEquals(url, AccountProfile.normalizePhotoUrl(url))
    }
}
