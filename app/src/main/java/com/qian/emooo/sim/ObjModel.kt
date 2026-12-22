package com.qian.emooo.sim

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.qian.emooo.data.AppStore
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)

data class ObjFace(
    val vertices: IntArray,
    val normals: IntArray?,
    val material: String?,
)

data class ObjModel(
    val vertices: List<Vec3>,
    val normals: List<Vec3>,
    val faces: List<ObjFace>,
    val materials: Map<String, Color>,
)

/**
 * 读取包内 Wavefront OBJ（纯文本）。只解析静态网格需要的 v / vn / f / mtllib / usemtl；
 * 不支持的自由曲面、动画等字段直接忽略，保证 LLM 生成的简单网格可稳定加载。
 */
fun loadObjModel(store: AppStore?, path: String?): ObjModel? {
    if (path.isNullOrBlank()) return null
    val file = store?.mediaFile(path) ?: return null
    val text = runCatching { file.readText() }.getOrNull() ?: return null
    val dir = path.substringBeforeLast('/', "")
    fun resolve(rel: String) = if (dir.isBlank()) rel else "$dir/$rel"

    val vertices = ArrayList<Vec3>()
    val normals = ArrayList<Vec3>()
    val faces = ArrayList<ObjFace>()
    val materials = LinkedHashMap<String, Color>()
    var currentMaterial: String? = null

    fun objIndex(raw: Int, size: Int): Int = if (raw > 0) raw - 1 else size + raw

    for (rawLine in text.lineSequence()) {
        val line = rawLine.substringBefore('#').trim()
        if (line.isEmpty()) continue
        val parts = line.split(Regex("\\s+"))
        when (parts[0]) {
            "v" -> {
                if (parts.size >= 4) {
                    parts[1].toFloatOrNull()?.let { x ->
                        parts[2].toFloatOrNull()?.let { y ->
                            parts[3].toFloatOrNull()?.let { z -> vertices.add(Vec3(x, y, z)) }
                        }
                    }
                }
            }
            "vn" -> {
                if (parts.size >= 4) {
                    parts[1].toFloatOrNull()?.let { x ->
                        parts[2].toFloatOrNull()?.let { y ->
                            parts[3].toFloatOrNull()?.let { z -> normals.add(Vec3(x, y, z)) }
                        }
                    }
                }
            }
            "f" -> {
                if (parts.size >= 4) {
                    val vs = ArrayList<Int>()
                    val ns = ArrayList<Int>()
                    var valid = true
                    for (token in parts.drop(1)) {
                        val seg = token.split('/')
                        val vi = seg.getOrNull(0)?.toIntOrNull()
                        if (vi == null) { valid = false; break }
                        vs.add(objIndex(vi, vertices.size))
                        val ni = seg.getOrNull(2)?.toIntOrNull()
                        if (ni != null) ns.add(objIndex(ni, normals.size))
                    }
                    if (valid && vs.size >= 3) {
                        faces.add(ObjFace(vs.toIntArray(), if (ns.size == vs.size) ns.toIntArray() else null, currentMaterial))
                    }
                }
            }
            "usemtl" -> currentMaterial = parts.getOrNull(1)
            "mtllib" -> {
                for (mtlName in parts.drop(1)) {
                    val mtlFile = store.mediaFile(resolve(mtlName)) ?: continue
                    val mtlText = runCatching { mtlFile.readText() }.getOrNull() ?: continue
                    parseMtl(mtlText, materials)
                }
            }
        }
    }
    if (vertices.isEmpty() || faces.isEmpty()) return null
    return ObjModel(vertices, normals, faces, materials)
}

private fun parseMtl(text: String, out: MutableMap<String, Color>) {
    var name: String? = null
    var r = 0.7f; var g = 0.7f; var b = 0.7f; var alpha = 1f
    fun commit() {
        val n = name ?: return
        out[n] = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), alpha.coerceIn(0f, 1f))
    }
    for (rawLine in text.lineSequence()) {
        val line = rawLine.substringBefore('#').trim()
        if (line.isEmpty()) continue
        val parts = line.split(Regex("\\s+"))
        when (parts[0]) {
            "newmtl" -> { commit(); name = parts.getOrNull(1); r = 0.7f; g = 0.7f; b = 0.7f; alpha = 1f }
            "Kd" -> {
                r = parts.getOrNull(1)?.toFloatOrNull() ?: r
                g = parts.getOrNull(2)?.toFloatOrNull() ?: g
                b = parts.getOrNull(3)?.toFloatOrNull() ?: b
            }
            "d" -> alpha = parts.getOrNull(1)?.toFloatOrNull() ?: alpha
            "Tr" -> alpha = 1f - (parts.getOrNull(1)?.toFloatOrNull() ?: 0f)
        }
    }
    commit()
}

private fun vSub(a: Vec3, b: Vec3) = Vec3(a.x - b.x, a.y - b.y, a.z - b.z)
private fun vCross(a: Vec3, b: Vec3) = Vec3(
    a.y * b.z - a.z * b.y,
    a.z * b.x - a.x * b.z,
    a.x * b.y - a.y * b.x,
)
private fun vDot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z
private fun vLen(a: Vec3) = sqrt(vDot(a, a))
private fun vNorm(a: Vec3): Vec3 {
    val l = vLen(a)
    return if (l < 1e-6f) Vec3(0f, 1f, 0f) else Vec3(a.x / l, a.y / l, a.z / l)
}

