package br.nexus.archive

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class NalError(msg: String) : Exception(msg)

data class Cmd(val line: Int, val name: String, val args: List<String>)

interface NalHost { fun track(name: String, f: File): String }

data class GlbHeader(val version: Int, val length: Int, val jsonLength: Int)

object GlbParser {
    fun parseHeader(b: ByteArray): GlbHeader {
        if (b.size < 20) throw NalError("cabecalho GLB incompleto")
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        if (bb.getInt(0) != 0x46546C67) throw NalError("assinatura glTF ausente")
        val chunkType = bb.getInt(16)
        if (chunkType != 0x4E4F534A) throw NalError("primeiro chunk nao e JSON")
        return GlbHeader(bb.getInt(4), bb.getInt(8), bb.getInt(12))
    }
}

/** NAL (NEXUS ARTIFACT LANGUAGE): linguagem declarativa. Uma instrucao por linha; # inicia comentario. Nao executa shell. */
object NalParser {
    val SPECS: Map<String, IntRange> = linkedMapOf(
        "artifact" to 1..1, "source" to 1..1, "target" to 1..1, "detect" to 0..0, "hash" to 0..0, "list" to 0..0,
        "extract" to 0..1, "verify" to 0..0, "apk" to 0..0, "glb" to 0..0, "track" to 0..1, "snapshot" to 0..0, "report" to 0..0, "end" to 0..0
    )

    fun tokenizeLine(s: String, n: Int): List<String> {
        val t = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var has = false
        for (ch in s) {
            if (q) { if (ch == '"') q = false else sb.append(ch) }
            else if (ch == '"') { q = true; has = true }
            else if (ch == '#') break
            else if (ch == ' ' || ch == '\t') { if (sb.isNotEmpty() || has) { t.add(sb.toString()); sb.setLength(0); has = false } }
            else sb.append(ch)
        }
        if (q) throw NalError("linha " + n + ": aspas nao fechadas")
        if (sb.isNotEmpty() || has) t.add(sb.toString())
        return t
    }

    fun parse(src: String): List<Cmd> {
        val out = ArrayList<Cmd>()
        var n = 0
        for (raw in src.lines()) {
            n++
            val t = tokenizeLine(raw, n)
            if (t.isEmpty()) continue
            val verb = t[0].lowercase()
            val spec = SPECS[verb] ?: throw NalError("linha " + n + ": instrucao desconhecida \"" + t[0] + "\"")
            val argc = t.size - 1
            if (argc !in spec) throw NalError("linha " + n + ": \"" + verb + "\" espera " + spec.first + ".." + spec.last + " argumento(s), recebeu " + argc)
            out.add(Cmd(n, verb, t.drop(1)))
        }
        return out
    }
}

class NalRuntime(private val root: File, private val allowWrite: Boolean, private val host: NalHost?) {
    private var name = "artefato"
    private var source: File? = null
    private var target: File? = null
    private var hash: String? = null
    private var fmt: Format? = null

    fun run(cmds: List<Cmd>): List<String> {
        val out = ArrayList<String>()
        for (c in cmds) {
            try { out.add(exec(c)) }
            catch (e: NalError) { out.add("X linha " + c.line + ": " + e.message); break }
            catch (e: Exception) { out.add("X linha " + c.line + ": " + (e.message ?: e.javaClass.simpleName)); break }
        }
        return out
    }

    private fun inside(p: String): File {
        val given = File(p)
        val f = (if (given.isAbsolute) given else File(root, p)).canonicalFile
        val r = root.canonicalFile
        if (f != r && !f.path.startsWith(r.path + File.separator)) throw NalError("caminho fora da area concedida: " + p)
        return f
    }

    private fun need(): File = source ?: throw NalError("defina source antes")

    private fun header(f: File): ByteArray = f.inputStream().use { ins ->
        val b = ByteArray(32)
        val n = ins.read(b)
        if (n <= 0) ByteArray(0) else b.copyOf(n)
    }

    private fun exec(c: Cmd): String {
        return when (c.name) {
            "artifact" -> { name = c.args[0]; "OK artefato \"" + name + "\"" }
            "source" -> {
                val f = inside(c.args[0])
                if (!f.isFile) throw NalError("source nao e um arquivo existente: " + c.args[0])
                source = f; hash = null; fmt = null
                "OK source " + f.name + " (" + f.length() + " bytes)"
            }
            "target" -> { target = inside(c.args[0]); "OK target " + target!!.path }
            "detect" -> { val f = need(); val fm = FormatRegistry.detect(header(f), f.name); fmt = fm; "OK formato: " + fm.label + " (confianca " + fm.confidence + "%)" }
            "hash" -> { hash = Hashing.sha256(need()); "OK sha256 " + hash }
            "list" -> {
                val l = ArchiveEngine.list(need(), 50)
                "OK " + l.size + " entrada(s) (max 50):\n" + l.joinToString("\n") { "  " + it.name + " (" + it.size + " B)" }
            }
            "extract" -> {
                if (!allowWrite) throw NalError("extract exige permissao de escrita")
                val dest = if (c.args.isNotEmpty()) inside(c.args[0]) else (target ?: throw NalError("extract sem destino: use target ou um argumento"))
                val n = ArchiveEngine.extract(need(), dest)
                "OK extraidos " + n + " arquivo(s) para " + dest.path
            }
            "verify" -> {
                val f = need()
                val before = hash
                val now = Hashing.sha256(f)
                hash = now
                val fm = fmt ?: FormatRegistry.detect(header(f), f.name)
                var msg = "sha256 " + (if (before == null) "calculado" else if (before == now) "igual ao anterior (estavel)" else "DIFERENTE do anterior (o arquivo mudou)")
                if (fm.id in FormatRegistry.ZIPLIKE) msg += " | ZIP: CRC lido em " + ArchiveEngine.testZip(f) + " entrada(s)"
                "OK " + msg
            }
            "apk" -> "OK " + ArchiveEngine.apkSummary(need())
            "glb" -> {
                val f = need()
                val head = f.inputStream().use { s -> val buf = ByteArray(20); val r = s.read(buf); if (r <= 0) ByteArray(0) else buf.copyOf(r) }
                val h = GlbParser.parseHeader(head)
                "OK GLB v" + h.version + ", comprimento declarado " + h.length + " B (arquivo " + f.length() + " B" + (if (h.length.toLong() != f.length()) " - DIVERGENTE" else "") + "), chunk JSON " + h.jsonLength + " B"
            }
            "track" -> {
                val hst = host ?: throw NalError("rastreamento indisponivel neste ambiente")
                val id = hst.track(if (c.args.isNotEmpty()) c.args[0] else name, need())
                "OK artefato rastreado, id " + id
            }
            "snapshot" -> {
                if (!allowWrite) throw NalError("snapshot exige permissao de escrita")
                "OK copia de trabalho: " + FileOps.snapshot(need(), root).path
            }
            "report" -> "RELATORIO " + name + ": source=" + (source?.name ?: "-") + " | formato=" + (fmt?.id ?: "nao detectado") + " | sha256=" + (hash ?: "nao calculado")
            "end" -> "OK fim"
            else -> throw NalError("instrucao nao implementada: " + c.name)
        }
    }
}
