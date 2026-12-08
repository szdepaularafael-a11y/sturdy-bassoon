package br.nexus.archive

import java.io.File

/** Operacoes nao destrutivas: excluir = mover para lixeira com diario; desfazer restaura a ultima exclusao. */
object FileOps {
    private const val TRASH = ".nova_trash"

    fun trash(f: File, root: File): File {
        if (!f.exists()) throw IllegalArgumentException("arquivo nao existe")
        val dir = File(root, TRASH)
        dir.mkdirs()
        val dest = File(dir, System.currentTimeMillis().toString() + "_" + f.name)
        if (!f.renameTo(dest)) {
            if (f.isDirectory) throw IllegalStateException("nao foi possivel mover a pasta para a lixeira (outro volume)")
            f.copyTo(dest)
            if (!f.delete()) { dest.delete(); throw IllegalStateException("nao foi possivel remover o original") }
        }
        File(dir, "journal.txt").appendText(System.currentTimeMillis().toString() + "|" + f.absolutePath.replace('|', '_') + "|" + dest.name + "\n")
        return dest
    }

    /** Restaura a ultima exclusao registrada. Retorna o caminho restaurado ou lanca excecao com o motivo. */
    fun undoLast(root: File): File {
        val dir = File(root, TRASH)
        val j = File(dir, "journal.txt")
        if (!j.isFile) throw IllegalStateException("nada para desfazer")
        val lines = j.readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) throw IllegalStateException("nada para desfazer")
        val p = lines.last().split("|")
        if (p.size != 3) throw IllegalStateException("diario corrompido")
        val orig = File(p[1])
        val inTrash = File(dir, p[2])
        if (!inTrash.exists()) throw IllegalStateException("item nao esta mais na lixeira")
        if (orig.exists()) throw IllegalStateException("ja existe um arquivo em " + orig.path)
        orig.parentFile?.mkdirs()
        if (!inTrash.renameTo(orig)) { inTrash.copyTo(orig); inTrash.delete() }
        j.writeText(lines.dropLast(1).joinToString("\n") + (if (lines.size > 1) "\n" else ""))
        return orig
    }

    fun snapshot(f: File, root: File): File {
        val dir = File(root, ".nova_snapshots")
        dir.mkdirs()
        val dest = File(dir, System.currentTimeMillis().toString() + "_" + f.name)
        f.copyTo(dest)
        return dest
    }
}
