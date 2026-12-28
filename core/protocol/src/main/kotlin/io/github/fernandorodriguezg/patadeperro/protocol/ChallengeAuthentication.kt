package io.github.fernandorodriguezg.patadeperro.protocol

import java.security.MessageDigest
import java.util.Base64

/**
 * Challenge-response authentication used by the Moblin remote control.
 *
 * Ported from `remoteControlHashPassword` in Moblin's `RemoteControl.swift`,
 * Copyright (c) 2023 Erik Moqvist, MIT License.
 */
object ChallengeAuthentication {
    /** Returns `base64(sha256(base64(sha256(password + salt)) + challenge))`. */
    fun response(password: String, salt: String, challenge: String): String =
        sha256Base64(sha256Base64(password + salt) + challenge)

    /** Compares in constant time, so timing does not reveal how much of [actual] was right. */
    fun matches(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())

    private fun sha256Base64(value: String): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))
}
