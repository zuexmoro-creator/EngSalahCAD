package com.engsalah.cad.model

data class Point3(val x: Double, val y: Double, val z: Double = 0.0)

data class Layer(
    val name: String,
    val rgb: Int,
    var visible: Boolean = true
)

sealed class Entity {
    abstract val layer: String
    abstract val rgb: Int

    data class Line(
        override val layer: String,
        override val rgb: Int,
        val start: Point3,
        val end: Point3
    ) : Entity()

    data class CircleEntity(
        override val layer: String,
        override val rgb: Int,
        val center: Point3,
        val radius: Double
    ) : Entity()

    data class ArcEntity(
        override val layer: String,
        override val rgb: Int,
        val center: Point3,
        val radius: Double,
        val startAngleDeg: Double,
        val endAngleDeg: Double
    ) : Entity()

    data class Polyline(
        override val layer: String,
        override val rgb: Int,
        val points: List<Point3>,
        val closed: Boolean
    ) : Entity()

    data class TextEntity(
        override val layer: String,
        override val rgb: Int,
        val position: Point3,
        val height: Double,
        val value: String
    ) : Entity()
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
