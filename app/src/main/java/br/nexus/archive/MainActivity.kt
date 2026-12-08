package br.nexus.archive

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    private val lime = Color.parseColor("#C6FF00")
    private lateinit var pathTv: TextView
    private lateinit var status: TextView
    private lateinit var listView: ListView
    private lateinit var store: ArtifactStore
    private var cur: File = Environment.getExternalStorageDirectory()
    private var items: List<File> = emptyList()

    private val root: File get() = Environment.getExternalStorageDirectory()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ArtifactStore(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Color.parseColor("#05070A"))
        col.setPadding(dp(12), dp(28), dp(12), dp(8))
        val title = TextView(this)
        title.text = "NOVA ARCHIVE X"
        title.setTextColor(lime)
        title.textSize = 20f
        col.addView(title)
        pathTv = TextView(this)
        pathTv.setTextColor(Color.parseColor("#8FA39A"))
        pathTv.textSize = 11f
        col.addView(pathTv)
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.addView(btn("Subir") { cur.parentFile?.let { p -> if (p.canonicalPath.startsWith(root.canonicalPath)) load(p) } })
        bar.addView(btn("NAL") { nalConsole() })
        bar.addView(btn("Artefatos") { artifacts() })
        bar.addView(btn("Desfazer exclusao") { work("Desfazer") { "Restaurado: " + FileOps.undoLast(root).path } })
        bar.addView(btn("Permissao") { requestAccess() })
        val hs = HorizontalScrollView(this)
        hs.addView(bar)
        col.addView(hs)
        status = TextView(this)
        status.setTextColor(Color.parseColor("#FF9100"))
        status.textSize = 12f
        col.addView(status)
        listView = ListView(this)
        col.addView(listView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(col)
        listView.setOnItemClickListener { _, _, pos, _ -> val f = items[pos]; if (f.isDirectory) load(f) else fileMenu(f) }
        listView.setOnItemLongClickListener { _, _, pos, _ -> fileMenu(items[pos]); true }
    }

    override fun onResume() {
        super.onResume()
        if (!hasAccess()) {
            status.text = "Conceda 'Acesso a todos os arquivos' (botao Permissao) para navegar."
        } else {
            status.text = ""
            load(if (cur.isDirectory) cur else root)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun btn(t: String, on: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.isAllCaps = false
        b.setOnClickListener { on() }
        return b
    }

    private fun hasAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED

    private fun requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + packageName))) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        } else {
            requestPermissions(arrayOf("android.permission.WRITE_EXTERNAL_STORAGE"), 1)
        }
    }

    private fun human(n: Long): String =
        if (n < 1024) n.toString() + " B" else if (n < 1048576) String.format("%.1f KB", n / 1024.0) else String.format("%.1f MB", n / 1048576.0)

    private fun load(dir: File) {
        cur = dir
        pathTv.text = dir.path
        val arr = dir.listFiles()
        if (arr == null) { status.text = "Sem acesso a esta pasta."; items = emptyList(); listView.adapter = null; return }
        items = arr.filter { !it.name.startsWith(".nova_") }.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        val labels = items.map { if (it.isDirectory) "[pasta] " + it.name else it.name + "   " + human(it.length()) }
        listView.adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels)
    }

    private fun show(title: String, msg: String) {
        val tv = TextView(this)
        tv.text = msg
        tv.setTextIsSelectable(true)
        tv.textSize = 12f
        tv.setPadding(dp(16), dp(12), dp(16), dp(12))
        val sv = ScrollView(this)
        sv.addView(tv)
        AlertDialog.Builder(this).setTitle(title).setView(sv).setPositiveButton("OK", null).show()
    }

    private fun work(title: String, block: () -> String) {
        status.text = "Processando..."
        Thread {
            val r = try { block() } catch (e: Throwable) { "ERRO: " + (e.message ?: e.javaClass.simpleName) }
            runOnUiThread { status.text = ""; show(title, r); load(cur) }
        }.start()
    }

    private fun runNal(script: String, write: Boolean): String =
        try { NalRuntime(root, write, store).run(NalParser.parse(script)).joinToString("\n") }
        catch (e: NalError) { "ERRO NAL: " + e.message }

    private fun q(f: File): String = "\"" + f.absolutePath.replace("\"", "") + "\""

    private fun fileMenu(f: File) {
        val opts = if (f.isDirectory) arrayOf("Mover para lixeira")
        else arrayOf("Detalhes (formato + SHA-256)", "Rastrear como artefato", "Inspecionar conteudo", "Extrair para pasta ao lado (ZIP/APK)", "Copia de trabalho (snapshot)", "Mover para lixeira")
        AlertDialog.Builder(this).setTitle(f.name).setItems(opts) { _, i ->
            val choice = opts[i]
            when {
                choice.startsWith("Detalhes") -> work("Detalhes") { runNal("source " + q(f) + "\ndetect\nhash\nreport", false) }
                choice.startsWith("Rastrear") -> work("Artefato") { runNal("source " + q(f) + "\ntrack", false) }
                choice.startsWith("Inspecionar") -> work("Conteudo") {
                    val head = f.inputStream().use { s -> val b = ByteArray(32); val n = s.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n) }
                    val fm = FormatRegistry.detect(head, f.name)
                    val extra = when {
                        fm.id == "apk" -> "apk\nverify"
                        fm.id in FormatRegistry.ZIPLIKE -> "list\nverify"
                        fm.id == "glb" -> "glb\nhash"
                        else -> "hash"
                    }
                    runNal("source " + q(f) + "\ndetect\n" + extra, false)
                }
                choice.startsWith("Extrair") -> work("Extrair") {
                    val dest = File(f.parentFile, f.nameWithoutExtension + "_extraido")
                    runNal("source " + q(f) + "\nextract " + q(dest), true)
                }
                choice.startsWith("Copia") -> work("Snapshot") { runNal("source " + q(f) + "\nsnapshot", true) }
                else -> AlertDialog.Builder(this).setTitle("Mover para a lixeira?").setMessage(f.name + "\n\nPode ser restaurado com 'Desfazer exclusao'.")
                    .setPositiveButton("Mover") { _, _ -> work("Lixeira") { "Movido para: " + FileOps.trash(f, root).path } }
                    .setNegativeButton("Cancelar", null).show()
            }
        }.show()
    }

    private fun artifacts() {
        status.text = "Verificando artefatos..."
        Thread {
            val list = store.all()
            val lines = list.map { a -> "[" + ArtifactLogic.check(a) + "] " + a.name + "  (" + a.id + ")" }
            runOnUiThread {
                status.text = ""
                if (list.isEmpty()) show("Artefatos", "Nenhum artefato rastreado. Use 'Rastrear como artefato' em um arquivo.")
                else AlertDialog.Builder(this).setTitle("Artefatos (toque para reconectar na pasta atual)")
                    .setItems(lines.toTypedArray()) { _, i -> reconnect(list[i]) }.setPositiveButton("Fechar", null).show()
            }
        }.start()
    }

    private fun reconnect(a: Artifact) {
        work("Reconectar") {
            val here = (cur.listFiles() ?: emptyArray()).filter { it.isFile }
            val found = ArtifactLogic.reconnect(a, here)
            if (found == null) "Nenhum arquivo com o mesmo conteudo (SHA-256) nesta pasta."
            else { store.save(store.all().map { if (it.id == a.id) ArtifactLogic.rebind(it, found) else it }); "Reconectado a " + found.path }
        }
    }

    private fun nalConsole() {
        val et = EditText(this)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        et.minLines = 6
        et.textSize = 12f
        et.typeface = android.graphics.Typeface.MONOSPACE
        val first = items.firstOrNull { it.isFile }
        et.setText("artifact \"teste\"\n" + (if (first != null) "source " + q(first) + "\ndetect\nhash\nverify\nreport\n" else "# abra uma pasta com arquivos\n"))
        AlertDialog.Builder(this).setTitle("NAL - NEXUS ARTIFACT LANGUAGE")
            .setView(et)
            .setPositiveButton("Executar (leitura)") { _, _ -> val s = et.text.toString(); work("NAL") { runNal(s, false) } }
            .setNeutralButton("Executar (com escrita)") { _, _ -> val s = et.text.toString(); work("NAL") { runNal(s, true) } }
            .setNegativeButton("Fechar", null).show()
    }
}
