package app.nara.tracker

import org.junit.Assert.*
import org.junit.Test

class ShareIntentValidatorTest {
    @Test fun rejectsEmptyAndOversize() { assertNull(ShareIntentValidator.sanitize("  ")); assertNull(ShareIntentValidator.sanitize("a".repeat(2001))) }
    @Test fun stripsControlChars() { assertEquals("hi", ShareIntentValidator.sanitize("h\u0000i")) }
    @Test fun onlyHttpsLinks() {
        assertTrue(ShareIntentValidator.isSafeLink("https://example.com/x"))
        assertFalse(ShareIntentValidator.isSafeLink("http://example.com")); assertFalse(ShareIntentValidator.isSafeLink("javascript:alert(1)"))
        assertFalse(ShareIntentValidator.isSafeLink("intent://x#Intent;end"))
    }
}

class HashTest {
    @org.junit.Test fun sha256Known() = org.junit.Assert.assertEquals(
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
}
