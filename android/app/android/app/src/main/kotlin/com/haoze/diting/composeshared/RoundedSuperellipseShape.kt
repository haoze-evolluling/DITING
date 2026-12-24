package com.haoze.diting.composeshared

import android.graphics.Path as AndroidPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 圆角超椭圆（squircle）形状，与 Flutter 侧 `RoundedSuperellipseBorder` 的几何完全一致。
 *
 * 几何算法逐行移植自 Flutter 引擎
 * `impeller/geometry/round_superellipse_param.cc`：每个角由两段有理二次曲线（conic）与一段圆弧
 * 组成，圆弧与超椭圆段在 J 点相切。conic 段按 Skia 的方式自适应细分为二次贝塞尔曲线
 * （`Path.conicTo` 需要 API 34，而本项目 minSdk 为 28），误差上限 0.01px。
 */
class RoundedSuperellipseShape(
    private val topStartRadius: Float = 0f,
    private val topEndRadius: Float = 0f,
    private val bottomEndRadius: Float = 0f,
    private val bottomStartRadius: Float = 0f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect.Zero)
        }
        val path = buildRoundedSuperellipsePath(
            width = size.width.toDouble(),
            height = size.height.toDouble(),
            topLeft = topStartRadius.toDouble(),
            topRight = topEndRadius.toDouble(),
            bottomRight = bottomEndRadius.toDouble(),
            bottomLeft = bottomStartRadius.toDouble(),
        )
        return Outline.Generic(path)
    }
}

private class Pt(val x: Double, val y: Double) {
    operator fun plus(other: Pt) = Pt(x + other.x, y + other.y)
    operator fun minus(other: Pt) = Pt(x - other.x, y - other.y)
    operator fun times(other: Pt) = Pt(x * other.x, y * other.y)
    operator fun div(other: Pt) = Pt(x / other.x, y / other.y)
    operator fun times(scale: Double) = Pt(x * scale, y * scale)
    fun length() = hypot(x, y)
    fun normalized(): Pt {
        val length = length()
        return if (length == 0.0) Pt(0.0, 0.0) else Pt(x / length, y / length)
    }

    fun rotate(angle: Double): Pt {
        val cosA = cos(angle)
        val sinA = sin(angle)
        return Pt(x * cosA - y * sinA, x * sinA + y * cosA)
    }

    fun dot(other: Pt) = x * other.x + y * other.y
    fun cross(other: Pt) = x * other.y - y * other.x
    fun angleTo(other: Pt) = atan2(cross(other), dot(other))
}

private class Octant(
    val offset: Pt,
    val seA: Double,
    val seN: Double,
    val circleStart: Pt,
    val circleCenter: Pt,
    val circleMaxAngle: Double,
    val circleRadius: Double,
)

private class Quadrant(
    val offset: Pt,
    val signedScale: Pt,
    val top: Octant,
    val right: Octant,
)

private class ConicParam(
    val p1: Pt,
    val control: Pt,
    val p2: Pt,
    val weight: Double,
)

private class SuperellipseParam(
    val topRight: Quadrant,
    val bottomRight: Quadrant,
    val bottomLeft: Quadrant,
    val topLeft: Quadrant,
    val allCornersSame: Boolean,
)

private const val GAP_FACTOR = 0.29289321881
private const val CLOSE_ENOUGH = 1e-3
private const val MIN_RATIO = 2.0
private const val FIRST_STEP_INVERSE = 10.0
private const val FIRST_MAX_RATIO = 2.5
private const val FIRST_NUM_RECORDS = 6
private const val SECOND_STEP_INVERSE = 2.0
private const val SECOND_MAX_RATIO = 5.0
private const val THIRD_N_SLOPE = 1.559599389
private const val THIRD_KXJ_SLOPE = 0.522807185

private val PRECOMPUTED_NA_ND_XJ = arrayOf(
    doubleArrayOf(2.00000000, 1.13276676),
    doubleArrayOf(2.18349805, 1.20311921),
    doubleArrayOf(2.33888662, 1.28698796),
    doubleArrayOf(2.48660575, 1.36351941),
    doubleArrayOf(2.62226596, 1.44717976),
    doubleArrayOf(2.75148990, 1.53385819),
    doubleArrayOf(3.36298265, 1.98288283),
    doubleArrayOf(4.08649929, 2.23811846),
    doubleArrayOf(4.85481134, 2.47563463),
    doubleArrayOf(5.62945551, 2.72948597),
    doubleArrayOf(6.43023796, 2.98020421),
)

