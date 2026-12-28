package io.github.fernandorodriguezg.patadeperro.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ChallengeAuthenticationTest {
    @Test
    fun `matches a value computed with openssl, including non-ASCII input`() {
        assertEquals(
            "CeBFJlA/2M8lvaF+H0M2YrAiLOH9CoLuFtFs8+la+II=",
            ChallengeAuthentication.response(password = "påssword", salt = "salt", challenge = "challenge"),
        )
    }

    @Test
    fun `changes with the challenge, so a captured response cannot be replayed`() {
        assertNotEquals(
            ChallengeAuthentication.response("password", "salt", "first"),
            ChallengeAuthentication.response("password", "salt", "second"),
        )
    }

    @Test
    fun `matches only equal values`() {
        assertTrue(ChallengeAuthentication.matches("abc", "abc"))
        assertFalse(ChallengeAuthentication.matches("abc", "abd"))
        assertFalse(ChallengeAuthentication.matches("abc", "ab"))
    }
}
