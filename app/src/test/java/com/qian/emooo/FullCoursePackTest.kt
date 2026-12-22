package com.qian.emooo

import com.qian.emooo.core.ExamBuilder
import com.qian.emooo.data.PackageParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class FullCoursePackTest {
    @Test fun fullCoursePackParsesAndCoversEverything() {
        val zip = File("examples/full-course-pack.zip").let { if (it.isFile) it else File("../examples/full-course-pack.zip") }
        if (!zip.isFile) return
        val files = PackageParser.readZip(FileInputStream(zip))
        val pkg = PackageParser.parseFiles(files.files)
        assertEquals("org.emooo.fullcourse.demo", pkg.manifest.id)
        assertEquals(4, pkg.courses.size)
        assertEquals(10, pkg.courses.sumOf { it.lessons.size })
        assertEquals(14, pkg.questions.size)
        assertEquals(2, pkg.exams.size)
        assertEquals(9, pkg.simulations.size)
        val types = pkg.questions.map { it.type }.toSet()
        assertEquals(
            setOf("single", "multiple", "boolean", "fill", "numeric", "short", "code", "code-fill", "sort", "truth", "hotspot", "identify"),
            types,
        )
        assertEquals(setOf("circuit", "python", "topology", "assembly3d", "form", "lab"), pkg.simulations.map { it.engine }.toSet())
        val built = ExamBuilder.build(pkg, pkg.exam("exam_full")!!)
        assertEquals(14, built.questions.size)
        assertEquals(7, built.simulations.size)
        assertTrue(built.totalPoints > 0)
        assertTrue("每节课都要有例题", pkg.courses.flatMap { it.lessons }.all { it.examples.isNotEmpty() })
        // 所有课程图片必须能在包内找到
        for (course in pkg.courses) for (lesson in course.lessons) for (b in lesson.blocks) {
            if (b.type == "image") assertTrue("missing ${b.text}", files.files.containsKey(b.text))
        }
    }
}