/**
 * 正交等轴测投影绘制 OBJ 网格：绕 Y 轴按 90° 旋转、按面深度排序、平面着色。
 * 足够表达装配零件的真实网格与遮挡，不需要引入 Filament 这类重渲染器。
 */
fun DrawScope.drawObjModel(
    model: ObjModel,
    bounds: Rect,
    cs: ui.feice.mochi.theme.MochiColorScheme,
    rotationDegrees: Int,
    selected: Boolean,
) {
    if (model.vertices.isEmpty() || model.faces.isEmpty()) return

    var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
    var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
    for (p in model.vertices) {
        minX = min(minX, p.x); maxX = max(maxX, p.x)
        minY = min(minY, p.y); maxY = max(maxY, p.y)
        minZ = min(minZ, p.z); maxZ = max(maxZ, p.z)
    }
    val center = Vec3((minX + maxX) / 2f, (minY + maxY) / 2f, (minZ + maxZ) / 2f)
    val rad = ((rotationDegrees % 360) + 360) % 360
    val ang = Math.toRadians(rad.toDouble())
    val ca = cos(ang).toFloat(); val sa = sin(ang).toFloat()

    fun rotatePoint(p: Vec3): Vec3 {
        val x = p.x - center.x; val y = p.y - center.y; val z = p.z - center.z
        return Vec3(x * ca + z * sa, y, -x * sa + z * ca)
    }
    fun rotateVec(p: Vec3): Vec3 = Vec3(p.x * ca + p.z * sa, p.y, -p.x * sa + p.z * ca)
    fun project(p: Vec3): Offset = Offset((p.x - p.z) * 0.8660254f, (p.x + p.z) * 0.5f - p.y)

    val rotated = model.vertices.map { rotatePoint(it) }
    val projected = rotated.map { project(it) }
    var pMinX = Float.MAX_VALUE; var pMaxX = -Float.MAX_VALUE
    var pMinY = Float.MAX_VALUE; var pMaxY = -Float.MAX_VALUE
    for (q in projected) {
        pMinX = min(pMinX, q.x); pMaxX = max(pMaxX, q.x)
        pMinY = min(pMinY, q.y); pMaxY = max(pMaxY, q.y)
    }
    val rawW = max(pMaxX - pMinX, 1e-4f)
    val rawH = max(pMaxY - pMinY, 1e-4f)
    val fit = min(bounds.width / rawW, bounds.height / rawH)
    val offsetX = bounds.center.x - (pMinX + pMaxX) / 2f * fit
    val offsetY = bounds.center.y - (pMinY + pMaxY) / 2f * fit

    data class DrawFace(val pts: List<Offset>, val depth: Float, val color: Color, val outline: Color)
    val light = vNorm(Vec3(0.45f, 0.85f, 0.6f))
    val drawFaces = ArrayList<DrawFace>()
    for (face in model.faces) {
        val idx = face.vertices
        for (i in idx.indices) if (idx[i] !in model.vertices.indices) return
        val rotatedPts = idx.map { rotated[it] }
        val normal = if (face.normals != null && face.normals.all { it in model.normals.indices }) {
            vNorm(rotateVec(model.normals[face.normals.first()]))
        } else if (rotatedPts.size >= 3) {
            vNorm(vCross(vSub(rotatedPts[1], rotatedPts[0]), vSub(rotatedPts[2], rotatedPts[0])))
        } else Vec3(0f, 1f, 0f)
        val shade = 0.48f + 0.52f * abs(vDot(normal, light))
        val base = face.material?.let { model.materials[it] } ?: cs.primaryContainer
        val shaded = Color(
            red = (base.red * shade).coerceIn(0f, 1f),
            green = (base.green * shade).coerceIn(0f, 1f),
            blue = (base.blue * shade).coerceIn(0f, 1f),
            alpha = base.alpha,
        )
        val depthPts = rotatedPts
        val depth = depthPts.sumOf { (it.x + it.y + it.z).toDouble() }.toFloat() / depthPts.size
        val pts = idx.map { p ->
            val q = projected[p]
            Offset(q.x * fit + offsetX, q.y * fit + offsetY)
        }
        val outline = Color(
            red = (shaded.red * 0.55f).coerceIn(0f, 1f),
            green = (shaded.green * 0.55f).coerceIn(0f, 1f),
            blue = (shaded.blue * 0.55f).coerceIn(0f, 1f),
            alpha = 0.55f,
        )
        drawFaces.add(DrawFace(pts, depth, shaded, outline))
    }
    // 相机在 (1,1,1) 方向：和为小的是远面，先画
    for (face in drawFaces.sortedBy { it.depth }) {
        val path = Path().apply {
            moveTo(face.pts.first().x, face.pts.first().y)
            for (p in face.pts.drop(1)) lineTo(p.x, p.y)
            close()
        }
        drawPath(path, face.color)
        drawPath(path, face.outline, style = Stroke(max(0.8f, 1f)))
    }
    if (selected) {
        // 选中时沿外轮廓补一圈主题色，不只依赖材质颜色
        val top = bounds.topLeft
        drawRoundRect(
            color = cs.primary,
            topLeft = top + Offset(-2f, -2f), size = androidx.compose.ui.geometry.Size(bounds.width + 4f, bounds.height + 4f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
            style = Stroke(2.dp.toPx()),
        )
    }
}
