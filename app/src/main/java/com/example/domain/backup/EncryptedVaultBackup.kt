package com.example.domain.backup

import com.example.data.local.ReportJsonSerializer
import com.example.data.local.SavedContract
import com.example.domain.model.ContractType
import com.example.domain.model.UserRole
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-encrypted local vault backup & restore using PBKDF2WithHmacSHA256 + AES-256-GCM.
 * Uses pure hex encoding for full compatibility across API 24-37+ and JVM unit tests.
 */
object EncryptedVaultBackup {

    private const val FORMAT_VERSION = "fineprint_backup_v1"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    fun encryptContracts(contracts: List<SavedContract>, passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }

        val plaintextJson = serializeContracts(contracts).toByteArray(Charsets.UTF_8)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val secretKey = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextJson)

        val envelope = JSONObject().apply {
            put("format", FORMAT_VERSION)
            put("iterations", PBKDF2_ITERATIONS)
            put("contractCount", contracts.size)
            put("exportedAtEpochMs", System.currentTimeMillis())
            put("saltHex", bytesToHex(salt))
            put("ivHex", bytesToHex(iv))
            put("ciphertextHex", bytesToHex(ciphertext))
        }
        return envelope.toString()
    }

    fun decryptContracts(encryptedEnvelope: String, passphrase: String): Result<List<SavedContract>> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter the backup passphrase."))
        }
        return runCatching {
            val env = JSONObject(encryptedEnvelope.trim())
            val format = env.optString("format")
            require(format == FORMAT_VERSION) { "Unsupported backup file format." }

            val iterations = env.optInt("iterations", PBKDF2_ITERATIONS).coerceAtLeast(10_000)
            val salt = hexToBytes(env.getString("saltHex"))
            val iv = hexToBytes(env.getString("ivHex"))
            val ciphertext = hexToBytes(env.getString("ciphertextHex"))

            val secretKey = deriveKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintextBytes = try {
                cipher.doFinal(ciphertext)
            } catch (e: Exception) {
                throw IllegalArgumentException("Incorrect passphrase or corrupted backup file.", e)
            }

            deserializeContracts(String(plaintextBytes, Charsets.UTF_8))
        }
    }

    private fun deriveKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS
    ): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun serializeContracts(contracts: List<SavedContract>): String {
        val arr = JSONArray()
        contracts.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("rawText", c.rawText)
                    put("contractType", c.contractType.name)
                    put("userRole", c.userRole.name)
                    put("reportJson", ReportJsonSerializer.toJson(c.report))
                    put("isSampleDemo", c.isSampleDemo)
                    put("createdAtEpochMs", c.createdAtEpochMs)
                    put("updatedAtEpochMs", c.updatedAtEpochMs)
                    put("isPinned", c.isPinned)
                }
            )
        }
        return arr.toString()
    }

    private fun deserializeContracts(rawJson: String): List<SavedContract> {
        val arr = JSONArray(rawJson)
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SavedContract(
                id = id,
                title = obj.optString("title", "Restored Contract"),
                rawText = obj.optString("rawText", ""),
                contractType = runCatching { ContractType.valueOf(obj.optString("contractType")) }
                    .getOrDefault(ContractType.OTHER),
                userRole = runCatching { UserRole.valueOf(obj.optString("userRole")) }
                    .getOrDefault(UserRole.MEMBER_BUYER),
                report = ReportJsonSerializer.fromJson(obj.getString("reportJson")),
                isSampleDemo = obj.optBoolean("isSampleDemo", false),
                createdAtEpochMs = obj.optLong("createdAtEpochMs", System.currentTimeMillis()),
                updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis()),
                isPinned = obj.optBoolean("isPinned", false)
            )
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val hex = "0123456789abcdef".toCharArray()
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex payload." }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