private val PRECOMPUTED_BEZIER_FACTORS = arrayOf(
    doubleArrayOf(0.7078, 8.3194),
    doubleArrayOf(0.7895, 2.4523),
    doubleArrayOf(0.8379, 1.8528),
    doubleArrayOf(0.8701, 1.6891),
    doubleArrayOf(0.8932, 1.5806),
    doubleArrayOf(0.9107, 1.5043),
    doubleArrayOf(0.9244, 1.4470),
    doubleArrayOf(0.9355, 1.4037),
    doubleArrayOf(0.9448, 1.3701),
    doubleArrayOf(0.9526, 1.3431),
    doubleArrayOf(0.9594, 1.3212),
    doubleArrayOf(0.9653, 1.3032),
    doubleArrayOf(0.9705, 1.2880),
)

private fun computeNAndXj(ratio: Double): DoubleArray {
    val records = PRECOMPUTED_NA_ND_XJ
    if (ratio > SECOND_MAX_RATIO) {
        val n = THIRD_N_SLOPE * (ratio - SECOND_MAX_RATIO) + records.last()[0]
        val k = THIRD_KXJ_SLOPE * (ratio - SECOND_MAX_RATIO) + records.last()[1]
        return doubleArrayOf(n, 1.0 - 1.0 / k)
    }
    val clamped = ratio.coerceIn(MIN_RATIO, SECOND_MAX_RATIO)
    val steps = if (clamped < FIRST_MAX_RATIO) {
        (clamped - MIN_RATIO) * FIRST_STEP_INVERSE
    } else {
        (clamped - FIRST_MAX_RATIO) * SECOND_STEP_INVERSE + FIRST_NUM_RECORDS - 1
    }
    val left = floor(steps).toInt().coerceIn(0, records.size - 2)
    val frac = steps - left
    val n = (1 - frac) * records[left][0] + frac * records[left + 1][0]
    val k = (1 - frac) * records[left][1] + frac * records[left + 1][1]
    return doubleArrayOf(n, 1.0 - 1.0 / k)
}

private fun findCircleCenter(a: Pt, b: Pt, r: Double): Pt {
    val aToB = b - a
    val m = (a + b) * 0.5
    val cToM = Pt(-aToB.y, aToB.x)
    val distanceAm = aToB.length() / 2
    val distanceCm = sqrt(maxOf(0.0, r * r - distanceAm * distanceAm))
    return m - cToM.normalized() * distanceCm
}

private fun computeOctant(center: Pt, a: Double, radius: Double): Octant {
    if (radius <= CLOSE_ENOUGH) {
        return Octant(
            offset = center,
            seA = a,
            seN = 0.0,
            circleStart = Pt(a, a),
            circleCenter = Pt(0.0, 0.0),
            circleMaxAngle = 0.0,
            circleRadius = 0.0,
        )
    }
    val ratio = a * 2 / radius
    val g = GAP_FACTOR * radius
    val precomputed = computeNAndXj(ratio)
    val n = precomputed[0]
    val xJ = precomputed[1] * a
    val yJ = (1.0 - precomputed[1].pow(n)).pow(1.0 / n) * a
    val tanPhiJ = (xJ / yJ).pow(n - 1)
    val d = (xJ - tanPhiJ * yJ) / (1 - tanPhiJ)
    val r = (a - d - g) * sqrt(2.0)

    val pointM = Pt(a - g, a - g)
    val pointJ = Pt(xJ, yJ)
    val circleCenter = if (radius == 0.0) pointM else findCircleCenter(pointJ, pointM, r)
    val circleMaxAngle = if (radius == 0.0) {
        0.0
    } else {
        (pointM - circleCenter).angleTo(pointJ - circleCenter)
    }

    return Octant(
        offset = center,
        seA = a,
        seN = n,
        circleStart = pointJ,
        circleCenter = circleCenter,
        circleMaxAngle = circleMaxAngle,
        circleRadius = r,
    )
}

