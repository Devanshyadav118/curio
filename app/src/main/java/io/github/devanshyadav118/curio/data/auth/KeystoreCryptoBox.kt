/*
 * Copyright (C) 2026 Devansh Yadav
 *
 * This file is part of Curio.
 *
 * Curio is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.devanshyadav118.curio.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Abstraction for storing encrypted YouTube session secrets cleanly in production and unit tests.
 */
interface SecretVault {
    fun putSecret(key: String, plaintext: String)
    fun getSecret(key: String): String?
    fun removeSecret(key: String)
    fun clearAll()
}

/**
 * Android Keystore (`AES/GCM/NoPadding`, 256-bit) encrypted storage backed by private
 * [SharedPreferences]. Ciphertext and random GCM IV are persisted separately from any unencrypted
 * DataStore preferences.
 */
class AndroidKeystoreVault(
    context: Context,
    prefsName: String = "curio_yt_auth_vault",
    private val keyAlias: String = "curio_youtube_session_aes_key",
) : SecretVault {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    @Synchronized
    override fun putSecret(key: String, plaintext: String) {
        val secretKey = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        prefs.edit(commit = true) { putString(key, encoded) }
    }

    @Synchronized
    override fun getSecret(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        val sep = encoded.indexOf(':')
        if (sep <= 0) return null
        return try {
            val iv = Base64.decode(encoded.substring(0, sep), Base64.NO_WRAP)
            val ciphertext = Base64.decode(encoded.substring(sep + 1), Base64.NO_WRAP)
            val secretKey = getExistingKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    override fun removeSecret(key: String) {
        prefs.edit(commit = true) { remove(key) }
    }

    @Synchronized
    override fun clearAll() {
        prefs.edit(commit = true) { clear() }
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(keyAlias, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
