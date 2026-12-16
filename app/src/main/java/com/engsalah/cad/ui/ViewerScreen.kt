package com.engsalah.cad.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.engsalah.cad.model.Drawing
import com.engsalah.cad.model.Entity
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class ViewTransform {
    var scale by mutableStateOf(1f)
    var panX by mutableStateOf(0f)
    var panY by mutableStateOf(0f)

    fun worldToScreenX(wx: Float) = wx * scale + panX
    fun worldToScreenY(wy: Float) = -wy * scale + panY

    fun screenToWorldX(sx: Float) = (sx - panX) / scale
    fun screenToWorldY(sy: Float) = (panY - sy) / scale

    fun fitTo(bounds: FloatArray, canvasW: Float, canvasH: Float) {
        val (minX, minY, maxX, maxY) = bounds
        val w = max(maxX - minX, 0.001f)
        val h = max(maxY - minY, 0.001f)
        val s = min(canvasW / w, canvasH / h) * 0.85f
        scale = if (s.isFinite() && s > 0f) s else 1f
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        panX = canvasW / 2f - cx * scale
        panY = canvasH / 2f + cy * scale
    }

    fun zoomAround(centroid: Offset, zoomFactor: Float) {
        val worldX = screenToWorldX(centroid.x)
        val worldY = screenToWorldY(centroid.y)
        scale *= zoomFactor
        panX = centroid.x - worldX * scale
        panY = centroid.y + worldY * scale
    }
}

private operator fun FloatArray.component1() = this[0]
private operator fun FloatArray.component2() = this[1]
private operator fun FloatArray.component3() = this[2]
private operator fun FloatArray.component4() = this[3]