private fun computeQuadrant(
    center: Pt,
    corner: Pt,
    radiusX: Double,
    radiusY: Double,
    sign: Pt,
): Quadrant {
    val cornerVector = corner - center
    val radii = Pt(
        min(abs(radiusX), abs(cornerVector.x)),
        min(abs(radiusY), abs(cornerVector.y)),
    )
    val normRadius = min(radii.x, radii.y)
    val forwardScale = if (normRadius == 0.0) {
        Pt(1.0, 1.0)
    } else {
        Pt(radii.x / normRadius, radii.y / normRadius)
    }
    val normHalfSize = Pt(abs(cornerVector.x) / forwardScale.x, abs(cornerVector.y) / forwardScale.y)
    val rawScale = Pt(cornerVector.x / normHalfSize.x, cornerVector.y / normHalfSize.y)
    val signedScale = Pt(
        if (rawScale.x.isNaN()) sign.x else rawScale.x,
        if (rawScale.y.isNaN()) sign.y else rawScale.y,
    )
    val c = normHalfSize.x - normHalfSize.y
    return Quadrant(
        offset = center,
        signedScale = signedScale,
        top = computeOctant(Pt(0.0, -c), normHalfSize.x, normRadius),
        right = computeOctant(Pt(c, 0.0), normHalfSize.y, normRadius),
    )
}

private fun split(left: Double, right: Double, ratioLeft: Double, ratioRight: Double): Double {
    if (ratioLeft == 0.0 && ratioRight == 0.0) {
        return (left + right) / 2
    }
    return (left * ratioRight + right * ratioLeft) / (ratioLeft + ratioRight)
}

private fun superellipseBezierFactors(
    n: Double,
    xJOverA: Double,
    yJOverA: Double,
): Triple<Double, Double, Double> {
    val table = PRECOMPUTED_BEZIER_FACTORS
    val minN = 2.0
    val maxN = minN + (table.size - 1)
    val clampedN = if (n >= maxN) maxN else n

    val steps = ((clampedN - minN) / 1.0).coerceIn(0.0, (table.size - 1).toDouble())
    val left = floor(steps).toInt().coerceIn(0, table.size - 2)
    val frac = steps - left

    // 与引擎实现保持一致：仅插值的第二项参与归一化因子相乘。
    val weight1 = (1 - frac) * table[left][0] + frac * table[left + 1][0] * sqrt(clampedN)
    val weight2 = (1 - frac) * table[left][1] + frac * table[left + 1][1] * xJOverA

    val yHProportion = sqrt(clampedN)
    val yHOverA = (1.0 * yHProportion + yJOverA) / (yHProportion + 1.0)
    return Triple(weight1, weight2, yHOverA)
}

private fun intersection(p1: Pt, k1: Double, p2: Pt, k2: Double): Pt {
    if (abs(k1 - k2) < CLOSE_ENOUGH) {
        return (p1 + p2) * 0.5
    }
    val x = (k1 * p1.x - k2 * p2.x + p2.y - p1.y) / (k1 - k2)
    val y = k1 * (x - p1.x) + p1.y
    return Pt(x, y)
}

private fun superellipseArcPoints(param: Octant): Pair<ConicParam, ConicParam> {
    val a = Pt(0.0, param.seA)
    val j = param.circleStart
    val factors = superellipseBezierFactors(
        param.seN,
        j.x / param.seA,
        j.y / param.seA,
    )
    val weight1 = factors.first
    val weight2 = factors.second
    val yHOverA = factors.third

    val h = Pt(
        (1.0 - yHOverA.pow(param.seN)).pow(1.0 / param.seN) * param.seA,
        yHOverA * param.seA,
    )

    val kA = 0.0
    val kJ = -(j.x / j.y).pow(param.seN - 1.0)
    val kH = -(h.x / h.y).pow(param.seN - 1.0)

    return ConicParam(
        p1 = a,
        control = intersection(a, kA, h, kH),
        p2 = h,
        weight = weight1,
    ) to ConicParam(
        p1 = h,
        control = intersection(h, kH, j, kJ),
        p2 = j,
        weight = weight2,
    )
}

