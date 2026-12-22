package com.qian.emooo

import com.qian.emooo.sim.CircuitElement
import com.qian.emooo.sim.CircuitSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class CircuitSolverTest {
    @Test fun simpleResistor() {
        val elements = listOf(
            CircuitElement("bat", "battery", "电源", value = 6.0),
            CircuitElement("r1", "resistor", "R1", value = 6.0),
        )
        val solution = CircuitSolver.solve(elements, listOf("bat.a" to "r1.a", "bat.b" to "r1.b"))
        assertNull(solution.error)
        assertEquals(1.0, solution.readings["r1"]!!.current!!, 1e-6)
        assertEquals(6.0, solution.readings["r1"]!!.voltage!!, 1e-6)
    }

    @Test fun switchControlsCurrent() {
        val elements = listOf(
            CircuitElement("bat", "battery", "电源", value = 6.0),
            CircuitElement("sw", "switch", "S1", closed = false),
            CircuitElement("r1", "resistor", "R1", value = 6.0),
        )
        val wires = listOf("bat.a" to "sw.a", "sw.b" to "r1.a", "bat.b" to "r1.b")
        val open = CircuitSolver.solve(elements, wires)
        assertNull(open.error)
        assertEquals(0.0, open.readings["r1"]!!.current!!, 0.01)
        val closed = CircuitSolver.solve(elements.map { if (it.id == "sw") it.copy(closed = true) else it }, wires)
        assertEquals(1.0, closed.readings["r1"]!!.current!!, 1e-6)
        assertEquals(0.0, closed.readings["sw"]!!.voltage!!, 1e-6)
    }

    @Test fun parallelResistors() {
        val elements = listOf(
            CircuitElement("bat", "battery", "电源", value = 12.0),
            CircuitElement("r1", "resistor", "R1", value = 6.0),
            CircuitElement("r2", "resistor", "R2", value = 12.0),
            CircuitElement("ammeter", "ammeter", "A"),
        )
        val wires = listOf(
            "bat.a" to "ammeter.a", "ammeter.b" to "r1.a", "r1.a" to "r2.a", "r1.b" to "bat.b", "r2.b" to "bat.b",
        )
        val s = CircuitSolver.solve(elements, wires)
        assertNull(s.error)
        assertEquals(2.0, s.readings["r1"]!!.current!!, 1e-4)
        assertEquals(1.0, s.readings["r2"]!!.current!!, 1e-4)
        assertEquals(3.0, s.readings["ammeter"]!!.current!!, 1e-3)
    }

    @Test fun voltmeterReadsVoltage() {
        val elements = listOf(
            CircuitElement("bat", "battery", "电源", value = 9.0),
            CircuitElement("r1", "resistor", "R1", value = 3.0),
            CircuitElement("vm", "voltmeter", "V"),
        )
        val wires = listOf("bat.a" to "r1.a", "r1.b" to "bat.b", "r1.a" to "vm.a", "r1.b" to "vm.b")
        val s = CircuitSolver.solve(elements, wires)
        assertNull(s.error)
        assertEquals(9.0, s.readings["vm"]!!.voltage!!, 1e-6)
        assertEquals(3.0, s.readings["r1"]!!.current!!, 1e-6)
    }

    @Test fun floatingResistorDoesNotBreakSolve() {
        val elements = listOf(
            CircuitElement("bat", "battery", "电源", value = 5.0),
            CircuitElement("r1", "resistor", "R1", value = 10.0),
            CircuitElement("r2", "resistor", "R2", value = 10.0),
        )
        val s = CircuitSolver.solve(elements, listOf("bat.a" to "r1.a", "bat.b" to "r1.b"))
        assertNotNull(s.readings["r2"])
        assertNull(s.error)
    }
}
