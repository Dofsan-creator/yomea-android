package org.koitharu.kotatsu.core.parser.bundle

import android.os.Build
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.koitharu.kotatsu.parsers.ParsersApi
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

/** The optional fixture is the DEX produced by checkParsersBundle with the same parsersVersion. */
class SignedParserBundleTest {
	@Test fun installReloadRejectAndFallBack() {
		val instrumentation = InstrumentationRegistry.getInstrumentation()
		val assets = instrumentation.context.assets
		assumeTrue(Build.VERSION.SDK_INT >= 26)
		val included = assets.list("").orEmpty().contains("classes.dex")
		if (InstrumentationRegistry.getArguments().getString("requireBundle") == "1") {
			assertTrue("Rebuild with -PyomeaBundleTest", included)
		}
		assumeTrue(included)
		val context = instrumentation.targetContext
		val root = createTempDirectory(context.cacheDir.toPath(), "yomea-bundle-test-").toFile()
		val builtIn = ActiveParsers.builtIn
		val version = builtIn.version
		val keygen = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
		val keys = keygen.generateKeyPair()
		fun store() = ParserBundleStore(root, listOf(keys.public), context.classLoader)
		fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
		try {
			val zip = store().newDownloadFile()
			val dex = assets.open("classes.dex").use { it.readBytes() }
			ZipOutputStream(zip.outputStream()).use {
				it.putNextEntry(ZipEntry("classes.dex"))
				it.write(dex)
				it.closeEntry()
			}
			val entry = JSONObject().put("name", "classes.dex").put("size", dex.size)
				.put("sha256", dex.toByteString().sha256().hex())
			val payload = JSONObject().put("format", 1).put("api", ParsersApi.VERSION)
				.put("version", version).put("revision", "test").put("minSdk", 26)
				.put("file", "bundle.zip").put("size", zip.length())
				.put("sha256", zip.readBytes().toByteString().sha256().hex())
				.put("dex", JSONArray().put(entry)).toString().toByteArray()
			val signature = Signature.getInstance("SHA256withECDSA").run {
				initSign(keys.private)
				update(payload)
				sign()
			}
			val envelope = JSONObject().put("payload", encode(payload))
				.put("signature", encode(signature)).toString().toByteArray()
			val other = ParserBundleStore(root, listOf(keygen.generateKeyPair().public), context.classLoader)
			assertThrows(ParsersManifestException::class.java) { other.install(envelope, zip) }
			assertFalse(store().has(version))
			store().install(envelope, zip)
			assertTrue(zip.delete())
			val loaded = store().load(version)
			assertNotSame(builtIn, loaded)
			assertTrue(ParserBundleStore.isCodeOf(loaded, loaded.javaClass.name))
			assertNotNull(loaded.findSource("PEPPER_CARROT_FR"))
			assertTrue(ActiveParsers.isBuiltIn)
			ActiveParsers.activate(loaded)
			try {
				assertSame(loaded, ActiveParsers.bundle)
				assertNotNull(ActiveParsers.findSource("MANGASORIGINES"))
			} finally {
				ActiveParsers.deactivate(loaded)
			}
			assertSame(builtIn, ActiveParsers.bundle)
			// Replace the file, leaving the mapped read-only inode untouched.
			val target = File(root, "v$version/classes.dex")
			assertTrue(target.delete())
			RandomAccessFile(target, "rw").use {
				it.write(dex)
				it.seek(64)
				it.write(dex[64].toInt() xor 1)
			}
			assertThrows(ParsersFilesException::class.java) { store().load(version) }
		} finally {
			root.deleteRecursively()
		}
	}
}