data class PickedPoint(val x: Double, val y: Double, val z: Double)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    drawing: Drawing?,
    fileName: String?,
    errorMessage: String?,
    onOpenFile: () -> Unit
) {
    val transform = remember { ViewTransform() }
    var fitted by remember { mutableStateOf(false) }
    var labelMode by remember { mutableStateOf(false) }
    var pickedPoint by remember { mutableStateOf<PickedPoint?>(null) }
    var showLayers by remember { mutableStateOf(false) }
    val layerVisibility = remember { mutableStateOf(mutableMapOf<String, Boolean>()) }

    androidx.compose.runtime.LaunchedEffect(drawing) {
        fitted = false
        pickedPoint = null
        if (drawing != null) {
            val map = mutableMapOf<String, Boolean>()
            drawing.layers.forEach { map[it.name] = true }
            layerVisibility.value = map
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(fileName ?: "EngSalahCAD", fontWeight = FontWeight.Bold) },
            actions = {
                if (drawing != null) {
                    IconButton(onClick = { showLayers = true }) {
                        Icon(Icons.Default.Layers, contentDescription = "الطبقات")
                    }
                }
                IconButton(onClick = onOpenFile) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "فتح ملف")
                }
            }
        )

        Box(modifier = Modifier.fillMaxSize()) {
            if (drawing == null) {
                EmptyState(errorMessage = errorMessage, onOpenFile = onOpenFile)
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF4F4F4))
                        .pointerInput(drawing, labelMode) {
                            if (labelMode) {
                                detectTapGestures { offset ->
                                    val wx = transform.screenToWorldX(offset.x)
                                    val wy = transform.screenToWorldY(offset.y)
                                    pickedPoint = PickedPoint(wx.toDouble(), wy.toDouble(), 0.0)
                                }
                            } else {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    transform.panX += pan.x
                                    transform.panY += pan.y
                                    if (zoom != 1f) {
                                        transform.zoomAround(centroid, zoom)
                                    }
                                }
                            }
                        }
                ) {
                    if (!fitted) {
                        transform.fitTo(drawing.bounds(), size.width, size.height)
                        fitted = true
                    }

                    val visibility = layerVisibility.value
                    for (entity in drawing.entities) {
                        if (visibility[entity.layer] == false) continue
                        val color = Color(entity.rgb)

                        when (entity) {
                            is Entity.Line -> {
                                drawLine(
                                    color = color,
                                    start = Offset(
                                        transform.worldToScreenX(entity.start.x.toFloat()),
                                        transform.worldToScreenY(entity.start.y.toFloat())
                                    ),
                                    end = Offset(
                                        transform.worldToScreenX(entity.end.x.toFloat()),
                                        transform.worldToScreenY(entity.end.y.toFloat())
                                    ),
                                    strokeWidth = 2f
                                )
                            }
                            is Entity.CircleEntity -> {
                                val r = entity.radius.toFloat() * transform.scale
                                drawCircle(
                                    color = color,
                                    radius = r,
                                    center = Offset(
                                        transform.worldToScreenX(entity.center.x.toFloat()),
                                        transform.worldToScreenY(entity.center.y.toFloat())
                                    ),
                                    style = Stroke(width = 2f)
                                )
                            }
                            is Entity.ArcEntity -> {
                                val r = entity.radius.toFloat() * transform.scale
                                val cxScreen = transform.worldToScreenX(entity.center.x.toFloat())
                                val cyScreen = transform.worldToScreenY(entity.center.y.toFloat())
                                val path = androidx.compose.ui.graphics.Path()
                                val steps = 48
                                // screen Y is flipped relative to world Y, so sweep the angle backwards.
                                val a1 = Math.toRadians(entity.startAngleDeg)
                                var a2 = Math.toRadians(entity.endAngleDeg)
                                if (a2 < a1) a2 += 2 * Math.PI
                                for (i in 0..steps) {
                                    val t = a1 + (a2 - a1) * i / steps
                                    val px = cxScreen + (r * cos(t)).toFloat()
                                    val py = cyScreen - (r * sin(t)).toFloat()
                                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                drawPath(path, color = color, style = Stroke(width = 2f))
                            }
                            is Entity.Polyline -> {
                                if (entity.points.size >= 2) {
                                    val path = androidx.compose.ui.graphics.Path()
                                    entity.points.forEachIndexed { idx, p ->
                                        val sx = transform.worldToScreenX(p.x.toFloat())
                                        val sy = transform.worldToScreenY(p.y.toFloat())
                                        if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                                    }
                                    if (entity.closed) path.close()
                                    drawPath(path, color = color, style = Stroke(width = 2f))
                                }
                            }
                            is Entity.TextEntity -> {
                                val sx = transform.worldToScreenX(entity.position.x.toFloat())
                                val sy = transform.worldToScreenY(entity.position.y.toFloat())
                                val textSizePx = max(entity.height.toFloat() * transform.scale, 8f)
                                drawContext.canvas.nativeCanvas.drawText(
                                    entity.value,
                                    sx,
                                    sy,
                                    android.graphics.Paint().apply {
                                        this.color = android.graphics.Color.argb(
                                            255,
                                            (entity.rgb shr 16) and 0xFF,
                                            (entity.rgb shr 8) and 0xFF,
                                            entity.rgb and 0xFF
                                        )
                                        this.textSize = textSizePx
                                        isAntiAlias = true
                                    }
                                )
                            }
                        }
                    }

                    pickedPoint?.let { pt ->
                        val sx = transform.worldToScreenX(pt.x.toFloat())
                        val sy = transform.worldToScreenY(pt.y.toFloat())
                        drawCircle(color = Color(0xFFE53935), radius = 7f, center = Offset(sx, sy))
                        drawCircle(
                            color = Color.White,
                            radius = 7f,
                            center = Offset(sx, sy),
                            style = Stroke(width = 2f)
                        )
                    }
                }

                // Toolbar: label tool toggle + fit-to-screen.
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = labelMode,
                        onClick = {
                            labelMode = !labelMode
                            if (!labelMode) pickedPoint = null
                        },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        label = { Text("نقطة XYZ") }
                    )
                    IconButton(
                        onClick = { fitted = false },
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.White, shape = androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(Icons.Default.ZoomOutMap, contentDescription = "ملائمة الشاشة")
                    }
                }

                pickedPoint?.let { pt ->
                    Card(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("X = %.3f".format(pt.x), fontWeight = FontWeight.Bold)
                                Text("Y = %.3f".format(pt.y), fontWeight = FontWeight.Bold)
                                Text("Z = %.3f".format(pt.z), fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            IconButton(onClick = { pickedPoint = null }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLayers && drawing != null) {
        ModalBottomSheet(onDismissRequest = { showLayers = false }) {
            LayersPanel(drawing = drawing, visibility = layerVisibility)
        }
    }
}

@Composable
private fun LayersPanel(
    drawing: Drawing,
    visibility: androidx.compose.runtime.MutableState<MutableMap<String, Boolean>>
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text("الطبقات (Layers)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn {
            items(drawing.layers) { layer ->
                val checked = visibility.value[layer.name] ?: true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            val map = visibility.value.toMutableMap()
                            map[layer.name] = isChecked
                            visibility.value = map
                        }
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(Color(layer.rgb))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(layer.name)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(errorMessage: String?, onOpenFile: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("EngSalahCAD", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Text("افتح ملف DWG أو DXF للبدء", fontSize = 14.sp)
        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(color = Color(0xFFFFEBEE)) {
                Text(
                    errorMessage,
                    color = Color(0xFFC62828),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onOpenFile) {
            Icon(Icons.Default.FolderOpen, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("فتح ملف")
        }
    }
}
