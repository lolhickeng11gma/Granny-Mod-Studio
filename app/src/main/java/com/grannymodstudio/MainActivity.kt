package com.grannymodstudio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import java.io.File
import java.util.zip.ZipInputStream

class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var listing: TextView
    private var extractedRoot: File? = null

    private val openPackage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importPackage(uri)
    }
    private val exportArchive = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) exportProject(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val title = TextView(this).apply {
            text = "Granny Mod Studio"
            textSize = 26f
        }
        status = TextView(this).apply {
            text = "Импортируй APK или XAPK, чтобы начать анализ ресурсов."
            textSize = 15f
            setPadding(0, pad, 0, pad)
        }
        val import = Button(this).apply {
            text = "Выбрать APK / XAPK"
            setOnClickListener { openPackage.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "application/zip")) }
        }
        val export = Button(this).apply {
            text = "Экспортировать проект ZIP"
            setOnClickListener {
                if (extractedRoot == null) toast("Сначала импортируй пакет")
                else exportArchive.launch("Granny-Mod-Project.zip")
            }
        }
        listing = TextView(this).apply {
            textSize = 14f
            setPadding(0, pad, 0, 0)
        }
        column.addView(title)
        column.addView(status)
        column.addView(import)
        column.addView(export)
        column.addView(listing)
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun importPackage(uri: Uri) {
        status.text = "Читаю пакет..."
        Thread {
            try {
                val root = File(filesDir, "projects/${System.currentTimeMillis()}").apply { mkdirs() }
                val name = queryName(uri)
                val temp = File(cacheDir, name)
                contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "Не удалось открыть файл" }
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                val extracted = if (name.endsWith(".xapk", true) || name.endsWith(".zip", true)) {
                    unzip(temp, File(root, "package"))
                } else {
                    // APK is itself a ZIP container.
                    unzip(temp, File(root, "package"))
                }
                temp.delete()
                val report = categorize(extracted)
                extractedRoot = root
                runOnUiThread {
                    status.text = "Импорт завершён. Найдено файлов: ${report.values.sumOf { it.size }}"
                    listing.text = report.entries.joinToString("\n\n") { (category, items) ->
                        "$category (${items.size})\n" + items.take(18).joinToString("\n") { "• $it" } +
                            if (items.size > 18) "\n…ещё ${items.size - 18}" else ""
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Ошибка импорта: ${e.message}" }
            }
        }.start()
    }

    private fun queryName(uri: Uri): String {
        var result = "game.apk"
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) result = it.getString(0) ?: result
        }
        return result
    }

    private fun unzip(source: File, destination: File): File {
        destination.mkdirs()
        val canonicalRoot = destination.canonicalPath + File.separator
        ZipInputStream(source.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(destination, entry.name)
                require(out.canonicalPath.startsWith(canonicalRoot) || out.canonicalPath == destination.canonicalPath) {
                    "Архив содержит небезопасный путь: ${entry.name}"
                }
                if (entry.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().buffered().use { val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        it.write(buffer, 0, count)
                    } }
                }
                zip.closeEntry()
            }
        }
        return destination
    }

    private fun categorize(root: File): Map<String, List<String>> {
        val categories = linkedMapOf(
            "Код и библиотеки" to mutableListOf<String>(),
            "Текстуры и изображения" to mutableListOf<String>(),
            "Звуки и музыка" to mutableListOf<String>(),
            "Модели и 3D-ресурсы" to mutableListOf<String>(),
            "Анимации" to mutableListOf<String>(),
            "Конфигурации и данные" to mutableListOf<String>(),
            "Прочее" to mutableListOf<String>()
        )
        root.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(root).path
            val ext = file.extension.lowercase()
            val bucket = when {
                ext in setOf("dex", "so", "jar", "class", "smali") -> "Код и библиотеки"
                ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "ktx", "astc") -> "Текстуры и изображения"
                ext in setOf("ogg", "mp3", "wav", "m4a", "aac", "flac") -> "Звуки и музыка"
                ext in setOf("obj", "fbx", "gltf", "glb", "dae", "mtl") -> "Модели и 3D-ресурсы"
                ext in setOf("anim", "animation", "controller") -> "Анимации"
                ext in setOf("json", "xml", "txt", "ini", "cfg", "yaml", "yml", "csv", "dat") -> "Конфигурации и данные"
                else -> "Прочее"
            }
            categories.getValue(bucket).add(rel)
        }
        return categories
    }

    private fun exportProject(uri: Uri) {
        val root = extractedRoot ?: return
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                java.util.zip.ZipOutputStream(out).use { zip ->
                    root.walkTopDown().filter { it.isFile }.forEach { file ->
                        val entry = java.util.zip.ZipEntry(file.relativeTo(root).invariantSeparatorsPath)
                        zip.putNextEntry(entry)
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            toast("Проект экспортирован")
        } catch (e: Exception) { toast("Ошибка экспорта: ${e.message}") }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
