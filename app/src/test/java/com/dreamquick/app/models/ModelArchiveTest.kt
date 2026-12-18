package com.dreamquick.app.models

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelArchiveTest {
    @get:Rule val temp = TemporaryFolder()
    private val payload = "abc".toByteArray()
    private val files = listOf(
        ModelFile("weights", 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
        ModelFile("words", 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
    )

    private fun archive(vararg entries: Pair<String, ByteArray>) = ByteArrayOutputStream().also { destination ->
        ZipOutputStream(destination).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }.toByteArray().inputStream()

    @Test fun extractsExactFileSetRegardlessOfOrder() {
        val stage = temp.newFolder()
        ModelArchive.extract(archive("words" to payload, "weights" to payload), stage, files) {}
        files.forEach { assertArrayEquals(payload, File(stage, it.name).readBytes()) }
        ModelArchive.discard(stage, files)
        assertFalse(stage.exists())
    }

    @Test fun rejectsSubstitutionMissingEntryTraversalAndUnexpectedFiles() {
        for (input in listOf(
            archive("weights" to "abd".toByteArray(), "words" to payload),
            archive("weights" to payload),
            archive("../escape" to payload),
            archive("weights" to payload, "words" to payload, "plugin.so" to payload),
        )) {
            val stage = temp.newFolder()
            assertThrows(IllegalArgumentException::class.java) { ModelArchive.extract(input, stage, files) {} }
            assertFalse(File(temp.root, "escape").exists())
        }
    }

    @Test fun limitsExpandedBytesBeforeWriting() {
        val stage = temp.newFolder()
        assertThrows(IllegalArgumentException::class.java) {
            ModelArchive.extract(archive("weights" to ByteArray(500000)), stage, files) {}
        }
        assertTrue(File(stage, "weights").length() <= 3)
    }

    @Test fun cancellationStopsExtraction() {
        val stage = temp.newFolder()
        assertThrows(InterruptedException::class.java) {
            ModelArchive.extract(archive("weights" to payload), stage, files) { throw InterruptedException() }
        }
        assertFalse(File(stage, "words").exists())
    }

    @Test fun unrelatedFilesPreventRemoval() {
        val stage = temp.newFolder()
        val unknown = File(stage, "dream.m4a").apply { writeBytes(payload) }
        assertThrows(IllegalStateException::class.java) { ModelArchive.discard(stage, files) }
        assertArrayEquals(payload, unknown.readBytes())
    }
}
