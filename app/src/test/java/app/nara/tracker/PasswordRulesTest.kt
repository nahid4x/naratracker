package app.nara.tracker

import app.nara.tracker.ui.screens.passwordError
import org.junit.Assert.*
import org.junit.Test

class PasswordRulesTest {
    @Test fun short() = assertNotNull(passwordError("abc123"))
    @Test fun noDigit() = assertNotNull(passwordError("abcdefghijkl"))
    @Test fun ok() = assertNull(passwordError("correcthorse9"))
}
