package br.nexus.archive

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EngineTest {
    private fun tmp(): File = Files.createTempDirectory("nx").toFile()

    private fun makeZip(f: File, vararg entries: Pair<String, String>) {
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, c) in entries) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
    }

    @Test fun formatBySignatureNotExtension() {
        assertEquals("zip", FormatRegistry.detect(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0), "a.bin").id)
        assertEquals("apk", FormatRegistry.detect(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0), "app.apk").id)
        assertEquals("png", FormatRegistry.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0), "x.txt").id)
        assertEquals("unknown", FormatRegistry.detect(byteArrayOf(0, 1, 2, 3), "fake.json").id)
        assertEquals("json", FormatRegistry.detect("{\"a\":1}".toByteArray(), "a.json").id)
    }

    @Test fun sha256KnownVector() {
        val d = tmp(); val f = File(d, "h.txt"); f.writeText("hello")
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", Hashing.sha256(f))
    }

    @Test fun artifactLifecycle() {
        val d = tmp(); val f = File(d, "a.txt"); f.writeText("hello")
        val a = ArtifactLogic.create(f, "id1")
        assertEquals(ArtState.CONNECTED, ArtifactLogic.check(a))
        f.writeText("world"); f.setLastModified(a.mtime + 5000)
        assertEquals(ArtState.MODIFIED, ArtifactLogic.check(a))
        f.writeText("hello"); f.setLastModified(a.mtime + 9000)
        assertEquals(ArtState.CONNECTED, ArtifactLogic.check(a))
        val g = File(d, "renamed.txt"); assertTrue(f.renameTo(g))
        assertEquals(ArtState.DISCONNECTED, ArtifactLogic.check(a))
        val found = ArtifactLogic.reconnect(a, listOf(g))
        assertNotNull(found)
        assertEquals("id1", ArtifactLogic.rebind(a, found!!).id)
        val back = ArtifactCodec.decode(ArtifactCodec.encode(listOf(a)))
        assertEquals(listOf(a), back)
    }

    @Test fun zipListExtractAndSlip() {
        val d = tmp(); val z = File(d, "t.zip"); makeZip(z, "a.txt" to "AAA", "dir/b.txt" to "BBB")
        assertEquals(2, ArchiveEngine.list(z).size)
        assertEquals(2, ArchiveEngine.testZip(z))
        val out = File(d, "out")
        assertEquals(2, ArchiveEngine.extract(z, out))
        assertEquals("BBB", File(out, "dir/b.txt").readText())
        val evil = File(d, "evil.zip"); makeZip(evil, "../evil.txt" to "x")
        try { ArchiveEngine.extract(evil, File(d, "o2")); fail("deveria bloquear zip-slip") } catch (e: SecurityException) { }
        assertFalse(File(d, "evil.txt").exists())
    }

    @Test fun trashAndUndo() {
        val root = tmp(); val f = File(root, "x.txt"); f.writeText("data")
        FileOps.trash(f, root)
        assertFalse(f.exists())
        val back = FileOps.undoLast(root)
        assertEquals("data", back.readText())
        try { FileOps.undoLast(root); fail("nao ha mais o que desfazer") } catch (e: IllegalStateException) { }
    }

    @Test fun nalParserDiagnostics() {
        try { NalParser.parse("voar \"x\""); fail() } catch (e: NalError) { assertTrue(e.message!!.contains("linha 1")) }
        try { NalParser.parse("source \"aberto"); fail() } catch (e: NalError) { assertTrue(e.message!!.contains("aspas")) }
        try { NalParser.parse("detect extra"); fail() } catch (e: NalError) { assertTrue(e.message!!.contains("argumento")) }
        assertEquals(2, NalParser.parse("# c\nartifact \"a\"\n\ndetect # fim").size)
    }

    @Test fun nalRunsAndEnforcesPolicy() {
        val root = tmp(); val z = File(root, "t.zip"); makeZip(z, "a.txt" to "AAA", "b.txt" to "BBB")
        val script = "artifact \"t\"\nsource \"" + z.absolutePath + "\"\ndetect\nhash\nverify\nreport"
        val out = NalRuntime(root, false, null).run(NalParser.parse(script))
        assertEquals(6, out.size)
        assertTrue(out[4].contains("estavel") && out[4].contains("CRC lido em 2"))
        val bad = NalRuntime(root, false, null).run(NalParser.parse("source \"/etc/passwd\""))
        assertTrue(bad[0].startsWith("X") && bad[0].contains("fora da area"))
        val ro = NalRuntime(root, false, null).run(NalParser.parse("source \"" + z.absolutePath + "\"\nextract \"" + root.absolutePath + "/o\""))
        assertTrue(ro.last().contains("exige permissao"))
    }

    @Test fun glbHeader() {
        val bb = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x46546C67); bb.putInt(2); bb.putInt(20); bb.putInt(0); bb.putInt(0x4E4F534A)
        val h = GlbParser.parseHeader(bb.array())
        assertEquals(2, h.version)
        try { GlbParser.parseHeader(ByteArray(20)); fail() } catch (e: NalError) { }
    }
}
