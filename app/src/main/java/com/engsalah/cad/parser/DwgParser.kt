package com.engsalah.cad.parser

import android.content.Context
import org.json.JSONObject
import java.io.File
import com.engsalah.cad.model.Drawing
import com.engsalah.cad.model.Entity
import com.engsalah.cad.model.EntityIds
import com.engsalah.cad.model.Layer
import com.engsalah.cad.model.Point3

class DwgParseException(message: String) : Exception(message)

/** 0x00RRGGBB -> opaque Compose/Android ARGB int (0xFFRRGGBB). */
private fun toArgb(packedRgb: Int): Int = (0xFF shl 24) or (packedRgb and 0x00FFFFFF)

class DwgParser(private val context: Context) {

    companion object {
        init {
            System.loadLibrary("engsalahcad_native")
        }
    }

    private external fun nativeParse(path: String, isDxf: Boolean): String

    fun parse(bytes: ByteArray, fileName: String): Drawing {
        val isDxf = fileName.lowercase().endsWith(".dxf")
        val tmpFile = File(context.cacheDir, "incoming_${System.currentTimeMillis()}.${if (isDxf) "dxf" else "dwg"}")
        tmpFile.writeBytes(bytes)

        val json = try {
            nativeParse(tmpFile.absolutePath, isDxf)
        } finally {
            tmpFile.delete()
        }

        val obj = JSONObject(json)
        if (obj.has("error")) {
            throw DwgParseException(obj.getString("error"))
        }

        val layers = mutableListOf<Layer>()
        val layersArr = obj.getJSONArray("layers")
        for (i in 0 until layersArr.length()) {
            val l = layersArr.getJSONObject(i)
            layers.add(Layer(name = l.getString("name"), rgb = toArgb(l.optInt("rgb", 0x202020))))
        }

        val entities = mutableListOf<Entity>()
        val entitiesArr = obj.getJSONArray("entities")
        for (i in 0 until entitiesArr.length()) {
            val e = entitiesArr.getJSONObject(i)
            val layer = e.getString("layer")
            val rgb = toArgb(e.optInt("rgb", 0x202020))
            when (e.getString("type")) {
                "LINE" -> entities.add(
                    Entity.Line(
                        id = EntityIds.next(),
                        layer = layer, rgb = rgb,
                        start = Point3(e.getDouble("x1"), e.getDouble("y1"), e.optDouble("z1", 0.0)),
                        end = Point3(e.getDouble("x2"), e.getDouble("y2"), e.optDouble("z2", 0.0))
                    )
                )
                "CIRCLE" -> entities.add(
                    Entity.CircleEntity(
                        id = EntityIds.next(),
                        layer = layer, rgb = rgb,
                        center = Point3(e.getDouble("cx"), e.getDouble("cy"), e.optDouble("cz", 0.0)),
                        radius = e.getDouble("r")
                    )
                )
                "ARC" -> entities.add(
                    Entity.ArcEntity(
                        id = EntityIds.next(),
                        layer = layer, rgb = rgb,
                        center = Point3(e.getDouble("cx"), e.getDouble("cy"), e.optDouble("cz", 0.0)),
                        radius = e.getDouble("r"),
                        startAngleDeg = e.getDouble("a1"),
                        endAngleDeg = e.getDouble("a2")
                    )
                )
                "LWPOLYLINE" -> {
                    val pointsArr = e.getJSONArray("points")
                    val elevation = e.optDouble("elevation", 0.0)
                    val points = mutableListOf<Point3>()
                    for (p in 0 until pointsArr.length()) {
                        val pt = pointsArr.getJSONArray(p)
                        points.add(Point3(pt.getDouble(0), pt.getDouble(1), elevation))
                    }
                    entities.add(
                        Entity.Polyline(
                            id = EntityIds.next(),
                            layer = layer, rgb = rgb,
                            points = points,
                            closed = e.optBoolean("closed", false)
                        )
                    )
                }
                "TEXT" -> entities.add(
                    Entity.TextEntity(
                        id = EntityIds.next(),
                        layer = layer, rgb = rgb,
                        position = Point3(e.getDouble("x"), e.getDouble("y"), e.optDouble("z", 0.0)),
                        height = e.getDouble("h"),
                        value = e.getString("text")
                    )
                )
            }
        }

        if (layers.isEmpty()) {
            layers.add(Layer(name = "0", rgb = toArgb(0x202020)))
        }

        return Drawing(layers = layers, entities = entities)
    }
}
