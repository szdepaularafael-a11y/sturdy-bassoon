package br.nexus.archive

import android.content.Context
import java.io.File
import java.util.UUID

/** Persistencia dos artefatos (SharedPreferences). Implementa NalHost para a instrucao "track". */
class ArtifactStore(private val ctx: Context) : NalHost {
    private fun prefs() = ctx.getSharedPreferences("nova", Context.MODE_PRIVATE)

    fun all(): List<Artifact> = ArtifactCodec.decode(prefs().getString("arts", "") ?: "")

    fun save(l: List<Artifact>) { prefs().edit().putString("arts", ArtifactCodec.encode(l)).apply() }

    override fun track(name: String, f: File): String {
        val a = ArtifactLogic.create(f, UUID.randomUUID().toString().take(8))
        save(all().filter { it.path != a.path } + a)
        return a.id
    }
}
