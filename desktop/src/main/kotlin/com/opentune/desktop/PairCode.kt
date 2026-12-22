package com.opentune.desktop

import com.opentune.data.connect.ConnectGroup
import com.opentune.data.together.gcmOpen
import com.opentune.data.together.gcmSeal
import com.opentune.data.together.toHex
import com.opentune.data.connect.ConnectSession
import com.opentune.data.together.NostrEvent
import com.opentune.data.together.RelayPool
import com.opentune.data.together.Schnorr
import com.opentune.data.together.Together
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.KeyAgreement
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
        val box = gcmSeal(SecretKeySpec(shared(mine.private, request.pub), "AES"), tag, secret)
        val pub = Base64.getEncoder().encodeToString(mine.public.encoded.takeLast(32).toByteArray())
        gcmSeal(key, tag, json.encodeToString(Reply.serializer(), Reply(pub, box)))
    }.getOrNull()

    /** The other side: this computer asking to join with a code another one shows. */
    inner class Joiner {
        private val mine = KeyPairGenerator.getInstance("X25519").generateKeyPair()

        fun request(name: String): String =
            gcmSeal(key, tag, json.encodeToString(Request.serializer(), Request(name, Base64.getEncoder().encodeToString(mine.public.encoded.takeLast(32).toByteArray()))))

        /** The group's secret from the answer to this one's request, or null for anything else. */
        fun secret(content: String): String? = runCatching {
            val reply = json.decodeFromString(Reply.serializer(), gcmOpen(key, tag, content)!!)
            gcmOpen(SecretKeySpec(shared(mine.private, reply.pub), "AES"), tag, reply.box)
        }.getOrNull()
    }

    /** Asks the computer showing this code to let this one in; its group's secret, or null after a minute. */
    suspend fun join(name: String): String? = withContext(Dispatchers.Default) {
        val joiner = Joiner()
        val signer = Schnorr.newPrivateKey()
        val pool = RelayPool(Together.RELAYS, buildJsonObject {
            put("kinds", JsonArray(listOf(JsonPrimitive(ConnectSession.KIND))))
            put("#t", JsonArray(listOf(JsonPrimitive(tag))))
            put("since", System.currentTimeMillis() / 1000 - 10)
        })
        try {
            withTimeoutOrNull(60_000) {
                // Said again and again: a relay may drop one, or the other computer not be listening yet.
                val asking = launch {
                    pool.start()
                    while (true) {
                        pool.publish(NostrEvent.signed(signer, ConnectSession.KIND, listOf(listOf("t", tag)), joiner.request(name)))
                        delay(3_000)
                    }
                }
                pool.events.mapNotNull { joiner.secret(it.content) }.first().also { asking.cancel() }
            }
        } finally {
            pool.close()
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val X509_PREFIX = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x6e, 0x03, 0x21, 0x00)

        /** The key both ends make from their own private key and the other's public one. */
        private fun shared(mine: java.security.PrivateKey, pub: String): ByteArray {
            val theirs = KeyFactory.getInstance("X25519").generatePublic(X509EncodedKeySpec(X509_PREFIX + Base64.getDecoder().decode(pub)))
            val secret = KeyAgreement.getInstance("X25519").run { init(mine); doPhase(theirs, true); generateSecret() }
            return ConnectGroup.hkdf(secret, "opentune/pair/secret", 32)
        }

        /** Null for anything but eight digits (spaces aside). */
        fun parse(text: String): PairCode? = text.filterNot(Char::isWhitespace).takeIf { it.matches(Regex("[0-9]{8}")) }?.let(::PairCode)

        fun random() = PairCode(SecureRandom().nextInt(100_000_000).toString().padStart(8, '0'))
    }
}
