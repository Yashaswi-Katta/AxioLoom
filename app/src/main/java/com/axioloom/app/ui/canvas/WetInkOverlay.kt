package com.axioloom.app.ui.canvas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.InkPoint
import com.axioloom.app.domain.model.TimedStroke
import java.util.UUID
import kotlin.math.hypot

enum class CanvasToolMode {
    DRAW,
    PAN_SELECT,
    ERASER
}

/** Compose host for the low-latency Jetpack Ink wet layer, interactive tool modes, and gesture handling. */
@Composable
fun WetInkOverlay(
    viewport: ViewportState,
    toolMode: CanvasToolMode = CanvasToolMode.DRAW,
    blocks: List<EquationBlock> = emptyList(),
    selectedBlockId: UUID? = null,
    onSelectBlock: (UUID?) -> Unit = {},
    onMoveBlock: (UUID, Offset) -> Unit = { _, _ -> },
    onStartMoveBlock: (() -> Unit)? = null,
    onDeleteBlock: (UUID) -> Unit = {},
    onEraseAt: ((Offset, Float) -> Unit)? = null,
    onStrokeFinished: (Stroke) -> Unit,
    onTimedStrokeFinished: ((TimedStroke) -> Unit)? = null,
    onLongPressWorld: (Offset) -> Unit,
    onDoubleTapWorld: (screen: Offset, world: Offset) -> Unit = { _, _ -> },
    inkColorInt: Int = android.graphics.Color.rgb(234, 234, 234),
    hoverColorInt: Int = android.graphics.Color.rgb(245, 180, 89),
    eraserColorInt: Int = android.graphics.Color.rgb(224, 100, 110),
    modifier: Modifier = Modifier
) {
    val scale = viewport.scale
    val translation = viewport.translation
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            InkInputLayout(
                context = context,
                viewport = viewport,
                toolMode = toolMode,
                blocks = blocks,
                selectedBlockId = selectedBlockId,
                onSelectBlock = onSelectBlock,
                onMoveBlock = onMoveBlock,
                onStartMoveBlock = onStartMoveBlock,
                onDeleteBlock = onDeleteBlock,
                onEraseAt = onEraseAt,
                onStrokeFinished = onStrokeFinished,
                onTimedStrokeFinished = onTimedStrokeFinished,
                onLongPressWorld = onLongPressWorld,
                onDoubleTapWorld = onDoubleTapWorld,
                inkColorInt = inkColorInt,
                hoverColorInt = hoverColorInt,
                eraserColorInt = eraserColorInt
            )
        },
        update = { view ->
            view.toolMode = toolMode
            view.blocks = blocks
            view.selectedBlockId = selectedBlockId
            view.onSelectBlock = onSelectBlock
            view.onMoveBlock = onMoveBlock
            view.onStartMoveBlock = onStartMoveBlock
            view.onDeleteBlock = onDeleteBlock
            view.onEraseAt = onEraseAt
            view.onStrokeFinished = onStrokeFinished
            view.onTimedStrokeFinished = onTimedStrokeFinished
            view.onLongPressWorld = onLongPressWorld
            view.onDoubleTapWorld = onDoubleTapWorld
            view.updateColors(inkColorInt, hoverColorInt, eraserColorInt)
            view.updateViewport(viewport, scale, translation)
        }
    )
}

