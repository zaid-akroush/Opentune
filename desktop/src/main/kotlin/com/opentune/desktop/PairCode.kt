package com.opentune.desktop

import com.opentune.data.connect.ConnectGroup
import com.opentune.data.together.gcmOpen
import com.opentune.data.together.gcmSeal
import com.opentune.data.together.toHex
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.KeyAgreement
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Pairing by an 8-digit code shown here. The code only finds the two devices on the relays and is
 * used once: the group's secret travels under a key made from both devices' own X25519 keys, so
 * guessing the code afterwards gets nothing. Matches PairCode in OpenTuneCore.
 */
internal class PairCode(val code: String) {
    val tag: String = ConnectGroup.hkdf(code.toByteArray(), "opentune/pair/tag", 16).toHex()
    private val key = SecretKeySpec(ConnectGroup.hkdf(code.toByteArray(), "opentune/pair/key", 32), "AES")

    /** What a device asking to join says: its name and public key. */
    @Serializable data class Request(val name: String, val pub: String)
    @Serializable data class Reply(val pub: String, val box: String)

    /** The request in [content], or null for anything that isn't one made with this code. */
    fun request(content: String): Request? = gcmOpen(key, tag, content)?.let { runCatching { json.decodeFromString(Request.serializer(), it) }.getOrNull() }

    /** The sealed answer handing [secret] to the device that made [request]; null when its key is no key. */
    fun reply(request: Request, secret: String): String? = runCatching {
        val mine = KeyPairGenerator.getInstance("X25519").generateKeyPair()
        val theirs = KeyFactory.getInstance("X25519").generatePublic(X509EncodedKeySpec(X509_PREFIX + Base64.getDecoder().decode(request.pub)))
        val shared = KeyAgreement.getInstance("X25519").run { init(mine.private); doPhase(theirs, true); generateSecret() }
        val box = gcmSeal(SecretKeySpec(ConnectGroup.hkdf(shared, "opentune/pair/secret", 32), "AES"), tag, secret)
        val pub = Base64.getEncoder().encodeToString(mine.public.encoded.takeLast(32).toByteArray())
        gcmSeal(key, tag, json.encodeToString(Reply.serializer(), Reply(pub, box)))
    }.getOrNull()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val X509_PREFIX = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x6e, 0x03, 0x21, 0x00)

        fun random() = PairCode(SecureRandom().nextInt(100_000_000).toString().padStart(8, '0'))
    }
}
