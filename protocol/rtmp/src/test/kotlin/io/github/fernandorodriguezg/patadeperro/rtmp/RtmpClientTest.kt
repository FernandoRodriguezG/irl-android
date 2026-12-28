package io.github.fernandorodriguezg.patadeperro.rtmp

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyStore
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.TrustManagerFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class RtmpClientTest {
    private val metadata = RtmpMetadata(VideoCodec.H264, 1280, 720, 30.0, 3_000_000, 128_000, 48_000)
    private val tag = FlvTag.aacFrame(20u, byteArrayOf(1, 2, 3))

    @Test
    fun `publishes and says goodbye`() {
        FakeRtmpServer().use { server ->
            publish(RtmpClient(), "rtmp" + server.url, listOf(tag))
            val messages = server.messages.get(5, TimeUnit.SECONDS)
            assertEquals(
                listOf(
                    "connect", "releaseStream", "FCPublish", "createStream", "publish", "FCUnpublish", "deleteStream",
                ),
                messages.mapNotNull { it.command() },
            )
            val audio = messages.single { it.type == RtmpMessage.TYPE_AUDIO }
            assertEquals(listOf(20u, 1u), listOf(audio.timestamp, audio.streamId))
            assertEquals(1, messages.count { it.type == RtmpMessage.TYPE_DATA_AMF0 })
        }
    }

    @Test
    fun `reports a refused stream without the stream key`() {
        val server = FakeRtmpServer { command ->
            if (command == "publish") {
                status("error", "NetStream.Publish.BadName", "secret-key is not valid")
            } else {
                accept(command)
            }
        }
        val exception = server.use {
            assertFailsWith<RtmpRejectedException> { publish(RtmpClient(), "rtmp" + server.url + "?token=1") }
        }
        assertEquals("NetStream.Publish.BadName", exception.code)
        assertFalse("secret-key" in exception.toString())
    }

    @Test
    fun `reports a server that hangs up`() {
        FakeRtmpServer { if (it == "createStream") disconnect() else accept(it) }.use { server ->
            assertFailsWith<RtmpClosedException> { publish(RtmpClient(), "rtmp" + server.url) }
        }
    }

    @Test
    fun `gives up on a silent server`() {
        FakeRtmpServer { }.use { server ->
            val client = RtmpClient(publishTimeout = 200.milliseconds)
            assertFailsWith<RtmpTimeoutException> { publish(client, "rtmp" + server.url) }
        }
    }

    @Test
    fun `gives up when the server stops taking data`() {
        val blocked = CompletableDeferred<Unit>()
        val server = FakeRtmpServer {
            accept(it)
            if (it == "publish") {
                runBlocking { blocked.await() }
            }
        }
        server.use {
            val client = RtmpClient(stallTimeout = 400.milliseconds)
            val large = FlvTag.aacFrame(0u, ByteArray(8_000_000))
            assertFailsWith<RtmpTimeoutException> { publish(client, "rtmp" + server.url, List(5) { large }) }
            blocked.complete(Unit)
        }
    }

    @Test
    fun `cancelling closes the connection`() {
        FakeRtmpServer().use { server ->
            runBlocking {
                val publishing = CompletableDeferred<Unit>()
                val job = async {
                    RtmpClient().publish(RtmpUrl.parse("rtmp" + server.url), metadata, Channel()) {
                        publishing.complete(Unit)
                    }
                }
                withTimeout(5.seconds) {
                    publishing.await()
                    job.cancelAndJoin()
                }
                assertTrue(job.isCancelled)
            }
            // It may see a normal end or a reset. What matters is that it does not wait forever.
            runCatching { server.messages.get(5, TimeUnit.SECONDS) }
                .onFailure { assertFalse(it is TimeoutException) }
        }
    }

    @Test
    fun `publishes over TLS to the right host`() {
        val context = tlsContext("localhost")
        FakeRtmpServer(context.serverSocketFactory.createServerSocket(0)).use { server ->
            publish(RtmpClient(context.socketFactory), "rtmps" + server.url, listOf(tag))
            assertTrue(server.messages.get(5, TimeUnit.SECONDS).any { it.type == RtmpMessage.TYPE_AUDIO })
        }
    }

    @Test
    fun `rejects a trusted certificate of another host`() {
        val context = tlsContext("attacker.example")
        FakeRtmpServer(context.serverSocketFactory.createServerSocket(0)).use { server ->
            assertFailsWith<SSLHandshakeException> { publish(RtmpClient(context.socketFactory), "rtmps" + server.url) }
            assertFailsWith<ExecutionException> { server.messages.get(5, TimeUnit.SECONDS) }
        }
    }

    private fun publish(client: RtmpClient, url: String, tags: List<FlvTag> = emptyList()) = runBlocking {
        val channel = Channel<FlvTag>(Channel.UNLIMITED)
        tags.forEach { channel.send(it) }
        channel.close()
        withTimeout(15.seconds) { client.publish(RtmpUrl.parse(url), metadata, channel) }
    }

    /** Uses the JDK's keytool, so that no private key has to live in the repository. */
    private fun tlsContext(host: String): SSLContext {
        val directory = Files.createTempDirectory("tls")
        val file = directory.resolve("key.p12")
        val password = "password"
        val keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString()
        val process = ProcessBuilder(
            keytool, "-genkeypair", "-alias", "test", "-keyalg", "EC", "-dname", "CN=$host", "-ext", "san=dns:$host",
            "-storetype", "PKCS12", "-keystore", file.toString(), "-storepass", password,
        ).redirectErrorStream(true).start()
        val log = process.inputStream.readAllBytes().decodeToString()
        check(process.waitFor() == 0) { log }
        val store = KeyStore.getInstance(file.toFile(), password.toCharArray())
        directory.toFile().deleteRecursively()
        val trusted = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setCertificateEntry("test", store.getCertificate("test"))
        }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(store, password.toCharArray())
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trust.init(trusted)
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, trust.trustManagers, null) }
    }
}