private fun circularArcPoints(param: Octant): List<Pt> {
    val startVector = param.circleStart - param.circleCenter
    val endVector = startVector.rotate(-param.circleMaxAngle)
    val circleEnd = param.circleCenter + endVector
    val startTangent = Pt(startVector.y, -startVector.x).normalized()
    val endTangent = Pt(-endVector.y, endVector.x).normalized()
    val bezierFactor = tan(param.circleMaxAngle / 4) * 4 / 3
    val radius = startVector.length()
    return listOf(
        param.circleStart,
        param.circleStart + startTangent * (bezierFactor * radius),
        circleEnd + endTangent * (bezierFactor * radius),
        circleEnd,
    )
}

private class SuperellipsePathBuilder(private val path: AndroidPath) {
    private var cursor = Pt(0.0, 0.0)

    fun moveTo(point: Pt) {
        path.moveTo(point.x.toFloat(), point.y.toFloat())
        cursor = point
    }

    fun lineTo(point: Pt) {
        path.lineTo(point.x.toFloat(), point.y.toFloat())
        cursor = point
    }

    private fun cubicTo(control1: Pt, control2: Pt, end: Pt) {
        path.cubicTo(
            control1.x.toFloat(), control1.y.toFloat(),
            control2.x.toFloat(), control2.y.toFloat(),
            end.x.toFloat(), end.y.toFloat(),
        )
        cursor = end
    }

    /**
     * 有理二次曲线（conic）。`android.graphics.Path.conicTo` 需要 API 34，
     * 这里按 Skia 的做法把 conic 自适应细分为若干二次贝塞尔曲线。
     */
    private fun conicTo(control: Pt, end: Pt, weight: Double) {
        emitConic(
            HPoint(cursor.x, cursor.y, 1.0),
            HPoint(control.x * weight, control.y * weight, weight),
            HPoint(end.x, end.y, 1.0),
            depth = 0,
        )
        cursor = end
    }

    private fun emitConic(p0: HPoint, p1: HPoint, p2: HPoint, depth: Int) {
        val start = p0.point()
        val end = p2.point()
        val mid = HPoint(
            p0.x + 2 * p1.x + p2.x,
            p0.y + 2 * p1.y + p2.y,
            p0.w + 2 * p1.w + p2.w,
        ).point()
        val control = Pt(
            2 * mid.x - (start.x + end.x) / 2,
            2 * mid.y - (start.y + end.y) / 2,
        )
        if (depth >= MAX_CONIC_DEPTH || conicIsFlat(p0, p1, p2, start, control, end)) {
            path.quadTo(
                control.x.toFloat(), control.y.toFloat(),
                end.x.toFloat(), end.y.toFloat(),
            )
            return
        }
        val p01 = HPoint((p0.x + p1.x) / 2, (p0.y + p1.y) / 2, (p0.w + p1.w) / 2)
        val p12 = HPoint((p1.x + p2.x) / 2, (p1.y + p2.y) / 2, (p1.w + p2.w) / 2)
        val p012 = HPoint((p01.x + p12.x) / 2, (p01.y + p12.y) / 2, (p01.w + p12.w) / 2)
        emitConic(p0, p01, p012, depth + 1)
        emitConic(p012, p12, p2, depth + 1)
    }

    private fun conicIsFlat(
        p0: HPoint,
        p1: HPoint,
        p2: HPoint,
        start: Pt,
        control: Pt,
        end: Pt,
    ): Boolean {
        // 取 t = 0.25 处的偏差作为误差估计。
        val t = 0.25
        val mt = 1 - t
        val conicW = mt * mt * p0.w + 2 * mt * t * p1.w + t * t * p2.w
        val conicPoint = Pt(
            (mt * mt * p0.x + 2 * mt * t * p1.x + t * t * p2.x) / conicW,
            (mt * mt * p0.y + 2 * mt * t * p1.y + t * t * p2.y) / conicW,
        )
        val quadPoint = Pt(
            mt * mt * start.x + 2 * mt * t * control.x + t * t * end.x,
            mt * mt * start.y + 2 * mt * t * control.y + t * t * end.y,
        )
        return (conicPoint - quadPoint).length() <= CONIC_TOLERANCE
    }

