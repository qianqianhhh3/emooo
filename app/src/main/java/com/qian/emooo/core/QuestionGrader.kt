package com.qian.emooo.core

import com.qian.emooo.model.Question
import com.qian.emooo.model.ScoringProfile
import kotlin.math.abs

data class QuestionGrade(
    val ratio: Double,
    val correct: Boolean,
    val userText: String,
    val expectedText: String,
    val feedback: String,
)

object QuestionGrader {
    fun grade(q: Question, userAnswer: Any?, profile: ScoringProfile): QuestionGrade {
        val ratio = when (q.type) {
            "single", "identify", "hotspot" -> {
                val expected = q.answer?.toString().orEmpty()
                val got = userAnswer?.toString().orEmpty()
                if (expected.isNotBlank() && expected == got) 1.0 else 0.0
            }
            "boolean" -> {
                val expected = when (val a = q.answer) {
                    is Boolean -> a
                    else -> a?.toString()?.lowercase() == "true"
                }
                val got = when (val a = userAnswer) {
                    is Boolean -> a
                    else -> a?.toString()?.lowercase() == "true"
                }
                if (expected == got) 1.0 else 0.0
            }
            "multiple" -> {
                val expected = toStringList(q.answer).toSet()
                val got = toStringList(userAnswer).toSet()
                if (expected.isEmpty()) 0.0
                else if (expected == got) 1.0
                else {
                    val correctSelected = got.intersect(expected).size
                    val wrongSelected = (got - expected).size
                    val base = correctSelected.toDouble() / expected.size *
                        (profile.partialCredit["multiple"] ?: 0.0)
                    (base - wrongSelected * profile.penaltyPerWrong).coerceIn(0.0, 1.0)
                }
            }
            "fill", "code-fill", "short", "code" -> {
                val expectedList = toStringList(q.answer)
                val gotList = toStringList(userAnswer)
                if (expectedList.isEmpty()) 0.0
                else {
                    var hits = 0
                    for (i in expectedList.indices) {
                        val got = gotList.getOrNull(i).orEmpty()
                        if (textMatches(q, got, expectedList[i])) hits++
                    }
                    hits.toDouble() / expectedList.size
                }
            }
            "numeric" -> {
                val expected = (q.answer as? Number)?.toDouble()
                    ?: q.answer?.toString()?.trim()?.toDoubleOrNull()
                val got = (userAnswer as? Number)?.toDouble()
                    ?: userAnswer?.toString()?.trim()?.toDoubleOrNull()
                if (expected == null || got == null) 0.0
                else {
                    val tol = if (q.tolerance > 0) q.tolerance else 1e-9
                    if (abs(expected - got) <= tol) 1.0 else 0.0
                }
            }
            "sort" -> {
                val expected = toStringList(q.answer)
                val got = toStringList(userAnswer)
                if (expected.isEmpty()) 0.0
                else if (expected == got) 1.0
                else {
                    val same = expected.indices.count { i -> expected[i] == got.getOrNull(i) }
                    val natural = same.toDouble() / expected.size
                    natural * (profile.partialCredit["sort"] ?: 0.0)
                }
            }
            "truth" -> {
                val expected = toMatrix(q.answer)
                val got = toMatrix(userAnswer)
                val cells = expected.sumOf { it.size }
                if (cells == 0) 0.0
                else {
                    var hits = 0
                    for (r in expected.indices) {
                        for (c in expected[r].indices) {
                            if (normalizeText(q, got.getOrNull(r)?.getOrNull(c).orEmpty()) ==
                                normalizeText(q, expected[r][c])) hits++
                        }
                    }
                    hits.toDouble() / cells
                }
            }
            else -> 0.0
        }
        val exact = ratio >= 0.9999
        return QuestionGrade(
            ratio = ratio.coerceIn(0.0, 1.0),
            correct = exact,
            userText = displayAnswer(userAnswer),
            expectedText = expectedText(q),
            feedback = if (exact) "回答正确" else if (ratio > 0) "部分正确" else "回答不正确",
        )
    }

    private fun textMatches(q: Question, got: String, expected: String): Boolean {
        if (q.acceptRegex.isNotEmpty()) {
            return q.acceptRegex.any { pattern ->
                runCatching {
                    val options = if (q.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
                    Regex(pattern, options).matches(got.trim())
                }.getOrDefault(false)
            }
        }
        val nGot = normalizeText(q, got)
        val candidates = buildList {
            add(expected)
            addAll(expected.split('|'))
            addAll(q.accept)
            q.accept.forEach { addAll(it.split('|')) }
        }
        return candidates.any { normalizeText(q, it) == nGot }
    }

    private fun normalizeText(q: Question, s: String): String {
        val collapsed = s.trim().replace(Regex("\\s+"), " ")
        return if (q.caseSensitive) collapsed else collapsed.lowercase()
    }

    fun expectedText(q: Question): String = when (q.type) {
        "multiple" -> toStringList(q.answer).joinToString("、")
        "boolean" -> if (q.answer?.toString()?.lowercase() == "true") "正确" else "错误"
        "truth" -> toMatrix(q.answer).joinToString("；") { it.joinToString(" / ") }
        "sort" -> toStringList(q.answer).joinToString(" → ")
        "code-fill", "fill" -> toStringList(q.answer).joinToString(" | ")
        else -> q.answer?.toString().orEmpty()
    }

    private fun displayAnswer(a: Any?): String = when (a) {
        null -> "未作答"
        is Collection<*> -> a.joinToString("、") { it?.toString().orEmpty() }
        else -> a.toString()
    }

    private fun toStringList(v: Any?): List<String> = when (v) {
        null -> emptyList()
        is Collection<*> -> v.map { it?.toString().orEmpty() }
        is Array<*> -> v.map { it?.toString().orEmpty() }
        else -> listOf(v.toString())
    }

    private fun toMatrix(v: Any?): List<List<String>> = when (v) {
        is Collection<*> -> v.map { row ->
            when (row) {
                is Collection<*> -> row.map { it?.toString().orEmpty() }
                else -> listOf(row?.toString().orEmpty())
            }
        }
        else -> emptyList()
    }
}
