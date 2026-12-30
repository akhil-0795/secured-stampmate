package com.example

import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.CardProgress
import com.example.domain.cardProgress
import com.example.domain.parseShopQr
import com.example.domain.validateAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {

    @Test
    fun progressFollowsShopThresholdNotFixedFour() {
        assertEquals(
            CardProgress(filled = 3, total = 4, remaining = 1, rewardReady = false),
            cardProgress(3, 4),
        )
        assertTrue(cardProgress(5, 5).rewardReady)
        assertEquals(4, cardProgress(4, 8).remaining)
    }

    @Test
    fun progressNeverOverfillsAndRejectsBadInput() {
        assertEquals(4, cardProgress(9, 4).filled)

        assertThrowsIllegalArg { cardProgress(-1, 4) }
        assertThrowsIllegalArg { cardProgress(0, 0) }
        assertThrowsIllegalArg { cardProgress(0, 31) }
    }

    @Test
    fun onlyStampMateShopCodesAreAccepted() {
        val id = "3f2b8c1a-9d4e-4f6a-b2c7-1a2b3c4d5e6f"
        assertEquals(id, parseShopQr("stampmate://shop/$id"))
        assertEquals(id, parseShopQr("  STAMPMATE://SHOP/${id.uppercase()}  "))
        assertNull(parseShopQr("https://example.com/shop/$id"))
        assertNull(parseShopQr("stampmate://shop/123"))
        assertNull(parseShopQr("stampmate://shop/$id?stamps=4"))
    }

    @Test
    fun formValidationMatchesRules() {
        val validLogin = validateAuth(
            AuthMode.LOGIN,
            AuthFields(name = "", email = "a@b.co", password = "x"),
        )
        assertTrue(validLogin.isEmpty)

        val badRegister = validateAuth(
            AuthMode.REGISTER,
            AuthFields(name = " ", email = "nope", password = "short"),
        )
        assertNotNull(badRegister.name)
        assertNotNull(badRegister.email)
        assertNotNull(badRegister.password)
    }

    private fun assertThrowsIllegalArg(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected IllegalArgumentException", threw)
    }
}
