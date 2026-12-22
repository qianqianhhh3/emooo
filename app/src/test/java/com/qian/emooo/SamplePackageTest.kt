package com.qian.emooo

import com.qian.emooo.core.ExamBuilder
import com.qian.emooo.core.ScoringEngine
import com.qian.emooo.data.PackageParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class SamplePackageTest {
    private fun findRoot(): File {
        val candidates = listOf("../examples/sample-pack", "../../examples/sample-pack", "examples/sample-pack")
        return candidates.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("sample pack not found from ${File(".").absolutePath}")
    }

    @Test fun parseZipAndBuildExam() {
        val zip = File("examples/sample-pack.zip").let { if (it.isFile) it else File("../examples/sample-pack.zip") }
        if (!zip.isFile) return
        val files = PackageParser.readZip(FileInputStream(zip))
        val pkg = PackageParser.parseFiles(files.files)
        assertEquals("org.emooo.sample.validation", pkg.manifest.id)
        assertEquals(2, pkg.courses.size)
        assertEquals(12, pkg.questions.size)
        assertEquals(2, pkg.exams.size)
        assertEquals(9, pkg.simulations.size)
        val exam = pkg.exam("exam_full")!!
        val built = ExamBuilder.build(pkg, exam)
        assertEquals(12, built.questions.size)
        assertEquals(7, built.simulations.size)
        assertTrue(built.totalPoints > 0)
        val profile = pkg.scoring.profile("default")
        assertNotNull(profile)
    }

    @Test fun scoringBlockUsesWeights() {
        val root = findRoot()
        val files = LinkedHashMap<String, ByteArray>()
        root.walkTopDown().filter { it.isFile }.forEach {
            files[it.relativeTo(root).path.replace('\\', '/')] = it.readBytes()
        }
        val pkg = PackageParser.parseFiles(files)
        val outcomes = listOf(
            com.qian.emooo.core.ItemOutcome(
                id = "q", title = "q", kind = "question", type = "single", engine = "",
                category = "51", difficulty = 1, tags = emptyList(), possible = 10.0, earned = 10.0,
            ),
            com.qian.emooo.core.ItemOutcome(
                id = "s", title = "s", kind = "simulation", type = "", engine = "circuit",
                category = "51", difficulty = 1, tags = emptyList(), possible = 10.0, earned = 5.0,
            ),
        )
        val result = ScoringEngine.score(pkg, outcomes)
        // knowledge 100% × 0.6 + operation 50% × 0.4 = 80
        assertEquals(80.0, result.overall, 0.001)
        assertNotNull(result.recommendations)
    }
}
