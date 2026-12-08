package br.nexus.archive

import java.io.File

enum class ArtState { CONNECTED, MODIFIED, DISCONNECTED }

/** Artefato "fantasma": identidade logica persistente (id) separada do caminho; guarda o ultimo estado conhecido do arquivo. */
data class Artifact(val id: String, val name: String, val path: String, val size: Long, val mtime: Long, val sha256: String)

object ArtifactCodec {
    private fun clean(s: String): String = s.replace('|', '_').replace('\n', ' ')

    fun encode(list: List<Artifact>): String =
        list.joinToString("\n") { a -> listOf("NA1", clean(a.id), clean(a.name), clean(a.path), a.size, a.mtime, a.sha256).joinToString("|") }

    fun decode(text: String): List<Artifact> {
        val out = ArrayList<Artifact>()
        for (line in text.lines()) {
            val p = line.split("|")
            if (p.size != 7 || p[0] != "NA1") continue
            val size = p[4].toLongOrNull() ?: continue
            val mtime = p[5].toLongOrNull() ?: continue
            if (p[6].length != 64) continue
            out.add(Artifact(p[1], p[2], p[3], size, mtime, p[6]))
        }
        return out
    }
}

object ArtifactLogic {
    fun create(f: File, id: String): Artifact = Artifact(id, f.name, f.absolutePath, f.length(), f.lastModified(), Hashing.sha256(f))

    /** Compara o arquivo atual com o ultimo estado conhecido. Hash so e recalculado quando tamanho/data mudaram. */
    fun check(a: Artifact): ArtState {
        val f = File(a.path)
        if (!f.isFile) return ArtState.DISCONNECTED
        if (f.length() == a.size && f.lastModified() == a.mtime) return ArtState.CONNECTED
        return if (f.length() == a.size && Hashing.sha256(f) == a.sha256) ArtState.CONNECTED else ArtState.MODIFIED
    }

    /** Procura entre candidatos um arquivo com o mesmo conteudo (renomeado/movido). */
    fun reconnect(a: Artifact, candidates: List<File>): File? =
        candidates.firstOrNull { it.isFile && it.length() == a.size && Hashing.sha256(it) == a.sha256 }

    fun rebind(a: Artifact, f: File): Artifact = Artifact(a.id, f.name, f.absolutePath, f.length(), f.lastModified(), a.sha256)
}
