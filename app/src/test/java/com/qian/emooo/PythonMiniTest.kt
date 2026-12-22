package com.qian.emooo

import com.qian.emooo.sim.PythonMini
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PythonMiniTest {
    private fun run(code: String, stdin: String = ""): String {
        val r = PythonMini().run(code, stdin)
        assertNull(r.error, r.error)
        return r.output
    }

    @Test fun arithmeticAndPrint() {
        assertEquals("7\n2.5\n2\n", run("print(3 + 4)\nprint(5 / 2)\nprint(7 // 3)\n"))
    }

    @Test fun inputAndIf() {
        val code = "n = int(input())\nif n % 2 == 0:\n    print('even')\nelse:\n    print('odd')\n"
        assertEquals("even\n", run(code, "4"))
        assertEquals("odd\n", run(code, "3"))
    }

    @Test fun forLoopAndFn() {
        val code = "def f(n):\n    s = 0\n    for i in range(1, n + 1):\n        s += i\n    return s\nprint(f(10))\n"
        assertEquals("55\n", run(code))
    }

    @Test fun listAndString() {
        val code = "a = [1, 2]\na.append(3)\nprint(len(a), a[0])\nprint('ab' * 2)\n"
        assertEquals("3 1\nabab\n", run(code))
    }

    @Test fun whileLoop() {
        val code = "i = 0\nwhile i < 3:\n    print(i)\n    i += 1\n"
        assertEquals("0\n1\n2\n", run(code))
    }

    @Test fun fString() {
        assertEquals("x=3.14\n", run("x = 3.14159\nprint(f'x={x:.2f}')\n"))
    }
}
