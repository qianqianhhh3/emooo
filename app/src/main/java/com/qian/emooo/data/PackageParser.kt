package com.qian.emooo.data

import com.qian.emooo.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class PackageException(message: String) : Exception(message)

/** ZIP 解析时最多读取的字节数，防止压缩炸弹。 */
private const val MAX_TOTAL_BYTES = 64L * 1024 * 1024
private const val MAX_FILE_BYTES = 16L * 1024 * 1024
private const val MAX_ENTRIES = 3000

data class PackageFiles(
    val files: Map<String, ByteArray>,
)

object PackageParser {
    private val allowedQuestionTypes = setOf(
        "single", "multiple", "boolean", "fill", "numeric", "short", "code",
        "sort", "identify", "hotspot", "truth", "code-fill",
    )
    private val allowedEngines = setOf("circuit", "python", "topology3d", "assembly3d", "form", "lab")
    private val allowedSimEngines = setOf("circuit", "python", "topology", "assembly3d", "form", "lab")

    fun readZip(input: InputStream): PackageFiles {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var count = 0
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                count++
                if (count > MAX_ENTRIES) throw PackageException("ZIP 内文件数超过 $MAX_ENTRIES")
                val raw = entry.name.replace('\\', '/').trimStart('/')
                if (raw.isEmpty() || entry.isDirectory) continue
                if (raw.contains("..") || raw.startsWith("/") || raw.contains(":")) {
                    throw PackageException("ZIP 内含不安全路径：${entry.name}")
                }
                val bytes = readLimited(zip, MAX_FILE_BYTES)
                total += bytes.size
                if (total > MAX_TOTAL_BYTES) throw PackageException("ZIP 解压后超过 64MB")
                if (entries.containsKey(raw)) throw PackageException("ZIP 内存在重名文件：$raw")
                entries[raw] = bytes
            }
        }
        if (entries.isEmpty()) throw PackageException("ZIP 为空")
        // 允许整包放在单个顶层目录里
        val manifestPath = entries.keys
            .filter { it == "manifest.json" || it.endsWith("/manifest.json") }
            .minByOrNull { it.length }
            ?: throw PackageException("ZIP 根目录缺少 manifest.json")
        val prefix = manifestPath.removeSuffix("manifest.json")
        val normalized = LinkedHashMap<String, ByteArray>()
        for ((path, bytes) in entries) {
            if (path.startsWith(prefix)) {
                val rel = path.removePrefix(prefix)
                if (rel.isNotEmpty()) normalized[rel] = bytes
            }
        }
        if (!normalized.containsKey("manifest.json")) throw PackageException("manifest.json 不在包根目录")
        return PackageFiles(normalized)
    }

    private fun readLimited(input: InputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw PackageException("ZIP 内单个文件过大（超过 ${max / 1024 / 1024}MB）")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    fun parseFiles(files: Map<String, ByteArray>): TrainingPackage {
        fun text(name: String, required: Boolean = true): String? {
            val bytes = files[name]
            if (bytes == null) {
                if (required) throw PackageException("缺少 $name")
                return null
            }
            return bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        }
        fun parse(name: String, required: Boolean = true): JSONObject? {
            val t = text(name, required) ?: return null
            return try {
                JSONObject(t)
            } catch (e: Exception) {
                throw PackageException("$name 不是合法 JSON：${e.message}")
            }
        }
        val manifestObj = parse("manifest.json")!!
        val manifest = parseManifest(manifestObj)
        validateManifestIcon(manifest, files)
        val coursesObj = parse("courses.json")
        val questionsObj = parse("questions.json")
        val examsObj = parse("exams.json")
        val scoringObj = parse("scoring.json")
        val simsObj = parse("simulations.json")

        val courses = parseCourses(coursesObj!!)
        val questions = parseQuestions(questionsObj!!)
        val exams = parseExams(examsObj!!)
        val scoring = parseScoring(scoringObj!!)
        val simulations = parseSimulations(simsObj!!)

        validate(manifest, courses, questions, exams, scoring, simulations)
        validateSimulationGraphics(simulations, files)
        return TrainingPackage(manifest, courses, questions, exams, scoring, simulations)
    }

    private fun parseManifest(o: JSONObject): Manifest {
        val format = o.stringOr("format")
        if (format != "emooo.package") throw PackageException("manifest.format 必须为 emooo.package")
        val version = o.intOr("formatVersion", 0)
        if (version != 1) throw PackageException("仅支持 formatVersion = 1，当前为 $version")
        val id = o.stringOr("id").trim()
        if (!id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{2,80}"))) {
            throw PackageException("manifest.id 需为 3-81 位字母、数字、点、下划线或连字符")
        }
        val name = o.stringOr("name").trim()
        if (name.isBlank()) throw PackageException("manifest.name 不能为空")
        return Manifest(
            id = id,
            name = name,
            version = o.stringOr("version", "1.0.0"),
            author = o.stringOr("author", ""),
            description = o.stringOr("description", ""),
            license = o.stringOr("license", ""),
            formatVersion = version,
            categories = o.stringList("categories"),
            icon = o.stringOr("icon").trim(),
        )
    }

    private fun parseCourses(o: JSONObject): List<Course> {
        return (o.array("courses") ?: JSONArray()).objects().map { c ->
            Course(
                id = requiredId(c, "courses"),
                title = c.stringOr("title").ifBlank { "未命名课程" },
                description = c.stringOr("description"),
                category = c.stringOr("category"),
                tags = c.stringList("tags"),
                estimatedMinutes = c.intOr("estimatedMinutes", 0),
                lessons = (c.array("lessons") ?: JSONArray()).objects().map { l ->
                    Lesson(
                        id = requiredId(l, "lessons"),
                        title = l.stringOr("title").ifBlank { "未命名章节" },
                        blocks = (l.array("blocks") ?: JSONArray()).objects().map { b ->
                            LessonBlock(
                                type = b.stringOr("type", "paragraph"),
                                text = b.stringOr("text"),
                                items = b.stringList("items"),
                                language = b.stringOr("language", "text"),
                            )
                        },
                        examples = (l.array("examples") ?: JSONArray()).objects().mapIndexed { idx, e ->
                            WorkedExample(
                                id = e.stringOr("id", "${l.stringOr("id", "lesson")}_example_$idx"),
                                title = e.stringOr("title", "例题 ${idx + 1}"),
                                stem = e.stringOr("stem", ""),
                                steps = e.stringList("steps"),
                                answer = e.stringOr("answer", ""),
                                questionId = e.stringOrNull("questionId")?.takeIf { it.isNotBlank() },
                            )
                        },
                    )
                },
            )
        }
    }

    private fun parseQuestions(o: JSONObject): List<Question> {
        return (o.array("questions") ?: JSONArray()).objects().map { q ->
            val type = q.stringOr("type", "single")
            if (type !in allowedQuestionTypes) throw PackageException("题目 ${q.stringOr("id")} 使用了不支持的 type：$type")
            val options = (q.array("options") ?: JSONArray()).objects().map {
                QuestionOption(it.stringOr("id"), it.stringOr("text"))
            }
            val media = (q.array("media") ?: JSONArray()).objects().map {
                Media(it.stringOr("type", "image"), it.stringOr("src"), it.stringOr("alt", ""))
            }
            val answer = if (!q.has("answer") || q.isNull("answer")) null else q.opt("answer").jsonValue()
            val accept = q.stringList("accept")
            val acceptRegex = q.stringList("acceptRegex")
            Question(
                id = requiredId(q, "questions"),
                type = type,
                category = q.stringOr("category"),
                topic = q.stringOr("topic", ""),
                difficulty = q.intOr("difficulty", 1).coerceIn(1, 5),
                points = q.numberOr("points", 1.0),
                stem = q.stringOr("stem"),
                media = media,
                options = options,
                answer = answer,
                accept = accept,
                acceptRegex = acceptRegex,
                explanation = q.stringOr("explanation"),
                tags = q.stringList("tags"),
                dimensions = q.dimensionMap(),
                caseSensitive = q.boolOr("caseSensitive", false),
                tolerance = q.numberOr("tolerance", 0.0),
                sortItems = (q.array("sortItems") ?: JSONArray()).objects().map {
                    QuestionOption(it.stringOr("id"), it.stringOr("text"))
                },
                regions = (q.array("regions") ?: JSONArray()).objects().map {
                    HotRegion(it.stringOr("id"), it.stringOr("label"), it.numberOr("x", 0.0).toFloat(), it.numberOr("y", 0.0).toFloat(), it.numberOr("w", 0.0).toFloat(), it.numberOr("h", 0.0).toFloat())
                },
                truthColumns = q.stringList("truthColumns"),
                truthRows = (q.array("rows") ?: JSONArray()).objects().map { r ->
                    TruthRow(r.stringOr("label"), r.array("cells")?.strings() ?: emptyList())
                },
                template = q.stringOrNull("template"),
                shuffleOptions = q.boolOr("shuffleOptions", false),
            ).also { question ->
                if (question.stem.isBlank()) throw PackageException("题目 ${question.id} 缺少 stem")
                if (question.points <= 0 || question.points > 1000) throw PackageException("题目 ${question.id} 的 points 超出范围")
            }
        }
    }

    private fun parseExams(o: JSONObject): List<Exam> {
        return (o.array("exams") ?: JSONArray()).objects().map { e ->
            Exam(
                id = requiredId(e, "exams"),
                title = e.stringOr("title").ifBlank { "未命名试卷" },
                description = e.stringOr("description"),
                category = e.stringOr("category"),
                durationMinutes = e.intOr("durationMinutes", 60).coerceAtLeast(1),
                passScore = e.numberOrNull("passScore"),
                scoringProfileId = e.stringOr("scoringProfileId", ""),
                shuffle = e.boolOr("shuffle", false),
                seed = e.numberOrNull("seed")?.toLong(),
                sections = (e.array("sections") ?: JSONArray()).objects().map { s ->
                    val f = s.obj("filters")
                    ExamSection(
                        id = requiredId(s, "sections"),
                        title = s.stringOr("title", "试题"),
                        kind = s.stringOr("kind", "questions"),
                        questionIds = s.stringList("questionIds"),
                        simulationIds = s.stringList("simulationIds"),
                        filters = ExamFilters(
                            categories = f?.stringList("categories") ?: emptyList(),
                            topics = f?.stringList("topics") ?: emptyList(),
                            tags = f?.stringList("tags") ?: emptyList(),
                            difficulties = f?.intList("difficulties") ?: emptyList(),
                            questionTypes = f?.stringList("questionTypes") ?: emptyList(),
                            engines = f?.stringList("engines") ?: emptyList(),
                        ),
                        count = s.intOr("count", 0),
                        pointsEach = s.numberOrNull("pointsEach"),
                        shuffle = s.boolOr("shuffle", false),
                    )
                },
            )
        }
    }

    private fun parseScoring(o: JSONObject): ScoringConfig {
        val profiles = (o.array("profiles") ?: JSONArray()).objects().map { p ->
            ScoringProfile(
                id = requiredId(p, "scoring profiles"),
                name = p.stringOr("name", "评分方案"),
                dimensions = (p.array("dimensions") ?: JSONArray()).objects().map { d ->
                    val m = d.obj("match")
                    DimensionDef(
                        id = requiredId(d, "dimensions"),
                        name = d.stringOr("name", d.stringOr("id")),
                        description = d.stringOr("description"),
                        weight = d.numberOr("weight", 1.0),
                        match = DimensionMatch(
                            questionTypes = m?.stringList("questionTypes") ?: emptyList(),
                            simEngines = m?.stringList("simEngines") ?: emptyList(),
                            categories = m?.stringList("categories") ?: emptyList(),
                            tags = m?.stringList("tags") ?: emptyList(),
                        ),
                    )
                },
                partialCredit = (p.obj("partialCredit") ?: JSONObject()).let { pc ->
                    val out = LinkedHashMap<String, Double>()
                    for (k in pc.keys()) out[k] = pc.optDouble(k, 0.0)
                    out
                },
                penaltyPerWrong = p.numberOr("penaltyPerWrong", 0.0),
                difficultyMultipliers = (p.obj("difficultyMultipliers") ?: JSONObject()).let { dm ->
                    val out = LinkedHashMap<Int, Double>()
                    for (k in dm.keys()) out[k.toIntOrNull() ?: 0] = dm.optDouble(k, 1.0)
                    out
                },
                passScore = p.numberOr("passScore", 60.0),
                mastery = (p.array("mastery") ?: JSONArray()).objects().map { m ->
                    MasteryLevel(m.stringOr("id", m.stringOr("name")), m.stringOr("name", m.stringOr("id")), m.numberOr("min", 0.0))
                }.sortedByDescending { it.min },
                recommendations = (p.array("recommendations") ?: JSONArray()).objects().map { r ->
                    RecommendationRule(
                        id = r.stringOr("id", "rule-${r.hashCode()}"),
                        severity = r.stringOr("severity", "info"),
                        title = r.stringOr("title", "建议"),
                        message = r.stringOr("message", ""),
                        actions = r.stringList("actions"),
                        conditions = r.obj("when") ?: JSONObject(),
                    )
                },
            ).also { profile ->
                if (profile.dimensions.isEmpty()) throw PackageException("评分方案 ${profile.id} 缺少 dimensions")
                if (profile.dimensions.sumOf { it.weight } <= 0) throw PackageException("评分方案 ${profile.id} 的维度权重之和必须大于 0")
                if (profile.mastery.isEmpty()) throw PackageException("评分方案 ${profile.id} 缺少 mastery 等级")
            }
        }
        if (profiles.isEmpty()) throw PackageException("scoring.json 至少需要一个 profiles 条目")
        return ScoringConfig(o.stringOr("defaultProfile", profiles.first().id), profiles)
    }

    private fun parseSimulations(o: JSONObject): List<Simulation> {
        return (o.array("simulations") ?: JSONArray()).objects().map { s ->
            val engine = s.stringOr("engine")
            if (engine !in allowedSimEngines) throw PackageException("仿真 ${s.stringOr("id")} 使用了不支持的 engine：$engine")
            val mode = s.stringOr("mode", "task")
            if (mode != "task" && mode != "sandbox") throw PackageException("仿真 ${s.stringOr("id")} 的 mode 只能是 task 或 sandbox")
            Simulation(
                id = requiredId(s, "simulations"),
                engine = engine,
                title = s.stringOr("title", "未命名仿真"),
                description = s.stringOr("description"),
                category = s.stringOr("category"),
                difficulty = s.intOr("difficulty", 1).coerceIn(1, 5),
                points = s.numberOr("points", 1.0),
                dimensions = s.dimensionMap(),
                mode = mode,
                timeLimitSeconds = s.intOr("timeLimitSeconds", 0),
                config = s.obj("config") ?: JSONObject(),
            )
        }
    }

    private fun requiredId(o: JSONObject, label: String): String {
        val id = o.stringOr("id").trim()
        if (id.isBlank()) throw PackageException("$label 中有条目缺少 id")
        return id
    }

    private fun validate(
        manifest: Manifest,
        courses: List<Course>,
        questions: List<Question>,
        exams: List<Exam>,
        scoring: ScoringConfig,
        simulations: List<Simulation>,
    ) {
        fun unique(name: String, ids: List<String>) {
            val seen = HashSet<String>()
            for (id in ids) if (!seen.add(id)) throw PackageException("$name 中存在重复 id：$id")
        }
        unique("courses", courses.map { it.id })
        unique("lessons", courses.flatMap { it.lessons }.map { it.id })
        unique("questions", questions.map { it.id })
        unique("exams", exams.map { it.id })
        unique("simulations", simulations.map { it.id })
        unique("scoring profiles", scoring.profiles.map { it.id })
        unique("dimensions", scoring.profiles.flatMap { it.dimensions.map { d -> "${it.id}/${d.id}" } })
        val qIds = questions.map { it.id }.toSet()
        val sIds = simulations.map { it.id }.toSet()
        val profileIds = scoring.profiles.map { it.id }.toSet()
        if (scoring.defaultProfile !in profileIds) throw PackageException("scoring.defaultProfile 未指向已有方案")
        for (course in courses) for (lesson in course.lessons) for (ex in lesson.examples) {
            val qid = ex.questionId
            if (qid != null && qid !in qIds) {
                throw PackageException("课程 ${course.id} 的例题 ${ex.id} 引用了不存在的题目 $qid")
            }
        }
        for (e in exams) {
            if (e.scoringProfileId.isNotBlank() && e.scoringProfileId !in profileIds) {
                throw PackageException("试卷 ${e.id} 引用了不存在的评分方案 ${e.scoringProfileId}")
            }
            if (e.sections.isEmpty()) throw PackageException("试卷 ${e.id} 没有 sections")
            for (s in e.sections) {
                for (qid in s.questionIds) if (qid !in qIds) throw PackageException("试卷 ${e.id} 的题号 $qid 不存在")
                for (sid in s.simulationIds) if (sid !in sIds) throw PackageException("试卷 ${e.id} 的仿真 $sid 不存在")
            }
        }
        val categoryCodes = CategoryCatalog.all.map { it.code }.toSet()
        for (c in courses + questions + exams + simulations) {
            val code = when (c) {
                is Course -> c.category
                is Question -> c.category
                is Exam -> c.category
                is Simulation -> c.category
                else -> ""
            }
            if (code.isNotBlank() && code !in categoryCodes) {
                // 新专业代码允许扩展，只给出非阻断提示；这里不抛错，保持向后兼容。
            }
        }
    }

    /** 校验仿真配置中引用的矢量图形文件存在、可解析，避免导入后画布空白。 */
    private fun validateSimulationGraphics(simulations: List<Simulation>, files: Map<String, ByteArray>) {
        fun checkGraphicObject(obj: JSONObject, where: String) {
            val vb = obj.optJSONArray("viewBox")
            if (vb == null || vb.length() < 4 || vb.optDouble(2, 0.0) <= 0.0 || vb.optDouble(3, 0.0) <= 0.0) {
                throw PackageException("$where 的图形缺少有效的 viewBox：[x, y, 宽, 高]")
            }
            val shapes = obj.optJSONArray("shapes")
            if (shapes == null) throw PackageException("$where 的图形缺少 shapes")
            for (i in 0 until shapes.length()) {
                val sh = shapes.optJSONObject(i) ?: throw PackageException("$where 的 shapes[$i] 不是对象")
                val type = sh.optString("type", "")
                if (type !in setOf("line", "rect", "roundrect", "circle", "ellipse", "polyline", "polygon", "path", "text")) {
                    throw PackageException("$where 的 shapes[$i] 使用了不支持的图形类型：$type")
                }
                if (type == "path" && sh.optString("d").isBlank()) throw PackageException("$where 的 shapes[$i] 缺少 path 的 d")
            }
        }
        fun checkGraphicValue(value: Any?, where: String) {
            when (value) {
                is String -> {
                    val path = value.replace('\\', '/').trimStart('/')
                    if (path.isBlank()) return
                    val bytes = files[path] ?: throw PackageException("$where 引用的图形文件不存在：$path")
                    val lower = path.lowercase()
                    if (lower.endsWith(".svg")) {
                        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                        if (!text.contains("<svg")) throw PackageException("$where 引用的 $path 不是 SVG")
                        if (Regex("<script\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                            throw PackageException("$where 引用的 SVG 含脚本：$path")
                        }
                    } else if (lower.endsWith(".json")) {
                        val obj = try {
                            JSONObject(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
                        } catch (e: Exception) {
                            throw PackageException("$where 引用的图形 $path 不是合法 JSON")
                        }
                        checkGraphicObject(obj, "$where ($path)")
                    } else {
                        throw PackageException("$where 引用的图形只支持 .svg 或 .json：$path")
                    }
                }
                is JSONObject -> {
                    if (value.has("shapes") || value.has("viewBox")) checkGraphicObject(value, where)
                    else for (key in value.keys()) checkGraphicValue(value.opt(key), "$where.$key")
                }
            }
        }
        fun checkObjValue(value: Any?, where: String) {
            if (value !is String || value.isBlank()) return
            val path = value.replace('\\', '/').trimStart('/')
            if (!path.lowercase().endsWith(".obj")) throw PackageException("$where 的模型必须是 OBJ 文本文件：$path")
            val bytes = files[path] ?: throw PackageException("$where 引用的模型文件不存在：$path")
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            var hasVertex = false
            var hasFace = false
            for (raw in text.lineSequence()) {
                val line = raw.substringBefore('#').trim()
                if (line.startsWith("v ")) hasVertex = true
                if (line.startsWith("f ")) hasFace = true
                if (line.startsWith("mtllib ")) {
                    for (name in line.removePrefix("mtllib ").trim().split(Regex("\\s+"))) {
                        val mtl = if (path.contains('/')) path.substringBeforeLast('/') + "/" + name else name
                        if (!files.containsKey(mtl)) throw PackageException("$where 引用的材质文件不存在：$mtl")
                    }
                }
            }
            if (!hasVertex || !hasFace) throw PackageException("$where 的 OBJ 缺少顶点或面：$path")
        }
        for (sim in simulations) {
            val cfg = sim.config
            val symbols = cfg.optJSONObject("symbols")
            if (symbols != null) {
                for (key in symbols.keys()) checkGraphicValue(symbols.opt(key), "仿真 ${sim.id} 的 symbols.$key")
            }
            fun walk(obj: Any?) {
                when (obj) {
                    is JSONObject -> {
                        for (key in obj.keys()) {
                            val value = obj.opt(key)
                            if (key == "graphic") checkGraphicValue(value, "仿真 ${sim.id} 的 graphic")
                            else if (key == "model") checkObjValue(value, "仿真 ${sim.id} 的 model")
                            else walk(value)
                        }
                    }
                    is JSONArray -> for (i in 0 until obj.length()) walk(obj.opt(i))
                }
            }
            walk(cfg)
        }
    }

    private fun validateManifestIcon(manifest: Manifest, files: Map<String, ByteArray>) {
        if (manifest.icon.isBlank()) return
        val path = manifest.icon.replace('\\', '/').trimStart('/')
        if (path.contains("..") || !path.startsWith("media/")) {
            throw PackageException("manifest.icon 必须是 media/ 下的相对路径：${manifest.icon}")
        }
        val bytes = files[path] ?: throw PackageException("manifest.icon 指向的文件不存在：$path")
        val lower = path.lowercase()
        val allowed = listOf(".svg", ".png", ".jpg", ".jpeg", ".webp")
        if (allowed.none { lower.endsWith(it) }) throw PackageException("manifest.icon 只支持 SVG/PNG/JPG/WebP：$path")
        if (lower.endsWith(".svg")) {
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            if (!text.contains("<svg")) throw PackageException("manifest.icon 的 SVG 不合法：$path")
            if (Regex("<script\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                throw PackageException("manifest.icon 的 SVG 含脚本：$path")
            }
        }
    }
}
