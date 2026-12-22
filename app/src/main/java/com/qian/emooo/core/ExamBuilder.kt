package com.qian.emooo.core

import com.qian.emooo.model.Exam
import com.qian.emooo.model.ExamFilters
import com.qian.emooo.model.Question
import com.qian.emooo.model.Simulation
import com.qian.emooo.model.TrainingPackage
import java.util.Random

data class ExamQuestionItem(val question: Question, val points: Double)
data class BuiltExam(
    val exam: Exam,
    val questions: List<ExamQuestionItem>,
    val simulations: List<Simulation>,
    val totalPoints: Double,
    val scoringProfileId: String,
)

object ExamBuilder {
    fun build(pkg: TrainingPackage, exam: Exam): BuiltExam {
        val rng = Random(exam.seed ?: System.nanoTime())
        val questions = ArrayList<ExamQuestionItem>()
        val simulations = ArrayList<Simulation>()
        val usedQ = HashSet<String>()
        val usedS = HashSet<String>()

        for (section in exam.sections) {
            if (section.kind == "simulations") {
                if (section.simulationIds.isNotEmpty()) {
                    for (id in section.simulationIds.distinct()) {
                        if (!usedS.add(id)) continue
                        val sim = pkg.simulation(id) ?: continue
                        simulations.add(if (section.pointsEach != null) sim.copy(points = section.pointsEach) else sim)
                    }
                } else {
                    val pool = pkg.simulations.filter { it.mode != "sandbox" && matchesSim(it, section.filters) && it.id !in usedS }.toMutableList()
                    if (section.shuffle || exam.shuffle) pool.shuffle(rng)
                    pool.take(section.count.coerceAtLeast(0)).forEach { sim ->
                        usedS.add(sim.id)
                        simulations.add(if (section.pointsEach != null) sim.copy(points = section.pointsEach) else sim)
                    }
                }
            } else {
                if (section.questionIds.isNotEmpty()) {
                    for (id in section.questionIds) {
                        if (!usedQ.add(id)) continue
                        val q = pkg.question(id) ?: continue
                        val pts = section.pointsEach ?: q.points
                        questions.add(ExamQuestionItem(q, pts))
                    }
                } else {
                    val pool = pkg.questions.filter { matchesQuestion(it, section.filters) && it.id !in usedQ }.toMutableList()
                    if (section.shuffle || exam.shuffle) pool.shuffle(rng)
                    pool.take(section.count.coerceAtLeast(0)).forEach { q ->
                        usedQ.add(q.id)
                        questions.add(ExamQuestionItem(q, section.pointsEach ?: q.points))
                    }
                }
            }
        }
        if (exam.shuffle && exam.seed == null) {
            questions.shuffle(rng)
            simulations.shuffle(rng)
        }
        val total = questions.sumOf { it.points } + simulations.sumOf { it.points }
        return BuiltExam(exam, questions, simulations, total, exam.scoringProfileId)
    }

    fun selectQuestions(pkg: TrainingPackage, filters: ExamFilters, count: Int, seed: Long? = null): List<Question> {
        val pool = pkg.questions.filter { matchesQuestion(it, filters) }.toMutableList()
        pool.shuffle(Random(seed ?: System.nanoTime()))
        return pool.take(count.coerceAtLeast(0))
    }

    private fun matchesQuestion(q: Question, f: ExamFilters): Boolean {
        if (f.categories.isNotEmpty() && q.category !in f.categories) return false
        if (f.difficulties.isNotEmpty() && q.difficulty !in f.difficulties) return false
        if (f.questionTypes.isNotEmpty() && q.type !in f.questionTypes) return false
        if (f.topics.isNotEmpty() && q.topic !in f.topics) return false
        if (f.tags.isNotEmpty() && q.tags.none { it in f.tags }) return false
        return true
    }

    private fun matchesSim(s: Simulation, f: ExamFilters): Boolean {
        if (f.categories.isNotEmpty() && s.category !in f.categories) return false
        if (f.difficulties.isNotEmpty() && s.difficulty !in f.difficulties) return false
        if (f.engines.isNotEmpty() && s.engine !in f.engines) return false
        if (f.tags.isNotEmpty()) return false
        return true
    }
}
