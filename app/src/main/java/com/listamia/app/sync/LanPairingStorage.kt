package com.listamia.app.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class LanPairingStorage(context: Context) {
    private val preferences = context.getSharedPreferences("lan_pairing", Context.MODE_PRIVATE)

    fun active(): LanPairing? = read(ACTIVE)?.let(LanPairing::parse)

    fun pending(): LanEnrollment? = read(PENDING)?.split('\n', limit = 2)?.let { parts ->
        if (parts.size == 2) LanEnrollment(LanPairing.parse(parts[0]), LanPairing.parse(parts[1])) else null
    }

    fun prepare(code: String): LanEnrollment {
        val invite = LanPairing.parse(code)
        val previous = try {
            pending()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (previous != null && previous.invitation.encode() == invite.encode()) return previous
        val next = LanEnrollment(invite, invite.newPhoneCredential())
        val value = encrypt(PENDING, "${invite.encode()}\n${next.phone.encode()}")
        if (!preferences.edit().putString(PENDING, value).commit()) throw IOException("Не удалось записать код сопряжения.")
        return next
    }

    fun activate(phone: LanPairing) {
        val value = encrypt(ACTIVE, phone.encode())
        if (!preferences.edit().putString(ACTIVE, value).remove(PENDING).commit()) {
            throw IOException("Не удалось сохранить подключение к ПК.")
        }
    }

    fun clear() {
        if (!preferences.edit().remove(ACTIVE).remove(PENDING).commit()) throw IOException("Не удалось удалить подключение.")
    }

    fun clearPending() {
        if (!preferences.edit().remove(PENDING).commit()) throw IOException("Не удалось удалить истёкший код.")
    }

    private fun read(field: String): String? {
        val value = preferences.getString(field, null) ?: return null
        val blob = Base64.getDecoder().decode(value)
        if (blob.size <= IV_BYTES) throw IOException("Данные подключения повреждены.")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOf(IV_BYTES)))
        cipher.updateAAD(field.toByteArray())
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES).decodeToString()
    }

    private fun encrypt(field: String, value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == IV_BYTES)
        cipher.updateAAD(field.toByteArray())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY, null) as? SecretKey
        if (existing != null) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
        }.generateKey()
    }

    private companion object {
        const val KEY = "listamia-lan-pairing-v2"
        const val ACTIVE = "active"
        const val PENDING = "pending"
        const val IV_BYTES = 12
    }
}