    private fun map(
        point: Pt,
        octant: Octant,
        quadrant: Quadrant,
        scaleSign: Pt,
        flip: Boolean,
    ): Pt {
        val flipped = if (flip) Pt(point.y, point.x) else point
        val local = flipped + octant.offset
        val sx = quadrant.signedScale.x * scaleSign.x
        val sy = quadrant.signedScale.y * scaleSign.y
        return Pt(
            quadrant.offset.x + local.x * sx,
            quadrant.offset.y + local.y * sy,
        )
    }

    private fun addOctant(
        param: Octant,
        quadrant: Quadrant,
        reverse: Boolean,
        flip: Boolean,
        scaleSign: Pt,
    ) {
        val circlePoints = circularArcPoints(param)
        val conics = superellipseArcPoints(param)
        fun tx(point: Pt) = map(point, param, quadrant, scaleSign, flip)
        if (!reverse) {
            val c0 = conics.first
            conicTo(tx(c0.control), tx(c0.p2), c0.weight)
            val c1 = conics.second
            conicTo(tx(c1.control), tx(c1.p2), c1.weight)
            cubicTo(tx(circlePoints[1]), tx(circlePoints[2]), tx(circlePoints[3]))
        } else {
            cubicTo(tx(circlePoints[2]), tx(circlePoints[1]), tx(circlePoints[0]))
            val c1 = conics.second
            conicTo(tx(c1.control), tx(c1.p1), c1.weight)
            val c0 = conics.first
            conicTo(tx(c0.control), tx(c0.p1), c0.weight)
        }
    }

    fun addQuadrant(
        quadrant: Quadrant,
        reverse: Boolean,
        scaleSign: Pt = Pt(1.0, 1.0),
    ) {
        val top = quadrant.top
        val right = quadrant.right
        if (top.seN < 2 || right.seN < 2) {
            fun tx(point: Pt): Pt {
                val sx = quadrant.signedScale.x * scaleSign.x
                val sy = quadrant.signedScale.y * scaleSign.y
                return Pt(
                    quadrant.offset.x + point.x * sx,
                    quadrant.offset.y + point.y * sy,
                )
            }
            lineTo(tx(top.offset + Pt(top.seA, top.seA)))
            val second = if (!reverse) {
                tx(right.offset + Pt(right.seA, 0.0))
            } else {
                tx(top.offset + Pt(0.0, top.seA))
            }
            lineTo(second)
            return
        }
        if (!reverse) {
            addOctant(top, quadrant, reverse = false, flip = false, scaleSign = scaleSign)
            addOctant(right, quadrant, reverse = true, flip = true, scaleSign = scaleSign)
        } else {
            addOctant(right, quadrant, reverse = false, flip = true, scaleSign = scaleSign)
            addOctant(top, quadrant, reverse = true, flip = false, scaleSign = scaleSign)
        }
    }
}

private class HPoint(val x: Double, val y: Double, val w: Double) {
    fun point(): Pt = Pt(x / w, y / w)
}

private const val CONIC_TOLERANCE = 0.01
private const val MAX_CONIC_DEPTH = 5

