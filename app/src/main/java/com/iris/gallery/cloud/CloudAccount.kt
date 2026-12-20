package com.iris.gallery.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Separate from settings exports, Android backup, and vault keys. */
internal class CloudAccount(private val context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "photo-cloud.bin"))
    private val alias = "iris.photoCloud.v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }

    fun save(config: CloudConfig) {
        val data = JSONObject().apply {
            put("provider", config.provider.name)
            put("endpoint", config.endpoint)
            put("user", config.user)
            put("password", config.password)
            put("bucket", config.bucket)
            put("region", config.region)
            put("token", config.sessionToken)
            put("pathStyle", config.pathStyle)
            put("allowHttp", config.allowHttp)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == 12)
        val ciphertext = cipher.doFinal(data.toString().toByteArray())
        val stream = file.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(ciphertext)
            file.finishWrite(stream)
            context.cloudLibrary.invalidate()
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    fun read(): CloudConfig? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        val data = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
        return CloudConfig(
            Provider.valueOf(data.getString("provider")), data.getString("endpoint"),
            data.getString("user"), data.getString("password"), data.getString("bucket"),
            data.getString("region"), data.getString("token"), data.getBoolean("pathStyle"),
            data.getBoolean("allowHttp")
        )
    }

    fun forget() {
        file.delete()
        context.cloudLibrary.invalidate()
    }
}
