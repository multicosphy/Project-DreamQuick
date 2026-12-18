package com.dreamquick.app.models

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal data class ModelFile(val name: String, val length: Long, val sha256: String)

enum class ModelPack(internal val playName: String, internal val files: List<ModelFile>) {
    SPEECH(
        "dream_speech",
        listOf(
            ModelFile("model.int8.onnx", 243371218, "f36a0433bcf096bd6d6f11b80a3ac8bed110bdca632fe0d731df8d1a84475945"),
            ModelFile("tokens.txt", 75756, "59aba8873a2ed1e122c25fee421e25f283b63290efbde85c1f01a853d83cb6e6"),
        ),
    ),
    SEMANTICS(
        "dream_semantics",
        listOf(
            ModelFile("model_qint8_arm64.onnx", 118412398, "783fea82d71a58179b830a4dbd2d58447e640609e98eedf9ffa12622d375a672"),
            ModelFile("tokenizer.json", 9081518, "2c3387be76557bd40970cec13153b3bbf80407865484b209e655e5e4729076b8"),
        ),
    );

    val bytes: Long get() = files.sumOf { it.length }
}

data class ModelStatus(
    val installed: Boolean,
    val bytes: Long,
    val corrupt: Boolean,
    val downloading: Boolean = false,
    val progress: Float? = null,
)

/** Only these two exact files in either order. Never trust sizes or paths supplied by the ZIP. */
internal object ModelArchive {
    fun extract(source: InputStream, staging: File, files: List<ModelFile>, checkActive: () -> Unit) {
        val remaining = files.associateBy { it.name }.toMutableMap()
        ZipInputStream(source.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val expected = requireNotNull(remaining.remove(entry.name)) { "Unexpected model file" }
                val target = File(staging, expected.name)
                check(target.createNewFile())
                target.outputStream().use { out ->
                    require(matches(zip, expected, out, checkActive)) { "Invalid model file" }
                    out.fd.sync()
                }
                zip.closeEntry()
            }
            require(remaining.isEmpty()) { "Missing model file" }
        }
    }

    fun matches(
        source: InputStream,
        expected: ModelFile,
        destination: OutputStream? = null,
        checkActive: () -> Unit = {},
    ): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var size = 0L
        while (true) {
            checkActive()
            val count = source.read(buffer)
            if (count < 0) break
            size += count
            if (size > expected.length) return false
            digest.update(buffer, 0, count)
            destination?.write(buffer, 0, count)
        }
        return size == expected.length && digest.digest().joinToString("") { "%02x".format(it) } == expected.sha256
    }

    /** Never recurse into a user-selected folder. Only files named in the pinned manifest are eligible. */
    fun discard(directory: File, files: List<ModelFile>) {
        check(!Files.isSymbolicLink(directory.toPath()))
        val children = checkNotNull(directory.listFiles())
        check(children.all { child ->
            child.isFile && !Files.isSymbolicLink(child.toPath()) && files.any { it.name == child.name }
        })
        children.forEach { Files.delete(it.toPath()) }
        Files.delete(directory.toPath())
    }
}