private class InkInputLayout(
    context: Context,
    private var viewport: ViewportState,
    var toolMode: CanvasToolMode,
    var blocks: List<EquationBlock>,
    var selectedBlockId: UUID?,
    var onSelectBlock: (UUID?) -> Unit,
    var onMoveBlock: (UUID, Offset) -> Unit,
    var onStartMoveBlock: (() -> Unit)? = null,
    var onDeleteBlock: (UUID) -> Unit,
    var onEraseAt: ((Offset, Float) -> Unit)?,
    var onStrokeFinished: (Stroke) -> Unit,
    var onTimedStrokeFinished: ((TimedStroke) -> Unit)?,
    var onLongPressWorld: (Offset) -> Unit,
    var onDoubleTapWorld: (screen: Offset, world: Offset) -> Unit,
    private var inkColorInt: Int = Color.rgb(234, 234, 234),
    private var hoverColorInt: Int = Color.rgb(245, 180, 89),
    private var eraserColorInt: Int = Color.rgb(224, 100, 110)
) : FrameLayout(context) {
    private val inkView: InProgressStrokesView? = runCatching { InProgressStrokesView(context) }.getOrNull()
    private val predictor = runCatching { MotionEventPredictor.newInstance(this) }.getOrNull()
    private val activeStrokes = linkedMapOf<Int, InProgressStrokeId>()
    private val fingerStrokePointers = mutableSetOf<Int>()
    private val previousFingerPositions = linkedMapOf<Int, Offset>()
    private var suppressCurrentGesture = false

    private var draggingBlockId: UUID? = null
    private var lastDragWorld: Offset = Offset.Zero
    private var lastPanScreen: Offset? = null

    private var brush: Brush? = buildBrush(inkColorInt)

    private fun buildBrush(colorArgb: Int): Brush? = runCatching {
        Brush.createWithColorIntArgb(
            family = StockBrushes.markerLatest,
            colorIntArgb = colorArgb,
            size = 3.5f,
            epsilon = 0.1f
        )
    }.getOrNull()

    fun updateColors(ink: Int, hover: Int, eraser: Int) {
        if (inkColorInt != ink) {
            inkColorInt = ink
            buildBrush(ink)?.let { brush = it }
        }
        hoverColorInt = hover
        eraserColorInt = eraser
    }

    @Volatile private var nativeInkAttached = false
    private val isNativeInkAvailable: Boolean get() = nativeInkAttached && inkView != null && brush != null

    // Pure Canvas fallback paths in case native Jetpack Ink is unsupported on host hardware
    private val fallbackPoints = mutableListOf<InkPoint>()
    private val fallbackPath = android.graphics.Path()
    private var fallbackStrokeStartTime = 0L
    private var eraserScreenPos: Offset? = null
    private var downScreenPos: Offset? = null

    private val fallbackPaint = android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        isAntiAlias = true
    }
    private val hoverPaint = android.graphics.Paint().apply {
        strokeWidth = 1.6f
        isAntiAlias = true
        alpha = 200
    }
    private val eraserPaint = android.graphics.Paint().apply {
        strokeWidth = 1.5f
        isAntiAlias = true
    }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(event: MotionEvent): Boolean = true
        override fun onDoubleTap(event: MotionEvent): Boolean {
            val pointer = event.actionIndex.coerceIn(0, event.pointerCount - 1)
            val toolType = event.getToolType(pointer)
            if (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER) return false
            val screenPos = Offset(event.getX(pointer), event.getY(pointer))
            val worldPos = viewport.screenToWorld(screenPos)
            cancelActiveAndFallbackStrokes(event)
            suppressCurrentGesture = true
            onDoubleTapWorld(screenPos, worldPos)
            return true
        }
        override fun onLongPress(event: MotionEvent) {
            val pointer = event.actionIndex.coerceIn(0, event.pointerCount - 1)
            val toolType = event.getToolType(pointer)
            if (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER) return
            val pos = Offset(event.getX(pointer), event.getY(pointer))
            val down = downScreenPos
            val slopPx = 12f * context.resources.displayMetrics.density
            if (down != null && hypot((pos.x - down.x).toDouble(), (pos.y - down.y).toDouble()) > slopPx) {
                return
            }
            cancelActiveAndFallbackStrokes(event)
            suppressCurrentGesture = true
            onLongPressWorld(viewport.screenToWorld(pos))
        }
    })

    private fun cancelActiveAndFallbackStrokes(event: MotionEvent?) {
        inkView?.let { v ->
            if (event != null) {
                activeStrokes.values.forEach { strokeId ->
                    runCatching { v.cancelStroke(strokeId, event) }
                }
            }
        }
        activeStrokes.clear()
        fingerStrokePointers.clear()
        previousFingerPositions.clear()
        fallbackPoints.clear()
        fallbackPath.reset()
        invalidate()
    }

    private val finishedListener = object : InProgressStrokesFinishedListener {
        override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
            strokes.values.forEach { stroke: Stroke -> onStrokeFinished(stroke) }
            inkView?.removeFinishedStrokes(strokes.keys)
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        isClickable = true
        val v = inkView
        val b = brush
        if (v != null && b != null) {
            runCatching {
                addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                v.addFinishedStrokesListener(finishedListener)
                v.motionEventToViewTransform = android.graphics.Matrix()
                nativeInkAttached = true
                updateViewport(viewport)
            }.onFailure { error ->
                nativeInkAttached = false
                Log.w("WetInkOverlay", "InProgressStrokesView attachment failed, using fallback canvas", error)
            }
        } else {
            Log.i("WetInkOverlay", "Native InProgressStrokesView not available; standard canvas fallback engaged.")
        }
    }

    fun updateViewport(
        next: ViewportState,
        scale: Float = next.scale,
        translation: Offset = next.translation
    ) {
        viewport = next
        if (toolMode != CanvasToolMode.ERASER) {
            eraserScreenPos = null
        }
        inkView?.let { v ->
            runCatching {
                // inkView directly overlays InkInputLayout: motionEvent -> view transform is IDENTITY.
                // World mapping is supplied per-stroke via motionEventToWorldTransform.
                v.motionEventToViewTransform = android.graphics.Matrix()
            }
        }
        postInvalidateOnAnimation()
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true

    private var hoverScreenPos: Offset? = null

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE || event.actionMasked == MotionEvent.ACTION_HOVER_ENTER) {
            hoverScreenPos = Offset(event.x, event.y)
            invalidate()
            return true
        } else if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
            hoverScreenPos = null
            invalidate()
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun dispatchDraw(canvas: Canvas) {
        // Native InProgressStrokesView renders wet ink in its own view/front-buffer coords; do NOT concat viewport here
        runCatching { super.dispatchDraw(canvas) }

        if (!fallbackPath.isEmpty) {
            val save = canvas.save()
            try {
                canvas.concat(viewport.worldToScreenMatrix())
                fallbackPaint.color = inkColorInt
                canvas.drawPath(fallbackPath, fallbackPaint)
            } finally {
                canvas.restoreToCount(save)
            }
        }

        hoverScreenPos?.let { pos ->
            hoverPaint.color = hoverColorInt
            hoverPaint.alpha = 200
            hoverPaint.style = android.graphics.Paint.Style.STROKE
            canvas.drawCircle(pos.x, pos.y, 12f, hoverPaint)
            hoverPaint.style = android.graphics.Paint.Style.FILL
            canvas.drawCircle(pos.x, pos.y, 2f, hoverPaint)
        }

        eraserScreenPos?.let { pos ->
            eraserPaint.color = eraserColorInt
            eraserPaint.alpha = 255
            eraserPaint.style = android.graphics.Paint.Style.STROKE
            canvas.drawCircle(pos.x, pos.y, 22f, eraserPaint)
            eraserPaint.style = android.graphics.Paint.Style.FILL
            eraserPaint.alpha = 28
            canvas.drawCircle(pos.x, pos.y, 22f, eraserPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        hoverScreenPos = null

        // Hardware Stylus Barrel Button Erase Shortcut
        val isBarrelButton = (event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        if (isBarrelButton) {
            val screenPos = Offset(event.x, event.y)
            val worldPos = viewport.screenToWorld(screenPos)
            val radius = 24f / viewport.scale
            eraserScreenPos = screenPos
            draggingBlockId = null
            lastPanScreen = null
            cancelActiveAndFallbackStrokes(event)
            suppressCurrentGesture = true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    onEraseAt?.invoke(worldPos, radius)
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    eraserScreenPos = null
                    suppressCurrentGesture = false
                    invalidate()
                }
            }
            return true
        }
        if (toolMode != CanvasToolMode.ERASER && eraserScreenPos != null) {
            eraserScreenPos = null
            invalidate()
        }
        val isUpOrCancel = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downScreenPos = Offset(event.x, event.y)
        } else if (isUpOrCancel) {
            downScreenPos = null
        }
        if (toolMode != CanvasToolMode.DRAW && isUpOrCancel) {
            suppressCurrentGesture = false
        }
        // Mode 1: Pan / Select Tool
        if (toolMode == CanvasToolMode.PAN_SELECT) {
            if (activeStrokes.isNotEmpty() || fallbackPoints.isNotEmpty()) {
                cancelActiveAndFallbackStrokes(event)
            }
            runCatching { gestureDetector.onTouchEvent(event) }
            val screenPos = Offset(event.x, event.y)
            val worldPos = viewport.screenToWorld(screenPos)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val hit = blocks.firstOrNull { b ->
                        val bounds = b.bounds
                        worldPos.x in (bounds.left - 20f)..(bounds.right + 20f) &&
                            worldPos.y in (bounds.top - 20f)..(bounds.bottom + 20f)
                    }
                    if (hit != null) {
                        draggingBlockId = hit.id
                        onSelectBlock(hit.id)
                        lastDragWorld = worldPos
                        lastPanScreen = null
                        onStartMoveBlock?.invoke()
                    } else {
                        draggingBlockId = null
                        onSelectBlock(null)
                        lastPanScreen = screenPos
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (draggingBlockId != null) {
                        val delta = worldPos - lastDragWorld
                        if (delta != Offset.Zero) {
                            onMoveBlock(draggingBlockId!!, delta)
                            lastDragWorld = worldPos
                        }
                    } else if (lastPanScreen != null) {
                        val deltaScreen = screenPos - lastPanScreen!!
                        viewport.panBy(deltaScreen)
                        lastPanScreen = screenPos
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    draggingBlockId = null
                    lastPanScreen = null
                }
            }
            return true
        }

        // Mode 2: Eraser Tool
        if (toolMode == CanvasToolMode.ERASER) {
            val screenPos = Offset(event.x, event.y)
            val worldPos = viewport.screenToWorld(screenPos)
            val radius = 24f / viewport.scale
            eraserScreenPos = screenPos
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val eraseHandler = onEraseAt
                    if (eraseHandler != null) {
                        eraseHandler(worldPos, radius)
                    } else {
                        val hit = blocks.firstOrNull { b ->
                            val bounds = b.bounds
                            worldPos.x in (bounds.left - 16f)..(bounds.right + 16f) &&
                                worldPos.y in (bounds.top - 16f)..(bounds.bottom + 16f)
                        }
                        if (hit != null) {
                            onDeleteBlock(hit.id)
                        }
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    eraserScreenPos = null
                    invalidate()
                }
            }
            if (activeStrokes.isNotEmpty() || fallbackPoints.isNotEmpty()) {
                cancelActiveAndFallbackStrokes(event)
            }
            return true
        }

        // Process 2-finger pan/zoom gesture detector across all drawing engines
        runCatching { gestureDetector.onTouchEvent(event) }

        // Mode 3: Draw Tool (Standard Canvas Fallback if native Ink view unavailable)
        val nativeView = inkView
        val nativeBrush = brush
        if (!isNativeInkAvailable || nativeView == null || nativeBrush == null) {
            if (suppressCurrentGesture) {
                if (isUpOrCancel) {
                    suppressCurrentGesture = false
                    fallbackPoints.clear()
                    fallbackPath.reset()
                    invalidate()
                }
                return true
            }
            val worldPos = viewport.screenToWorld(Offset(event.x, event.y))
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    fallbackPoints.clear()
                    fallbackPath.reset()
                    fallbackStrokeStartTime = SystemClock.elapsedRealtime()
                    fallbackPoints.add(InkPoint(worldPos.x, worldPos.y, 0L))
                    fallbackPath.moveTo(worldPos.x, worldPos.y)
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (fallbackPoints.isEmpty()) return true
                    val lastElapsed = fallbackPoints.last().elapsedTimeMillis
                    val elapsed = (SystemClock.elapsedRealtime() - fallbackStrokeStartTime).coerceAtLeast(lastElapsed)
                    fallbackPoints.add(InkPoint(worldPos.x, worldPos.y, elapsed))
                    fallbackPath.lineTo(worldPos.x, worldPos.y)
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    if (fallbackPoints.isEmpty()) return true
                    val lastElapsed = fallbackPoints.last().elapsedTimeMillis
                    val elapsed = (SystemClock.elapsedRealtime() - fallbackStrokeStartTime).coerceAtLeast(lastElapsed)
                    fallbackPoints.add(InkPoint(worldPos.x, worldPos.y, elapsed))
                    if (fallbackPoints.size == 1) {
                        val single = fallbackPoints[0]
                        fallbackPoints.add(InkPoint(single.x + 0.1f, single.y + 0.1f, single.elapsedTimeMillis + 1L))
                    }
                    val stroke = TimedStroke.fromPoints(
                        points = fallbackPoints.toList(),
                        finishedAtMillis = SystemClock.elapsedRealtime()
                    )
                    onTimedStrokeFinished?.invoke(stroke)
                    fallbackPoints.clear()
                    fallbackPath.reset()
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    fallbackPoints.clear()
                    fallbackPath.reset()
                    invalidate()
                }
            }
            return true
        }

        // Mode 3: Jetpack Ink native accelerated drawing & 2-finger pan/zoom
        runCatching { predictor?.record(event) }
        if (suppressCurrentGesture) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                suppressCurrentGesture = false
                activeStrokes.values.forEach { strokeId ->
                    runCatching { nativeView.cancelStroke(strokeId, event) }
                }
                activeStrokes.clear()
                fingerStrokePointers.clear()
                previousFingerPositions.clear()
            }
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                suppressCurrentGesture = false
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                val toWorld = viewport.screenToWorldMatrix()
                if (isStylus(event, index) || isMouseOrGeneric(event, index)) {
                    previousFingerPositions.clear()
                    runCatching { requestUnbufferedDispatch(event) }
                    runCatching {
                        activeStrokes[pointerId] = nativeView.startStroke(
                            event = event,
                            pointerId = pointerId,
                            brush = nativeBrush,
                            motionEventToWorldTransform = toWorld
                        )
                    }
                } else if (isFinger(event, index)) {
                    previousFingerPositions.clear()
                    runCatching { requestUnbufferedDispatch(event) }
                    runCatching {
                        activeStrokes[pointerId] = nativeView.startStroke(
                            event = event,
                            pointerId = pointerId,
                            brush = nativeBrush,
                            motionEventToWorldTransform = toWorld
                        )
                        fingerStrokePointers.add(pointerId)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                if (isStylus(event, index) || isMouseOrGeneric(event, index)) {
                    previousFingerPositions.clear()
                    runCatching { requestUnbufferedDispatch(event) }
                    runCatching {
                        activeStrokes[pointerId] = nativeView.startStroke(
                            event = event,
                            pointerId = pointerId,
                            brush = nativeBrush,
                            motionEventToWorldTransform = viewport.screenToWorldMatrix()
                        )
                    }
                } else if (isFinger(event, index)) {
                    fingerStrokePointers.forEach { activeFingerPointerId ->
                        val strokeId = activeStrokes.remove(activeFingerPointerId)
                        if (strokeId != null) {
                            runCatching { nativeView.cancelStroke(strokeId, event) }
                        }
                    }
                    fingerStrokePointers.clear()
                    previousFingerPositions.clear()
                    if (activeStrokes.isEmpty()) {
                        updateFingerPositions(event)
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (activeStrokes.isNotEmpty()) {
                    val predicted = runCatching { predictor?.predict() }.getOrNull()
                    try {
                        activeStrokes.forEach { (pointerId, strokeId) ->
                            runCatching { nativeView.addToStroke(event, pointerId, strokeId, predicted) }
                        }
                    } finally {
                        predicted?.recycle()
                    }
                } else {
                    updateFingerPositions(event)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                if (activeStrokes.isNotEmpty()) {
                    finishPointer(event, index)
                } else {
                    updateFingerPositions(event)
                    previousFingerPositions.remove(event.getPointerId(index))
                    updateFingerPositions(event, excludedPointerIndex = index)
                }
            }
            MotionEvent.ACTION_UP -> {
                val index = event.actionIndex
                if (activeStrokes.isNotEmpty()) finishPointer(event, index)
                activeStrokes.clear()
                fingerStrokePointers.clear()
                previousFingerPositions.clear()
                suppressCurrentGesture = false
            }
            MotionEvent.ACTION_CANCEL -> {
                activeStrokes.values.forEach { strokeId ->
                    runCatching { nativeView.cancelStroke(strokeId, event) }
                }
                activeStrokes.clear()
                fingerStrokePointers.clear()
                previousFingerPositions.clear()
                suppressCurrentGesture = false
            }
        }
        return true
    }

    private fun finishPointer(event: MotionEvent, index: Int) {
        val pointerId = event.getPointerId(index)
        val strokeId = activeStrokes.remove(pointerId) ?: return
        fingerStrokePointers.remove(pointerId)
        val v = inkView ?: return
        if ((event.flags and MotionEvent.FLAG_CANCELED) != 0 || suppressCurrentGesture) {
            runCatching { v.cancelStroke(strokeId, event) }
        } else {
            runCatching { v.finishStroke(event, pointerId, strokeId) }
        }
    }

    private fun updateFingerPositions(event: MotionEvent, excludedPointerIndex: Int = -1) {
        val current = linkedMapOf<Int, Offset>()
        for (index in 0 until event.pointerCount) {
            if (index == excludedPointerIndex || !isFinger(event, index)) continue
            current[event.getPointerId(index)] = Offset(event.getX(index), event.getY(index))
        }
        val commonIds = current.keys.intersect(previousFingerPositions.keys).sorted()
        if (commonIds.size >= 2) {
            val first = commonIds[0]
            val second = commonIds[1]
            val oldA = previousFingerPositions.getValue(first)
            val oldB = previousFingerPositions.getValue(second)
            val newA = current.getValue(first)
            val newB = current.getValue(second)
            val oldCenter = (oldA + oldB) / 2f
            val newCenter = (newA + newB) / 2f
            val oldDistance = hypot((oldB.x - oldA.x).toDouble(), (oldB.y - oldA.y).toDouble()).toFloat()
            val newDistance = hypot((newB.x - newA.x).toDouble(), (newB.y - newA.y).toDouble()).toFloat()
            if (oldDistance > 0.5f) viewport.applyGesture(oldCenter, newCenter, newDistance / oldDistance)
        } else if (commonIds.size == 1) {
            val id = commonIds.single()
            viewport.panBy(current.getValue(id) - previousFingerPositions.getValue(id))
        }
        previousFingerPositions.clear()
        previousFingerPositions.putAll(current)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        inkView?.let { v ->
            runCatching { v.removeFinishedStrokesListener(finishedListener) }
        }
        cancelActiveAndFallbackStrokes(null)
        super.onDetachedFromWindow()
    }

    private fun isStylus(event: MotionEvent, index: Int): Boolean =
        event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS ||
            event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER

    private fun isFinger(event: MotionEvent, index: Int): Boolean =
        event.getToolType(index) == MotionEvent.TOOL_TYPE_FINGER

    private fun isMouseOrGeneric(event: MotionEvent, index: Int): Boolean =
        event.getToolType(index) == MotionEvent.TOOL_TYPE_MOUSE ||
            event.getToolType(index) == MotionEvent.TOOL_TYPE_UNKNOWN
}
