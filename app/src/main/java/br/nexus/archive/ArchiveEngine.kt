package br.nexus.archive

import java.io.File
import java.util.zip.ZipFile

data class ZEntry(val name: String, val size: Long, val packed: Long, val dir: Boolean)

/** Motor ZIP (ZIP/APK/JAR/Office) usando java.util.zip. 7z/RAR/GZIP sao RECONHECIDOS pelo registro, mas NAO extraidos nesta versao. */
object ArchiveEngine {
    fun list(f: File, limit: Int = 2000): List<ZEntry> {
        return ZipFile(f).use { z ->
            val out = ArrayList<ZEntry>()
            val en = z.entries()
            while (en.hasMoreElements() && out.size < limit) {
                val e = en.nextElement()
                out.add(ZEntry(e.name, e.size, e.compressedSize, e.isDirectory))
            }
            out
        }
    }

    /** Extrai com protecao contra zip-slip e limite de bytes. Retorna a quantidade de arquivos extraidos. */
    fun extract(f: File, dest: File, maxBytes: Long = 2L * 1024 * 1024 * 1024): Int {
        dest.mkdirs()
        val base = dest.canonicalFile
        var files = 0
        var total = 0L
        ZipFile(f).use { z ->
            val en = z.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                val out = File(base, e.name).canonicalFile
                if (out != base && !out.path.startsWith(base.path + File.separator)) throw SecurityException("entrada fora do destino: " + e.name)
                if (e.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                z.getInputStream(e).use { ins ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val r = ins.read(buf)
                            if (r < 0) break
                            total += r
                            if (total > maxBytes) throw IllegalStateException("limite de tamanho excedido")
                            os.write(buf, 0, r)
                        }
                    }
                }
                files++
            }
        }
        return files
    }

    /** Le todas as entradas (verifica CRC). Retorna quantas entradas foram lidas; lanca excecao se houver corrupcao. */
    fun testZip(f: File): Int {
        var n = 0
        ZipFile(f).use { z ->
            val en = z.entries()
            val buf = ByteArray(65536)
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                if (!e.isDirectory) z.getInputStream(e).use { ins -> while (ins.read(buf) >= 0) { } }
                n++
            }
        }
        return n
    }

    /** Resumo estrutural de um APK (ZIP). NAO decodifica o manifesto binario nem recupera codigo-fonte. */
    fun apkSummary(f: File): String {
        val l = list(f, 100000)
        val dex = l.count { it.name.matches(Regex("classes\\d*\\.dex")) }
        val abis = l.filter { it.name.startsWith("lib/") && it.name.count { c -> c == '/' } >= 2 }.map { it.name.split("/")[1] }.distinct()
        val manifest = l.any { it.name == "AndroidManifest.xml" }
        return "entradas " + l.size + " | manifesto " + (if (manifest) "presente" else "AUSENTE") + " | dex " + dex + " | ABIs " + (if (abis.isEmpty()) "nenhuma" else abis.joinToString(",")) +
            " | res " + l.count { it.name.startsWith("res/") } + " | assets " + l.count { it.name.startsWith("assets/") }
    }
}