private fun buildSuperellipseParam(
    width: Double,
    height: Double,
    topLeft: Double,
    topRight: Double,
    bottomRight: Double,
    bottomLeft: Double,
): SuperellipseParam {
    // 对应 RoundingRadii::Scaled：任何一侧相邻半径之和超过边长时整体等比缩小。
    var tl = if (topLeft <= 0.0 || topLeft.isNaN()) 0.0 else topLeft
    var tr = if (topRight <= 0.0 || topRight.isNaN()) 0.0 else topRight
    var br = if (bottomRight <= 0.0 || bottomRight.isNaN()) 0.0 else bottomRight
    var bl = if (bottomLeft <= 0.0 || bottomLeft.isNaN()) 0.0 else bottomLeft
    var scale = 1.0
    fun adjust(a: Double, b: Double, dimension: Double) {
        if (a + b > dimension) {
            scale = min(scale, dimension / (a + b))
        }
    }
    adjust(tl, tr, width)
    adjust(bl, br, width)
    adjust(tl, bl, height)
    adjust(tr, br, height)
    if (scale < 1.0) {
        tl *= scale
        tr *= scale
        br *= scale
        bl *= scale
    }

    if (tl == tr && tr == br && br == bl && tl > 0.0) {
        return SuperellipseParam(
            topRight = computeQuadrant(
                Pt(width / 2, height / 2),
                Pt(width, 0.0),
                tr,
                tr,
                Pt(-1.0, 1.0),
            ),
            bottomRight = Quadrant(Pt(0.0, 0.0), Pt(1.0, 1.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0)),
            bottomLeft = Quadrant(Pt(0.0, 0.0), Pt(1.0, 1.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0)),
            topLeft = Quadrant(Pt(0.0, 0.0), Pt(1.0, 1.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0), computeOctant(Pt(0.0, 0.0), 0.0, 0.0)),
            allCornersSame = true,
        )
    }

    val topSplit = split(0.0, width, tl, tr)
    val rightSplit = split(0.0, height, tr, br)
    val bottomSplit = split(0.0, width, bl, br)
    val leftSplit = split(0.0, height, tl, bl)

    return SuperellipseParam(
        topRight = computeQuadrant(Pt(topSplit, rightSplit), Pt(width, 0.0), tr, tr, Pt(1.0, -1.0)),
        bottomRight = computeQuadrant(Pt(bottomSplit, rightSplit), Pt(width, height), br, br, Pt(1.0, 1.0)),
        bottomLeft = computeQuadrant(Pt(bottomSplit, leftSplit), Pt(0.0, height), bl, bl, Pt(-1.0, 1.0)),
        topLeft = computeQuadrant(Pt(topSplit, leftSplit), Pt(0.0, 0.0), tl, tl, Pt(-1.0, -1.0)),
        allCornersSame = false,
    )
}

/** 供其它组件（如复选框）复用同一套圆角超椭圆几何。 */
internal fun roundedSuperellipsePath(
    width: Float,
    height: Float,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float,
): androidx.compose.ui.graphics.Path = buildRoundedSuperellipsePath(
    width = width.toDouble(),
    height = height.toDouble(),
    topLeft = topLeft.toDouble(),
    topRight = topRight.toDouble(),
    bottomRight = bottomRight.toDouble(),
    bottomLeft = bottomLeft.toDouble(),
)

private fun buildRoundedSuperellipsePath(
    width: Double,
    height: Double,
    topLeft: Double,
    topRight: Double,
    bottomRight: Double,
    bottomLeft: Double,
): androidx.compose.ui.graphics.Path {
    val path = AndroidPath()
    if (topLeft <= 0.0 && topRight <= 0.0 && bottomRight <= 0.0 && bottomLeft <= 0.0) {
        path.addRect(0f, 0f, width.toFloat(), height.toFloat(), AndroidPath.Direction.CW)
        return path.asComposePath()
    }
    val param = buildSuperellipseParam(width, height, topLeft, topRight, bottomRight, bottomLeft)
    val builder = SuperellipsePathBuilder(path)
    val start = param.topRight.offset +
        param.topRight.signedScale * (param.topRight.top.offset + Pt(0.0, param.topRight.top.seA))
    builder.moveTo(start)
    if (param.allCornersSame) {
        builder.addQuadrant(param.topRight, reverse = false, scaleSign = Pt(1.0, 1.0))
        builder.addQuadrant(param.topRight, reverse = true, scaleSign = Pt(1.0, -1.0))
        builder.addQuadrant(param.topRight, reverse = false, scaleSign = Pt(-1.0, -1.0))
        builder.addQuadrant(param.topRight, reverse = true, scaleSign = Pt(-1.0, 1.0))
    } else {
        builder.addQuadrant(param.topRight, reverse = false)
        builder.addQuadrant(param.bottomRight, reverse = true)
        builder.addQuadrant(param.bottomLeft, reverse = false)
        builder.addQuadrant(param.topLeft, reverse = true)
    }
    builder.lineTo(start)
    path.close()
    return path.asComposePath()
}
