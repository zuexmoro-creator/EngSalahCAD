package com.engsalah.cad.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.engsalah.cad.model.Drawing
import com.engsalah.cad.model.Entity
import com.engsalah.cad.model.Layer
import com.engsalah.cad.model.distanceTo
import com.engsalah.cad.model.snapPoints
import com.engsalah.cad.model.translated

/**
 * Holds the entity list being edited, with snapshot-based undo/redo.
 * Everything that mutates [entities] goes through [applyChange] so it is undoable.
 */
class EditableDrawingState {
    var entities by mutableStateOf<List<Entity>>(emptyList())
        private set
    var layers by mutableStateOf<List<Layer>>(emptyList())
        private set

    private val undoStack = ArrayDeque<List<Entity>>()
    private val redoStack = ArrayDeque<List<Entity>>()

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    fun load(drawing: Drawing) {
        entities = drawing.entities
        layers = drawing.layers
        undoStack.clear()
        redoStack.clear()
        canUndo = false
        canRedo = false
    }

    fun clearForNewDrawing() {
        entities = emptyList()
        layers = listOf(Layer(name = "0", rgb = 0xFF202020.toInt()))
        undoStack.clear()
        redoStack.clear()
        canUndo = false
        canRedo = false
    }

    private fun applyChange(newEntities: List<Entity>) {
        undoStack.addLast(entities)
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
        entities = newEntities
        canUndo = true
        canRedo = false
    }

    fun addEntity(entity: Entity) {
        ensureLayer(entity.layer, entity.rgb)
        applyChange(entities + entity)
    }

    fun deleteEntity(id: Long) {
        applyChange(entities.filter { it.id != id })
    }

    fun moveEntity(id: Long, dx: Double, dy: Double) {
        applyChange(entities.map { if (it.id == id) it.translated(dx, dy) else it })
    }

    /** Commits an in-progress drag: call once at drag start to snapshot, then mutate live via [previewMove]. */
    fun beginDrag() {
        undoStack.addLast(entities)
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
        canUndo = true
        canRedo = false
    }

    /** Live-updates an entity's position during a drag without pushing extra undo snapshots. */
    fun previewMove(id: Long, dx: Double, dy: Double) {
        entities = entities.map { if (it.id == id) it.translated(dx, dy) else it }
    }

    private fun ensureLayer(name: String, rgb: Int) {
        if (layers.none { it.name == name }) {
            layers = layers + Layer(name = name, rgb = rgb)
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(entities)
        entities = undoStack.removeLast()
        canUndo = undoStack.isNotEmpty()
        canRedo = true
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(entities)
        entities = redoStack.removeLast()
        canRedo = redoStack.isNotEmpty()
        canUndo = true
    }

    fun toDrawing(): Drawing = Drawing(layers = layers, entities = entities)

    /** Nearest entity to [p] within [toleranceWorld], or null. */
    fun hitTest(p: com.engsalah.cad.model.Point3, toleranceWorld: Double, visibleLayers: Set<String>): Entity? {
        var best: Entity? = null
        var bestDist = toleranceWorld
        for (e in entities) {
            if (e.layer !in visibleLayers) continue
            val d = e.distanceTo(p)
            if (d <= bestDist) {
                bestDist = d
                best = e
            }
        }
        return best
    }

    /** Nearest existing vertex to [p] within [toleranceWorld], for snapping while drawing. */
    fun snapCandidate(p: com.engsalah.cad.model.Point3, toleranceWorld: Double): com.engsalah.cad.model.Point3? {
        var best: com.engsalah.cad.model.Point3? = null
        var bestDist = toleranceWorld
        for (e in entities) {
            for (sp in e.snapPoints()) {
                val d = Math.hypot(p.x - sp.x, p.y - sp.y)
                if (d <= bestDist) {
                    bestDist = d
                    best = sp
                }
            }
        }
        return best
    }
}
