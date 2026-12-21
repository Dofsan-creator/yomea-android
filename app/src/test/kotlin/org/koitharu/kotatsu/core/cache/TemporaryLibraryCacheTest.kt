package org.koitharu.kotatsu.core.cache

import coil3.disk.DiskCache
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TemporaryLibraryCacheTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private val capacity = 32_768L

    private class LocalHttpServer : AutoCloseable {

        private val server = ServerSocket(
            0,
            16,
            InetAddress.getByName("127.0.0.1"),
        )

        private val failure =
            AtomicReference<Throwable?>(null)

        val baseUrl: String
            get() = "http://127.0.0.1:${server.localPort}"

        private val worker = thread(
            start = true,
            isDaemon = true,
            name = "yomea-cache-test-server",
        ) {
            try {
                while (!server.isClosed) {
                    server.accept().use { socket ->

                        socket.soTimeout = 5000

                        val reader = socket
                            .getInputStream()
                            .bufferedReader(Charsets.US_ASCII)

                        val requestLine = reader.readLine()

                        if (requestLine != null) {

                            while (true) {
                                val line = reader.readLine()
                                if (line.isNullOrEmpty()) break
                            }

                            val payload = ByteArray(4096) {
                                65.toByte()
                            }

                            val headers = (
                                "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/octet-stream\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Cache-Control: public, max-age=3600\r\n" +
                                "Connection: close\r\n" +
                                "\r\n"
                            ).toByteArray(Charsets.US_ASCII)

                            val output = socket.getOutputStream()

                            output.write(headers)
                            output.write(payload)
                            output.flush()
                        }
                    }
                }
            } catch (error: SocketException) {
                if (!server.isClosed) {
                    failure.set(error)
                }
            } catch (error: Throwable) {
                failure.set(error)
            }
        }

        override fun close() {
            server.close()
            worker.join(6000)

            check(!worker.isAlive) {
                "Local HTTP server did not stop"
            }

            failure.get()?.let {
                throw AssertionError(
                    "Local HTTP server failed",
                    it,
                )
            }
        }
    }

    private fun withHttpCache(
        block: (Cache, OkHttpClient, String) -> Unit,
    ) {
        LocalHttpServer().use { server ->

            val cache = Cache(
                temporary.newFolder(),
                capacity,
            )

            val client = OkHttpClient.Builder()
                .cache(cache)
                .proxy(java.net.Proxy.NO_PROXY)
                .build()

            try {
                block(
                    cache,
                    client,
                    server.baseUrl,
                )
            } finally {
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
                cache.close()
            }
        }
    }

    private fun request(
        client: OkHttpClient,
        url: String,
    ): Boolean {

        val request = Request.Builder()
            .url(url)
            .build()

        return client.newCall(request).execute().use {
            assertTrue(it.isSuccessful)

            val cached = it.cacheResponse != null

            assertEquals(
                4096,
                it.body!!.bytes().size,
            )

            cached
        }
    }

    @Test
    fun httpRepeatedWritesRemainBounded() {
        withHttpCache { cache, client, base ->

            for (index in 0 until 40) {
                request(client, "$base/item/$index")
            }

            cache.flush()

            assertTrue(cache.size() > 0L)
            assertTrue(cache.size() <= capacity)
        }
    }

    @Test
    fun httpRecentResponseIsReusable() {
        withHttpCache { cache, client, base ->

            for (index in 0 until 40) {
                request(client, "$base/item/$index")
            }

            cache.flush()

            assertTrue(
                request(client, "$base/item/39")
            )

            assertTrue(cache.size() <= capacity)

            assertTrue(
                !request(client, "$base/item/0")
            )
        }
    }

    @Test
    fun httpEvictionPreservesExternalFiles() {

        val protected = File(
            temporary.root,
            "download.cbz",
        )

        protected.writeText("protected-download")

        withHttpCache { cache, client, base ->

            request(client, "$base/item/1")
            cache.flush()

            assertTrue(cache.size() > 0L)

            cache.evictAll()
            cache.flush()

            assertEquals(0L, cache.size())

            assertEquals(
                "protected-download",
                protected.readText(),
            )
        }
    }

    private fun withCoilCache(
        block: (DiskCache) -> Unit,
    ) {
        val cache = DiskCache.Builder()
            .directory(
                temporary.newFolder().toOkioPath()
            )
            .maxSizeBytes(capacity)
            .build()

        try {
            block(cache)
        } finally {
            cache.shutdown()
        }
    }

    private fun writeImage(
        cache: DiskCache,
        key: String,
    ) {
        val editor = requireNotNull(
            cache.openEditor(key)
        )

        try {
            cache.fileSystem.write(editor.data) {
                write(
                    ByteArray(4096) {
                        66.toByte()
                    }
                )
            }

            cache.fileSystem.write(editor.metadata) {
                writeUtf8("test-metadata")
            }
        } catch (error: Throwable) {
            editor.abort()
            throw error
        }

        editor.commit()
    }

    private fun awaitCoilTrim(cache: DiskCache) {

        repeat(100) {
            if (cache.size <= capacity) return

            Thread.sleep(50)
        }

        assertTrue(
            "Coil cache did not trim in time",
            cache.size <= capacity,
        )
    }

    @Test
    fun coilRepeatedWritesRemainBounded() {

        withCoilCache { cache ->

            for (index in 0 until 40) {
                writeImage(cache, "image-$index")
                awaitCoilTrim(cache)
            }

            assertTrue(cache.size > 0L)
            assertTrue(cache.size <= capacity)
        }
    }

    @Test
    fun coilRecentImageIsReusable() {

        withCoilCache { cache ->

            for (index in 0 until 40) {
                writeImage(cache, "image-$index")
                awaitCoilTrim(cache)
            }

            val snapshot = cache.openSnapshot("image-39")

            assertNotNull(snapshot)

            snapshot!!.use {

                val size = cache.fileSystem
                    .metadata(it.data).size

                assertEquals(4096L, size)
            }

            val oldSnapshot = cache.openSnapshot("image-0")

            try {
                assertNull(oldSnapshot)
            } finally {
                oldSnapshot?.close()
            }
        }
    }

    @Test
    fun coilClearPreservesExternalFiles() {

        val protected = File(
            temporary.root,
            "download.cbz",
        )

        protected.writeText("protected-download")

        withCoilCache { cache ->

            writeImage(cache, "image-1")

            cache.clear()

            assertNull(
                cache.openSnapshot("image-1")
            )

            assertEquals(0L, cache.size)

            assertEquals(
                "protected-download",
                protected.readText(),
            )
        }
    }
}
