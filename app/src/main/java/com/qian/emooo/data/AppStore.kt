package com.qian.emooo.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qian.emooo.model.Manifest
import com.qian.emooo.model.TrainingPackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryEntry(
    val id: String,
    val packId: String,
    val packName: String,
    val title: String,
    val kind: String,
    val timestamp: Long,
    val overall: Double,
    val masteryName: String,
    val passed: Boolean,
    val profileName: String,
)

/**
 * 文件式包仓库：每个包安装在 filesDir/packs/<包 id>/ 下，活跃包与学习进度记录在 SharedPreferences。
 * 应用本身不预置任何包内容，所有课程与题目均来自用户导入的 ZIP。
 */
class AppStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("emooo_store", Context.MODE_PRIVATE)
    private val packsDir = File(context.filesDir, "packs").apply { mkdirs() }

    var packages by mutableStateOf<List<Manifest>>(emptyList())
        private set
    var activeId by mutableStateOf<String?>(null)
        private set
    var activePackage by mutableStateOf<TrainingPackage?>(null)
        private set
    var completedLessons by mutableStateOf<Set<String>>(emptySet())
        private set
    var history by mutableStateOf<List<HistoryEntry>>(emptyList())
        private set
    var message by mutableStateOf<String?>(null)

    init {
        reload()
        // 读一遍已保存设置：放到 reload 之后由 prefs 决定
        activeId = prefs.getString(KEY_ACTIVE, null)
        if (activeId != null && packages.none { it.id == activeId }) activeId = packages.firstOrNull()?.id
        if (activeId == null) activeId = packages.firstOrNull()?.id
        loadActive()
    }

    private fun packDir(id: String) = File(packsDir, id)
    private fun activePackDir(): File? = activeId?.let { packDir(it) }

    fun reload() {
        val ids = packsDir.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            runCatching { loadPackage(dir).manifest.id }.getOrNull()
        }?.sorted() ?: emptyList()
        packages = ids.mapNotNull { id -> runCatching { loadPackage(packDir(id)).manifest }.getOrNull() }
    }

    private fun loadPackage(dir: File): TrainingPackage {
        val files = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(dir).path.replace('\\', '/')
            if (!rel.contains("..") && file.length() <= 16 * 1024 * 1024) files[rel] = file.readBytes()
        }
        return PackageParser.parseFiles(files)
    }

    fun loadActive() {
        val id = activeId
        if (id == null) {
            activePackage = null
            completedLessons = emptySet()
            history = emptyList()
            return
        }
        runCatching { loadPackage(packDir(id)) }.onSuccess { pkg ->
            activePackage = pkg
            completedLessons = readCompleted(id)
            history = readHistory(id)
        }.onFailure { e ->
            activePackage = null
            message = "读取学习包失败：${e.message}"
        }
    }

    fun setActive(id: String) {
        if (packages.none { it.id == id }) return
        prefs.edit().putString(KEY_ACTIVE, id).apply()
        activeId = id
        loadActive()
    }

    suspend fun importUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: error("无法打开所选文件")
            val ok = importStream(input)
            ok
        } catch (e: Exception) {
            message = "导入失败：${e.message ?: e.javaClass.simpleName}"
            false
        }
    }

    suspend fun importStream(input: java.io.InputStream): Boolean = withContext(Dispatchers.IO) {
        try {
            val files = input.use { PackageParser.readZip(it) }
            val pkg = PackageParser.parseFiles(files.files)
            installFiles(pkg, files)
            true
        } catch (e: Exception) {
            message = "导入失败：${e.message ?: e.javaClass.simpleName}"
            false
        }
    }

    private fun installFiles(pkg: TrainingPackage, files: PackageFiles) {
        val id = pkg.manifest.id
        val dir = packDir(id)
        val tmp = File(packsDir, ".tmp-$id-${System.currentTimeMillis()}")
        if (tmp.exists()) tmp.deleteRecursively()
        tmp.mkdirs()
        val root = tmp.canonicalPath + File.separator
        for ((rel, bytes) in files.files) {
            val target = File(tmp, rel)
            if (!target.canonicalPath.startsWith(root)) throw PackageException("包内路径越界：$rel")
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
        }
        if (dir.exists()) dir.deleteRecursively()
        if (!tmp.renameTo(dir)) {
            tmp.copyRecursively(dir, overwrite = true)
            tmp.deleteRecursively()
        }
        prefs.edit().putString(KEY_ACTIVE, id).apply()
        reload()
        activeId = id
        loadActive()
        message = "已导入「${pkg.manifest.name}」v${pkg.manifest.version}"
    }

    fun deletePackage(id: String) {
        packDir(id).deleteRecursively()
        prefs.edit().remove("$KEY_ACTIVE").apply()
        if (activeId == id) {
            prefs.edit().remove(KEY_ACTIVE).apply()
            activeId = packages.firstOrNull { it.id != id }?.id
            if (activeId != null) prefs.edit().putString(KEY_ACTIVE, activeId).apply()
            loadActive()
        }
        reload()
        message = "已删除学习包"
    }

    fun mediaFile(rel: String): File? = activeId?.let { mediaFile(it, rel) }

    fun mediaFile(packId: String, rel: String): File? {
        val dir = packDir(packId)
        val clean = rel.replace('\\', '/').trimStart('/')
        if (clean.contains("..")) return null
        val file = File(dir, clean)
        val root = dir.canonicalPath + File.separator
        return if (file.canonicalPath.startsWith(root) && file.isFile) file else null
    }

    fun markLesson(courseId: String, lessonId: String, done: Boolean = true) {
        val id = activeId ?: return
        val key = "$courseId::$lessonId"
        val set = completedLessons.toMutableSet()
        if (done) set.add(key) else set.remove(key)
        completedLessons = set
        prefs.edit().putString("$KEY_LESSONS$id", JSONArray(set.toList()).toString()).apply()
    }

    private fun readCompleted(id: String): Set<String> {
        val raw = prefs.getString("$KEY_LESSONS$id", null) ?: return emptySet()
        return runCatching { JSONArray(raw).strings().toSet() }.getOrDefault(emptySet())
    }

    fun addHistory(entry: HistoryEntry) {
        val id = activeId ?: entry.packId
        val list = (listOf(entry) + readHistory(id)).take(100)
        history = list
        val arr = JSONArray()
        for (h in list) arr.put(JSONObject().apply {
            put("id", h.id); put("packId", h.packId); put("packName", h.packName)
            put("title", h.title); put("kind", h.kind); put("timestamp", h.timestamp)
            put("overall", h.overall); put("masteryName", h.masteryName)
            put("passed", h.passed); put("profileName", h.profileName)
        })
        prefs.edit().putString("$KEY_HISTORY$id", arr.toString()).apply()
    }

    private fun readHistory(id: String): List<HistoryEntry> {
        val raw = prefs.getString("$KEY_HISTORY$id", null) ?: return emptyList()
        return runCatching {
            JSONArray(raw).objects().map { o ->
                HistoryEntry(
                    id = o.stringOr("id"), packId = o.stringOr("packId"), packName = o.stringOr("packName"),
                    title = o.stringOr("title"), kind = o.stringOr("kind"), timestamp = o.numberOr("timestamp", 0.0).toLong(),
                    overall = o.numberOr("overall", 0.0), masteryName = o.stringOr("masteryName"),
                    passed = o.boolOr("passed", false), profileName = o.stringOr("profileName"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clearActiveMessage() { message = null }

    companion object {
        private const val KEY_ACTIVE = "active_package"
        private const val KEY_LESSONS = "lessons_"
        private const val KEY_HISTORY = "history_"
    }
}
