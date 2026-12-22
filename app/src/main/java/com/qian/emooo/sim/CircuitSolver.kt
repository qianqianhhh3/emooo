package com.qian.emooo.sim

import kotlin.math.abs

data class CircuitElement(
    val id: String,
    val type: String,
    val label: String,
    val value: Double = 0.0,
    val closed: Boolean = false,
    val fault: String? = null,
    val adjustable: Boolean = false,
    val minValue: Double = 0.0,
    val maxValue: Double = 0.0,
)

data class CircuitPortReading(
    val voltage: Double?,
    val current: Double?,
    val resistance: Double?,
    val display: String = "",
)

data class CircuitSolution(
    val readings: Map<String, CircuitPortReading>,
    val portVoltages: Map<String, Double>,
    val nodes: List<String>,
    val error: String?,
)

/**
 * 线性直流电路求解：导线并点 + 闭合开关并点后，用改进节点法（MNA）解节点电压。
 * 支持电阻、灯泡、电机、保险丝、电池、开关、电流表、电压表；
 * 伏特表按理想开路处理，安培表按极小内阻处理；孤立节点用极小漏电导固定参考电位。
 */
object CircuitSolver {
    private const val EPS = 1e-9
    private val terminalA = "a"
    private val terminalB = "b"

    private class Dsu {
        val parent = HashMap<String, String>()
        fun find(x: String): String {
            val p = parent[x] ?: run { parent[x] = x; x }
            if (p == x) return x
            val root = find(p)
            parent[x] = root
            return root
        }
        fun union(a: String, b: String) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }
    }

    fun solve(elements: List<CircuitElement>, wires: List<Pair<String, String>>): CircuitSolution {
        val byId = elements.associateBy { it.id }
        val dsu = Dsu()
        // 先让所有端点成为独立节点
        for (e in elements) {
            dsu.find(port(e.id, terminalA)); dsu.find(port(e.id, terminalB))
        }
        for ((a, b) in wires) {
            if (a !in byId && !a.contains('.')) return CircuitSolution(emptyMap(), emptyMap(), emptyList(), "导线端点无效：$a")
            dsu.union(a, b)
        }
        // 开关闭合 / 元件短路并点；故障开路会阻断元件自身导电
        for (e in elements) {
            val closedSwitch = e.type == "switch" && (e.closed || e.fault == "short") && e.fault != "open"
            val shorted = e.fault == "short" && e.type != "battery" && e.type != "switch" && e.type != "source"
            if (closedSwitch || shorted) dsu.union(port(e.id, terminalA), port(e.id, terminalB))
        }

        val groundPort = elements.firstOrNull { it.type == "battery" || it.type == "source" }
            ?.let { port(it.id, terminalB) }
            ?: elements.firstOrNull()?.let { port(it.id, terminalA) }
            ?: "gnd"
        val groundRoot = dsu.find(groundPort)

        val allRoots = LinkedHashSet<String>()
        for (e in elements) {
            allRoots.add(dsu.find(port(e.id, terminalA)))
            allRoots.add(dsu.find(port(e.id, terminalB)))
        }
        val nonGroundRoots = allRoots.filter { it != groundRoot }
        val index = nonGroundRoots.withIndex().associate { it.value to it.index }
        val nNodes = nonGroundRoots.size

        val voltageSources = elements.filter {
            (it.type == "battery" || it.type == "source") && it.fault != "open"
        }
        val nSources = voltageSources.size
        val size = nNodes + nSources
        if (size == 0) {
            return CircuitSolution(elements.associate { it.id to CircuitPortReading(0.0, 0.0, resistanceOf(it), "0 V / 0 A") }, emptyMap(), allRoots.toList(), null)
        }
        val a = Array(size) { DoubleArray(size) }
        val b = DoubleArray(size)

        fun nodeIndex(portRef: String): Int = index[dsu.find(portRef)] ?: -1

        fun stampConductance(p: String, n: String, g: Double) {
            if (g == 0.0) return
            val i = nodeIndex(p); val j = nodeIndex(n)
            if (i >= 0) a[i][i] += g
            if (j >= 0) a[j][j] += g
            if (i >= 0 && j >= 0) { a[i][j] -= g; a[j][i] -= g }
        }

        // 微小漏电导固定每个非地节点，避免悬空支路造成奇异矩阵
        for (i in 0 until nNodes) a[i][i] += 1e-9

        for (e in elements) {
            val pa = port(e.id, terminalA); val pb = port(e.id, terminalB)
            when (e.type) {
                "resistor", "lamp", "motor", "fuse" -> {
                    if (e.fault == "open" || e.fault == "short") continue
                    val r = e.value
                    if (r <= 0) return CircuitSolution(emptyMap(), emptyMap(), allRoots.toList(), "元件 ${e.label.ifBlank { e.id }} 的电阻必须大于 0")
                    stampConductance(pa, pb, 1.0 / r)
                }
                "ammeter" -> {
                    if (e.fault == "open") continue
                    stampConductance(pa, pb, 1.0 / 1e-4)
                }
                "voltmeter" -> {
                    // 理想电压表：开路，不参与导电
                }
                "switch" -> {
                    // 闭合已在并点阶段处理；断开不导电
                }
                "battery", "source" -> {
                    // 在下方按电压源统一写入
                }
                else -> return CircuitSolution(emptyMap(), emptyMap(), allRoots.toList(), "不支持的元件类型：${e.type}")
            }
        }

        for ((k, e) in voltageSources.withIndex()) {
            val p = port(e.id, terminalA); val n = port(e.id, terminalB)
            val pi = nodeIndex(p); val ni = nodeIndex(n)
            val branch = nNodes + k
            if (pi == ni) continue
            val v = if (e.fault == "short") 0.0 else e.value
            if (pi >= 0) { a[pi][branch] += 1.0; a[branch][pi] += 1.0 }
            if (ni >= 0) { a[ni][branch] -= 1.0; a[branch][ni] -= 1.0 }
            b[branch] = v
        }

        val x = solveLinear(a, b) ?: return CircuitSolution(
            emptyMap(), emptyMap(), allRoots.toList(),
            "电路无解：请检查是否短路、电压源是否冲突或存在未闭合回路",
        )

        val rootVoltage = HashMap<String, Double>()
        rootVoltage[groundRoot] = 0.0
        for ((root, i) in index) rootVoltage[root] = x[i]
        fun voltageAt(portRef: String): Double = rootVoltage[dsu.find(portRef)] ?: 0.0

        val portVoltages = LinkedHashMap<String, Double>()
        for (e in elements) {
            portVoltages[port(e.id, terminalA)] = voltageAt(port(e.id, terminalA))
            portVoltages[port(e.id, terminalB)] = voltageAt(port(e.id, terminalB))
        }

        val readings = LinkedHashMap<String, CircuitPortReading>()
        for (e in elements) {
            val va = voltageAt(port(e.id, terminalA)); val vb = voltageAt(port(e.id, terminalB))
            val dv = va - vb
            val reading = when (e.type) {
                "resistor", "lamp", "motor", "fuse" -> {
                    val r = e.value
                    val i = if (r > 0 && e.fault != "open" && e.fault != "short") dv / r else if (e.fault == "short") Double.NaN else 0.0
                    CircuitPortReading(dv, i, r)
                }
                "ammeter" -> {
                    val i = if (e.fault == "open") 0.0 else dv / 1e-4
                    CircuitPortReading(dv, i, if (e.fault == "open") null else 1e-4)
                }
                "voltmeter" -> CircuitPortReading(dv, 0.0, null)
                "switch" -> CircuitPortReading(if (e.closed && e.fault != "open") 0.0 else dv, null, null)
                "battery", "source" -> {
                    val k = voltageSources.indexOf(e)
                    val branchCurrent = if (k >= 0) -x[nNodes + k] else null
                    CircuitPortReading(dv, branchCurrent, null)
                }
                else -> null
            }
            if (reading != null) {
                readings[e.id] = reading.copy(display = formatReadings(reading, e.type))
            }
        }
        return CircuitSolution(readings, portVoltages, allRoots.toList(), null)
    }

    private fun formatReadings(r: CircuitPortReading, type: String): String = when (type) {
        "voltmeter" -> "读数 ${fmt(r.voltage)} V"
        "ammeter" -> "读数 ${fmt(r.current)} A"
        "battery", "source" -> "${fmt(r.voltage)} V"
        else -> "${fmt(r.voltage)} V / ${fmt(r.current)} A"
    }

    fun resistanceOf(e: CircuitElement): Double? = when (e.type) {
        "resistor", "lamp", "motor", "fuse" -> e.value
        "ammeter" -> 1e-4
        else -> null
    }

    private fun fmt(v: Double?): String {
        if (v == null || v.isNaN() || v.isInfinite()) return "—"
        val a = abs(v)
        return when {
            a < 1e-3 && a > 0 -> "%.2e".format(v)
            a >= 1000 -> "%.2f".format(v)
            else -> "%.3f".format(v).trimEnd('0').trimEnd('.')
        }
    }

    private fun port(id: String, terminal: String) = "$id.$terminal"

    /** 高斯消元（列主元）。返回 null 表示矩阵奇异。 */
    private fun solveLinear(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val n = rhs.size
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (abs(matrix[row][col]) > abs(matrix[pivot][col])) pivot = row
            if (abs(matrix[pivot][col]) < 1e-12) return null
            if (pivot != col) {
                val tmp = matrix[pivot]; matrix[pivot] = matrix[col]; matrix[col] = tmp
                val t = rhs[pivot]; rhs[pivot] = rhs[col]; rhs[col] = t
            }
            val div = matrix[col][col]
            for (j in col until n) matrix[col][j] /= div
            rhs[col] /= div
            for (row in 0 until n) {
                if (row == col) continue
                val factor = matrix[row][col]
                if (abs(factor) < 1e-15) continue
                for (j in col until n) matrix[row][j] -= factor * matrix[col][j]
                rhs[row] -= factor * rhs[col]
            }
        }
        for (v in rhs) if (v.isNaN() || v.isInfinite()) return null
        return rhs
    }
}
