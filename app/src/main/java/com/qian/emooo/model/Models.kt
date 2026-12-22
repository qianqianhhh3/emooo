package com.qian.emooo.model

import org.json.JSONObject

/** 平台内置的专业大类目录（只含分类坐标，不含任何课程或题目内容）。 */
object CategoryCatalog {
    data class Category(val code: String, val name: String)
    val all = listOf(
        Category("41", "农林牧渔"),
        Category("42", "资源环境与安全"),
        Category("43", "能源动力与材料"),
        Category("44", "土木建筑"),
        Category("45", "水利"),
        Category("46", "装备制造"),
        Category("47", "生物与化工"),
        Category("48", "轻工纺织"),
        Category("49", "食品药品与粮食"),
        Category("50", "交通运输"),
        Category("51", "电子与信息"),
        Category("52", "医药卫生"),
        Category("53", "财经商贸"),
        Category("54", "旅游"),
        Category("55", "文化艺术"),
        Category("56", "新闻传播"),
        Category("57", "教育与体育"),
        Category("58", "公安与司法"),
        Category("59", "公共管理与服务"),
    )
    fun name(code: String): String = all.firstOrNull { it.code == code }?.name ?: "未分类"
}

data class Manifest(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val license: String,
    val formatVersion: Int,
    val categories: List<String>,
    val icon: String = "",
)

data class Course(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val tags: List<String>,
    val estimatedMinutes: Int,
    val lessons: List<Lesson>,
)

data class Lesson(
    val id: String,
    val title: String,
    val blocks: List<LessonBlock>,
    val examples: List<WorkedExample> = emptyList(),
)

/** 课程例题：题干 + 分步解析 + 答案；可选关联题库题目 id，在课程页内嵌作答与判分。 */
data class WorkedExample(
    val id: String,
    val title: String,
    val stem: String,
    val steps: List<String>,
    val answer: String,
    val questionId: String?,
)

data class LessonBlock(
    val type: String,
    val text: String,
    val items: List<String>,
    val language: String,
)

data class Media(val type: String, val src: String, val alt: String)

data class QuestionOption(val id: String, val text: String)

/** 图片热区，坐标为 0..1 归一化值。 */
data class HotRegion(val id: String, val label: String, val x: Float, val y: Float, val w: Float, val h: Float)

data class TruthRow(val label: String, val cells: List<String>)

data class Question(
    val id: String,
    val type: String,
    val category: String,
    val topic: String,
    val difficulty: Int,
    val points: Double,
    val stem: String,
    val media: List<Media>,
    val options: List<QuestionOption>,
    /** 统一承载：String / Boolean / Double / List<String> / List<List<String>> */
    val answer: Any?,
    val accept: List<String>,
    val acceptRegex: List<String>,
    val explanation: String,
    val tags: List<String>,
    val dimensions: Map<String, Double>,
    val caseSensitive: Boolean,
    val tolerance: Double,
    val sortItems: List<QuestionOption>,
    val regions: List<HotRegion>,
    val truthColumns: List<String>,
    val truthRows: List<TruthRow>,
    val template: String?,
    val shuffleOptions: Boolean,
)

data class Simulation(
    val id: String,
    val engine: String,
    val title: String,
    val description: String,
    val category: String,
    val difficulty: Int,
    val points: Double,
    val dimensions: Map<String, Double>,
    /** task：按目标评分；sandbox：可自由操作，不产生分数 */
    val mode: String,
    val timeLimitSeconds: Int,
    val config: JSONObject,
)

data class ExamFilters(
    val categories: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val difficulties: List<Int> = emptyList(),
    val questionTypes: List<String> = emptyList(),
    val engines: List<String> = emptyList(),
)

data class ExamSection(
    val id: String,
    val title: String,
    val kind: String,
    val questionIds: List<String>,
    val simulationIds: List<String>,
    val filters: ExamFilters,
    val count: Int,
    val pointsEach: Double?,
    val shuffle: Boolean,
)

data class Exam(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val durationMinutes: Int,
    val passScore: Double?,
    val scoringProfileId: String,
    val sections: List<ExamSection>,
    val shuffle: Boolean,
    val seed: Long?,
)

data class DimensionMatch(
    val questionTypes: List<String> = emptyList(),
    val simEngines: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
)

data class DimensionDef(
    val id: String,
    val name: String,
    val description: String,
    val weight: Double,
    val match: DimensionMatch,
)

data class MasteryLevel(val id: String, val name: String, val min: Double)

data class RecommendationRule(
    val id: String,
    val severity: String,
    val title: String,
    val message: String,
    val actions: List<String>,
    val conditions: JSONObject,
)

data class ScoringProfile(
    val id: String,
    val name: String,
    val dimensions: List<DimensionDef>,
    val partialCredit: Map<String, Double>,
    val penaltyPerWrong: Double,
    val difficultyMultipliers: Map<Int, Double>,
    val passScore: Double,
    val mastery: List<MasteryLevel>,
    val recommendations: List<RecommendationRule>,
)

data class ScoringConfig(
    val defaultProfile: String,
    val profiles: List<ScoringProfile>,
) {
    fun profile(id: String?): ScoringProfile? {
        if (!id.isNullOrBlank()) profiles.firstOrNull { it.id == id }?.let { return it }
        return profiles.firstOrNull { it.id == defaultProfile } ?: profiles.firstOrNull()
    }
}

data class TrainingPackage(
    val manifest: Manifest,
    val courses: List<Course>,
    val questions: List<Question>,
    val exams: List<Exam>,
    val scoring: ScoringConfig,
    val simulations: List<Simulation>,
) {
    val categoryCodes: Set<String> get() = (courses.map { it.category } + questions.map { it.category } + exams.map { it.category } + simulations.map { it.category }).filter { it.isNotBlank() }.toSet()
    fun question(id: String) = questions.firstOrNull { it.id == id }
    fun simulation(id: String) = simulations.firstOrNull { it.id == id }
    fun exam(id: String) = exams.firstOrNull { it.id == id }
    fun course(id: String) = courses.firstOrNull { it.id == id }
}
