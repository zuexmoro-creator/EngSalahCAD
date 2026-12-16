package com.engsalah.cad.model

import java.util.concurrent.atomic.AtomicLong

data class Point3(val x: Double, val y: Double, val z: Double = 0.0)

data class Layer(
    val name: String,
    val rgb: Int,
    var visible: Boolean = true
)

object EntityIds {
    private val counter = AtomicLong(1)
    fun next(): Long = counter.getAndIncrement()
}

sealed class Entity {
    abstract val id: Long
    abstract val layer: String
    abstract val rgb: Int

    data class Line(
        override val id: Long,
        override val layer: String,
        override val rgb: Int,
        val start: Point3,
        val end: Point3
    ) : Entity()

    data class CircleEntity(
        override val id: Long,
        override val layer: String,
        override val rgb: Int,
        val center: Point3,
        val radius: Double
    ) : Entity()

    data class ArcEntity(
        override val id: Long,
        override val layer: String,
        override val rgb: Int,
        val center: Point3,
        val radius: Double,
        val startAngleDeg: Double,
        val endAngleDeg: Double
    ) : Entity()

    data class Polyline(
        override val id: Long,
        override val layer: String,
        override val rgb: Int,
        val points: List<Point3>,
        val closed: Boolean
    ) : Entity()

    data class TextEntity(
        override val id: Long,
        override val layer: String,
        override val rgb: Int,
        val position: Point3,
        val height: Double,
        val value: String
    ) : Entity()
}

/** Returns a copy of this entity translated by (dx, dy) in world units. */
fun Entity.translated(dx: Double, dy: Double): Entity = when (this) {
    is Entity.Line -> copy(
        start = Point3(start.x + dx, start.y + dy, start.z),
        end = Point3(end.x + dx, end.y + dy, end.z)
    )
    is Entity.CircleEntity -> copy(center = Point3(center.x + dx, center.y + dy, center.z))
    is Entity.ArcEntity -> copy(center = Point3(center.x + dx, center.y + dy, center.z))
    is Entity.Polyline -> copy(points = points.map { Point3(it.x + dx, it.y + dy, it.z) })
    is Entity.TextEntity -> copy(position = Point3(position.x + dx, position.y + dy, position.z))
}

data class Drawing(
    val layers: List<Layer>,
    val entities: List<Entity>
) {
    fun bounds(): FloatArray {
        var minX = Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE

        fun feed(p: Point3) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }

        for (e in entities) {
            when (e) {
                is Entity.Line -> { feed(e.start); feed(e.end) }
                is Entity.CircleEntity -> {
                    feed(Point3(e.center.x - e.radius, e.center.y - e.radius))
                    feed(Point3(e.center.x + e.radius, e.center.y + e.radius))
                }
                is Entity.ArcEntity -> {
                    feed(Point3(e.center.x - e.radius, e.center.y - e.radius))
                    feed(Point3(e.center.x + e.radius, e.center.y + e.radius))
                }
                is Entity.Polyline -> e.points.forEach { feed(it) }
                is Entity.TextEntity -> feed(e.position)
            }
        }
        if (minX == Double.MAX_VALUE) {
            return floatArrayOf(0f, 0f, 1f, 1f)
        }
        return floatArrayOf(minX.toFloat(), minY.toFloat(), maxX.toFloat(), maxY.toFloat())
    }
}

/** Snap candidate points (vertices) carried by an entity, for endpoint/center snapping. */
fun Entity.snapPoints(): List<Point3> = when (this) {
    is Entity.Line -> listOf(start, end)
    is Entity.CircleEntity -> listOf(center)
    is Entity.ArcEntity -> listOf(center)
    is Entity.Polyline -> points
    is Entity.TextEntity -> listOf(position)
}

/** Shortest distance, in world units, from [p] to this entity's geometry (2D, ignores Z). */
fun Entity.distanceTo(p: Point3): Double {
    fun distPointToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-12) return Math.hypot(px - ax, py - ay)
        var t = ((px - ax) * dx + (py - ay) * dy) / lenSq
        t = t.coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return Math.hypot(px - cx, py - cy)
    }

    return when (this) {
        is Entity.Line -> distPointToSegment(p.x, p.y, start.x, start.y, end.x, end.y)
        is Entity.CircleEntity -> Math.abs(Math.hypot(p.x - center.x, p.y - center.y) - radius)
        is Entity.ArcEntity -> {
            val dist = Math.hypot(p.x - center.x, p.y - center.y)
            var angle = Math.toDegrees(Math.atan2(p.y - center.y, p.x - center.x))
            if (angle < 0) angle += 360.0
            var a1 = startAngleDeg % 360.0
            if (a1 < 0) a1 += 360.0
            var a2 = endAngleDeg % 360.0
            if (a2 < 0) a2 += 360.0
            if (a2 < a1) a2 += 360.0
            var a = angle
            if (a < a1) a += 360.0
            val inRange = a in a1..a2
            if (inRange) Math.abs(dist - radius)
            else {
                val startPt = Point3(center.x + radius * Math.cos(Math.toRadians(startAngleDeg)), center.y + radius * Math.sin(Math.toRadians(startAngleDeg)))
                val endPt = Point3(center.x + radius * Math.cos(Math.toRadians(endAngleDeg)), center.y + radius * Math.sin(Math.toRadians(endAngleDeg)))
                Math.min(Math.hypot(p.x - startPt.x, p.y - startPt.y), Math.hypot(p.x - endPt.x, p.y - endPt.y))
            }
        }
        is Entity.Polyline -> {
            if (points.size < 2) {
                points.firstOrNull()?.let { Math.hypot(p.x - it.x, p.y - it.y) } ?: Double.MAX_VALUE
            } else {
                var min = Double.MAX_VALUE
                for (i in 0 until points.size - 1) {
                    val d = distPointToSegment(p.x, p.y, points[i].x, points[i].y, points[i + 1].x, points[i + 1].y)
                    if (d < min) min = d
                }
                if (closed && points.size > 2) {
                    val d = distPointToSegment(p.x, p.y, points.last().x, points.last().y, points.first().x, points.first().y)
                    if (d < min) min = d
                }
                min
            }
        }
        is Entity.TextEntity -> Math.hypot(p.x - position.x, p.y - position.y)
    }
}
