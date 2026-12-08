package br.nexus.archive

data class Format(val id: String, val label: String, val confidence: Int)

/** Registro de formatos: a identificacao usa a ASSINATURA (magic bytes); a extensao so conta como evidencia fraca (confianca 40). */
object FormatRegistry {
    val ZIPLIKE: Set<String> = setOf("zip", "apk", "jar", "office")

    private fun starts(h: ByteArray, vararg b: Int): Boolean {
        if (h.size < b.size) return false
        for (i in b.indices) if ((h[i].toInt() and 0xFF) != b[i]) return false
        return true
    }

    private fun looksText(h: ByteArray): Boolean {
        if (h.isEmpty()) return false
        for (x in h) { val v = x.toInt() and 0xFF; if (v == 0) return false; if (v < 9 || (v in 14..31)) return false }
        return true
    }

    fun detect(header: ByteArray, name: String): Format {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (starts(header, 0x50, 0x4B, 0x03, 0x04)) {
            return when (ext) {
                "apk" -> Format("apk", "Pacote Android (APK, ZIP)", 95)
                "jar" -> Format("jar", "JAR (ZIP)", 92)
                "docx", "xlsx", "pptx" -> Format("office", "Documento Office (ZIP)", 90)
                else -> Format("zip", "ZIP", 95)
            }
        }
        if (starts(header, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)) return Format("7z", "7-Zip", 98)
        if (starts(header, 0x52, 0x61, 0x72, 0x21)) return Format("rar", "RAR", 98)
        if (starts(header, 0x1F, 0x8B)) return Format("gzip", "GZIP", 95)
        if (starts(header, 0x89, 0x50, 0x4E, 0x47)) return Format("png", "Imagem PNG", 98)
        if (starts(header, 0xFF, 0xD8, 0xFF)) return Format("jpeg", "Imagem JPEG", 95)
        if (starts(header, 0x67, 0x6C, 0x54, 0x46)) return Format("glb", "Modelo 3D GLB (glTF binario)", 98)
        if (starts(header, 0x7F, 0x45, 0x4C, 0x46)) return Format("elf", "Binario ELF", 98)
        if (starts(header, 0x64, 0x65, 0x78, 0x0A)) return Format("dex", "Android DEX", 98)
        if (starts(header, 0x25, 0x50, 0x44, 0x46)) return Format("pdf", "PDF", 98)
        if (starts(header, 0x53, 0x51, 0x4C, 0x69, 0x74, 0x65, 0x20)) return Format("sqlite", "Banco SQLite", 98)
        if (looksText(header)) {
            val first = header.firstOrNull { it.toInt() != 32 && it.toInt() != 10 && it.toInt() != 13 && it.toInt() != 9 }?.toInt() ?: 0
            return when (ext) {
                "gltf" -> if (first == '{'.code) Format("gltf", "glTF (JSON)", 85) else Format("text", "Texto (extensao gltf, conteudo nao JSON)", 40)
                "json" -> if (first == '{'.code || first == '['.code) Format("json", "JSON", 85) else Format("text", "Texto (extensao json, conteudo nao JSON)", 40)
                "xml", "html", "css", "js", "kt", "java", "cs", "py", "sh", "md", "txt", "gradle", "kts", "yml", "yaml" -> Format("text:" + ext, "Texto / codigo (." + ext + ")", 70)
                else -> Format("text", "Texto", 60)
            }
        }
        return Format("unknown", "Desconhecido (binario sem assinatura conhecida)", 0)
    }
}
