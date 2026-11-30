package me.isis.klip

import android.content.Context
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Config(
    val connect: String,
    val encrypt_sk: String,
    val psk: String,
    val sign_sk: String,
    val sign_pk: String,
)

object ConfigSerializer : Serializer<Config?> {
    override val defaultValue: Config? = null

    override suspend fun readFrom(input: InputStream): Config? {
        val ct = input.use { it.readBytes() }
        val json = Keystore.decrypt(ct).decodeToString()
        return Json.decodeFromString(json)
    }

    override suspend fun writeTo(t: Config?, output: OutputStream) {
        val plain = Json.encodeToString(t).toByteArray()
        val ct = Keystore.encrypt(plain)
        output.use { it.write(ct) }
    }
}

val Context.dataStore by
    dataStore(
        fileName = "config",
        serializer = ConfigSerializer,
    )
