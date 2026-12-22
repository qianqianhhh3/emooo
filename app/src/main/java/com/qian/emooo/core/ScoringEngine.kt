package com.qian.emooo.core

import com.qian.emooo.model.DimensionDef
import com.qian.emooo.model.Question
import com.qian.emooo.model.RecommendationRule
import com.qian.emooo.model.ScoringProfile
import com.qian.emooo.model.Simulation
import org.json.JSONObject

/** 一道题或一个仿真在评分时的表现。earned / possible 为原始分（未乘难度系数）。 */
data class ItemOutcome(
    val id: String,
    val title: String,
    val kind: String,
    val type: String,
    val engine: String,
    val category: String,
    val difficulty: Int,
    val tags: List<String>,
    val possible: Double,
    val earned: Double,
    val dimensions: Map<String, Double> = emptyMap(),
    val feedback: String = "",
    val unanswered: Boolean = false,
)

data class DimensionScore(
    val id: String,
    val name: String,
    val weight: Double,
    val earned: Double,
    val possible: Double,
    val ratio: Double?,
)

data class Recommendation(
    val id: String,
    val severity: String,
    val title: String,
    val message: String,
    val actions: List<String>,
)

data class ScoringResult(
    val profileId: String,
    val profileName: String,
    val overall: Double,
    val earned: Double,
    val possible: Double,
    val passScore: Double,
    val passed: Boolean,
    val masteryId: String,
    val masteryName: String,
    val dimensions: List<DimensionScore>,
    val recommendations: List<Recommendation>,
    val outcomes: List<ItemOutcome>,
)

fun Question.toOutcome(grade: QuestionGrade): ItemOutcome = ItemOutcome(
    id = id, title = stem.take(36), kind = "question", type = type, engine = "",
    category = category, difficulty = difficulty, tags = tags,
    possible = points, earned = points * grade.ratio, dimensions = dimensions,
    feedback = grade.feedback + (if (grade.correct) "" else "，应得：${grade.expectedText}"),
    unanswered = grade.userText == "未作答",
)

fun Simulation.toOutcome(ratio: Double, feedback: String = "", unanswered: Boolean = false): ItemOutcome = ItemOutcome(
    id = id, title = title, kind = "simulation", type = "", engine = engine,
    category = category, difficulty = difficulty, tags = emptyList(),
    possible = points, earned = points * ratio.coerceIn(0.0, 1.0), dimensions = dimensions,
    feedback = feedback, unanswered = unanswered,
)

data class ScoringOptions(
    val profileId: String? = null,
    val passScoreOverride: Double? = null,
)

/**
 * 评分算法：题目与仿真的原始得分先按难度系数折算，再按维度分摊；
 * 各维度得分率按包内权重加权得到总分。维度归属优先用条目自己的 dimensions，
 * 其次用评分方案中维度声明的 match 条件，最后落到「通用维度」。
 */
object ScoringEngine {
    fun score(pkg: com.qian.emooo.model.TrainingPackage, outcomes: List<ItemOutcome>, options: ScoringOptions = ScoringOptions()): ScoringResult {
        val profile = pkg.scoring.profile(options.profileId)
            ?: error("未找到可用的评分方案")
        val usable = outcomes.filter { it.possible > 0 }
        val dimensionEarned = HashMap<String, Double>()
        val dimensionPossible = HashMap<String, Double>()
        val effectiveOutcomes = ArrayList<ItemOutcome>(usable.size)
        var totalEarned = 0.0
        var totalPossible = 0.0

        for (o in usable) {
            val mult = profile.difficultyMultipliers[o.difficulty] ?: 1.0
            val possible = o.possible * mult
            val earned = o.earned.coerceIn(0.0, o.possible) * mult
            totalEarned += earned
            totalPossible += possible
            effectiveOutcomes.add(o.copy(possible = possible, earned = earned))
            val allocation = allocate(profile, o)
            for ((dim, share) in allocation) {
                dimensionPossible[dim] = (dimensionPossible[dim] ?: 0.0) + possible * share
                dimensionEarned[dim] = (dimensionEarned[dim] ?: 0.0) + earned * share
            }
        }

        val dimScores = profile.dimensions.map { d ->
            val possible = dimensionPossible[d.id] ?: 0.0
            val earned = dimensionEarned[d.id] ?: 0.0
            DimensionScore(
                id = d.id, name = d.name, weight = d.weight, earned = earned,
                possible = possible, ratio = if (possible > 0) (earned / possible).coerceIn(0.0, 1.0) else null,
            )
        }
        val activeDims = dimScores.filter { it.ratio != null }
        val overall = if (activeDims.isEmpty()) 0.0 else {
            val weightSum = activeDims.sumOf { it.weight }
            if (weightSum <= 0) 0.0 else activeDims.sumOf { it.ratio!! * it.weight } / weightSum * 100.0
        }
        val passScore = options.passScoreOverride ?: profile.passScore
        val mastery = profile.mastery.firstOrNull { overall >= it.min } ?: profile.mastery.last()
        val recs = evaluateRecommendations(profile, overall, dimScores, passScore).take(6)

        return ScoringResult(
            profileId = profile.id, profileName = profile.name,
            overall = overall.coerceIn(0.0, 100.0), earned = totalEarned, possible = totalPossible,
            passScore = passScore, passed = overall >= passScore,
            masteryId = mastery.id, masteryName = mastery.name,
            dimensions = dimScores, recommendations = recs, outcomes = effectiveOutcomes,
        )
    }

    private fun allocate(profile: ScoringProfile, o: ItemOutcome): Map<String, Double> {
        if (o.dimensions.isNotEmpty()) {
            val valid = o.dimensions.filter { it.value > 0 && profile.dimensions.any { d -> d.id == it.key } }
            val sum = valid.values.sum()
            if (sum > 0) return valid.mapValues { it.value / sum }
        }
        val specific = profile.dimensions.filter { d ->
            val m = d.match
            val hasConstraint = m.questionTypes.isNotEmpty() || m.simEngines.isNotEmpty() ||
                m.categories.isNotEmpty() || m.tags.isNotEmpty()
            if (!hasConstraint) return@filter false
            val typeOk = m.questionTypes.isEmpty() || o.type in m.questionTypes
            val engineOk = m.simEngines.isEmpty() || o.engine in m.simEngines
            val catOk = m.categories.isEmpty() || o.category in m.categories
            val tagOk = m.tags.isEmpty() || o.tags.any { it in m.tags }
            typeOk && engineOk && catOk && tagOk
        }
        if (specific.isNotEmpty()) {
            // 条件越多越具体，只归入最具体的一组，避免跨维度重复计权
            val maxSpecific = specific.maxOf { specificity(it) }
            val chosen = specific.filter { specificity(it) == maxSpecific }
            // 同具体度的多个维度按权重分摊
            val sum = chosen.sumOf { it.weight }
            return if (sum > 0) chosen.associate { it.id to it.weight / sum } else mapOf(chosen.first().id to 1.0)
        }
        val generic = profile.dimensions.filter {
            it.match.questionTypes.isEmpty() && it.match.simEngines.isEmpty() &&
                it.match.categories.isEmpty() && it.match.tags.isEmpty()
        }
        if (generic.isNotEmpty()) {
            val sum = generic.sumOf { it.weight }
            return if (sum > 0) generic.associate { it.id to it.weight / sum } else mapOf(generic.first().id to 1.0)
        }
        val first = profile.dimensions.maxByOrNull { it.weight } ?: profile.dimensions.first()
        return mapOf(first.id to 1.0)
    }

    private fun specificity(d: DimensionDef): Int =
        d.match.questionTypes.size + d.match.simEngines.size + d.match.categories.size + d.match.tags.size

    private fun evaluateRecommendations(profile: ScoringProfile, overall: Double, dims: List<DimensionScore>, passScore: Double): List<Recommendation> {
        return profile.recommendations.filter { rule -> matches(profile, rule.conditions, overall, dims, passScore) }.map { rule ->
            Recommendation(rule.id, rule.severity, rule.title, rule.message, rule.actions)
        }
    }

    private fun matches(profile: ScoringProfile, c: JSONObject, overall: Double, dims: List<DimensionScore>, passScore: Double): Boolean {
        if (c.length() == 0) return false
        if (c.has("always") && c.optBoolean("always", false)) {
            // always=true 作为兜底/通用建议，其余条件仍要满足
        } else if (c.has("always") && !c.optBoolean("always", true)) {
            return false
        }
        if (c.has("minOverall") && overall < c.optDouble("minOverall")) return false
        if (c.has("maxOverall") && overall > c.optDouble("maxOverall")) return false
        val dimId = if (c.has("dimension")) c.optString("dimension") else null
        val dim = dimId?.let { id -> dims.firstOrNull { it.id == id } }
        if (c.has("dimension")) {
            val ratio = dim?.ratio ?: return false
            if (c.has("minDimension") && ratio < c.optDouble("minDimension")) return false
            if (c.has("maxDimension") && ratio > c.optDouble("maxDimension")) return false
        }
        if (c.has("passed")) {
            val passed = c.optBoolean("passed")
            if ((overall >= passScore) != passed) return false
        }
        return true
    }
}
