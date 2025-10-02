package com.opoojkk.scalablelayout

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * ScalableLayout - supports pinch-to-zoom and single-finger drag
 */
class ScalableLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    companion object {
        private const val TAG = "ScalableLayout"
        private const val MIN_SCALE = 0.5f
        private const val MAX_SCALE = 5.0f
    }

    private var currentScale = 1.0f
    private var translateX = 0f
    private var translateY = 0f
    private var scalePivotX = 0f
    private var scalePivotY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isDragging = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var hasMoved = false
    private val scaleGestureDetector: ScaleGestureDetector
    private var isScaling = false
    private var baseContentWidthAt1x: Float = 0f
        set(value) {
            field = value
            clampTranslations()
            invalidate()
        }
        get() = if (field <= 0f) width.toFloat() else field

    private var baseContentHeightAt1x: Float = 0f
        set(value) {
            field = value
            clampTranslations()
            invalidate()
        }
        get() = if (field <= 0f) height.toFloat() else field

    init {
        setWillNotDraw(false)
        scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())
    }

    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            isScaling = true
            isDragging = false

            scalePivotX = detector.focusX
            scalePivotY = detector.focusY

            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val scaleFactor = detector.scaleFactor
            val oldScale = currentScale

            currentScale *= scaleFactor
            currentScale = max(MIN_SCALE, min(currentScale, MAX_SCALE))
            val actualScaleFactor = currentScale / oldScale
            translateX = translateX * actualScaleFactor + scalePivotX * (1 - actualScaleFactor)
            translateY = translateY * actualScaleFactor + scalePivotY * (1 - actualScaleFactor)
            clampTranslations()
            invalidate()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            isScaling = false
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialTouchX = ev.x
                initialTouchY = ev.y
                lastTouchX = ev.x
                lastTouchY = ev.y
                hasMoved = false
                isScaling = false
                isDragging = false
                return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                hasMoved = true
                isDragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && !isScaling) {
                    val dx = ev.x - initialTouchX
                    val dy = ev.y - initialTouchY
                    val distance = kotlin.math.sqrt(dx * dx + dy * dy)

                    if (distance > touchSlop) {
                        if (canPanHorizontally() || canPanVertically()) {
                            isDragging = true
                            return true
                        }
                    }
                }
                return isDragging || isScaling
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                isScaling = false
                return false
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (ev.pointerCount == 2) {
                    val index = if (ev.actionIndex == 0) 1 else 0
                    initialTouchX = ev.getX(index)
                    initialTouchY = ev.getY(index)
                    lastTouchX = ev.getX(index)
                    lastTouchY = ev.getY(index)
                    isScaling = false
                    hasMoved = false
                    isDragging = canPanHorizontally() || canPanVertically()
                }
                return isDragging
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount >= 2) {
            scaleGestureDetector.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                hasMoved = false
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && event.pointerCount == 1) {
                    val dxTry = event.x - initialTouchX
                    val dyTry = event.y - initialTouchY
                    if (!isDragging && (abs(dxTry) > touchSlop || abs(dyTry) > touchSlop)) {
                        if (canPanHorizontally() || canPanVertically()) {
                            isDragging = true
                        }
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }

                    if (isDragging) {
                        var dx = event.x - lastTouchX
                        var dy = event.y - lastTouchY

                        if (!canPanHorizontally()) dx = 0f
                        if (!canPanVertically()) dy = 0f

                        translateX += dx
                        translateY += dy

                        lastTouchX = event.x
                        lastTouchY = event.y

                        clampTranslations()
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                isScaling = false
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount == 2) {
                    val index = if (event.actionIndex == 0) 1 else 0
                    lastTouchX = event.getX(index)
                    lastTouchY = event.getY(index)
                    isScaling = false
                    isDragging = canPanHorizontally() || canPanVertically()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()

        canvas.translate(translateX, translateY)
        canvas.scale(currentScale, currentScale, 0f, 0f)

        super.dispatchDraw(canvas)

        canvas.restore()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        clampTranslations()
    }

    fun reset() {
        currentScale = 1.0f
        translateX = 0f
        translateY = 0f
        clampTranslations()
        invalidate()
    }

    fun zoomIn() {
        val centerX = width / 2f
        val centerY = height / 2f
        zoomToPoint(1.2f, centerX, centerY)
    }

    fun zoomOut() {
        val centerX = width / 2f
        val centerY = height / 2f
        zoomToPoint(0.8f, centerX, centerY)
    }

    private fun zoomToPoint(factor: Float, pivotX: Float, pivotY: Float) {
        val oldScale = currentScale
        currentScale *= factor
        currentScale = max(MIN_SCALE, min(currentScale, MAX_SCALE))

        val actualFactor = currentScale / oldScale

        translateX = translateX * actualFactor + pivotX * (1 - actualFactor)
        translateY = translateY * actualFactor + pivotY * (1 - actualFactor)

        clampTranslations()
        invalidate()
    }

    fun getScale(): Float = currentScale

    fun setScale(scale: Float, pivotX: Float = width / 2f, pivotY: Float = height / 2f) {
        val newScale = max(MIN_SCALE, min(scale, MAX_SCALE))
        val factor = newScale / currentScale
        zoomToPoint(factor, pivotX, pivotY)
    }

    private fun canPanHorizontally(): Boolean {
        val contentW = if (baseContentWidthAt1x > 0f) baseContentWidthAt1x else width.toFloat()
        val scaledContentWidth = contentW * currentScale
        return scaledContentWidth > width
    }

    private fun canPanVertically(): Boolean {
        val contentH = if (baseContentHeightAt1x > 0f) baseContentHeightAt1x else height.toFloat()
        val scaledContentHeight = contentH * currentScale
        return scaledContentHeight > height
    }

    /**
     * Apply boundary constraints to translateX/translateY based on content size and current scale
     */
    private fun clampTranslations() {
        if (width == 0 || height == 0) return

        val s = currentScale

        val contentW = if (baseContentWidthAt1x > 0f) baseContentWidthAt1x else width.toFloat()
        val scaledContentW = contentW * s

        if (scaledContentW <= width) {
            translateX = (width - scaledContentW) / 2f
        } else {
            val maxTx = 0f
            val minTx = width - scaledContentW
            translateX = translateX.coerceIn(minTx, maxTx)
        }

        val contentH = if (baseContentHeightAt1x > 0f) baseContentHeightAt1x else height.toFloat()
        val scaledContentH = contentH * s

        if (scaledContentH <= height) {
            translateY = (height - scaledContentH) / 2f
        } else {
            val maxTy = 0f
            val minTy = height - scaledContentH
            translateY = translateY.coerceIn(minTy, maxTy)
        }

        if (scaledContentW <= width && scaledContentH <= height) {
            translateX = (width - scaledContentW) / 2f
            translateY = (height - scaledContentH) / 2f
        } else if (scaledContentW <= width) {
            translateX = (width - scaledContentW) / 2f
        } else if (scaledContentH <= height) {
            translateY = (height - scaledContentH) / 2f
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val intercepted = onInterceptTouchEvent(ev)

        if (!intercepted && ev.actionMasked != MotionEvent.ACTION_CANCEL) {
            var handled = false

            for (i in childCount - 1 downTo 0) {
                val child = getChildAt(i)

                if (child.visibility == VISIBLE && dispatchTouchEventToChild(child, ev)) {
                    handled = true
                    break
                }
            }

            if (handled) {
                return true
            }
        }

        return onTouchEvent(ev)
    }


    private fun dispatchTouchEventToChild(child: View, event: MotionEvent): Boolean {
        val transformedEvent = transformTouchEventForChild(event)

        val childLeft = child.left.toFloat()
        val childTop = child.top.toFloat()
        val childRight = child.right.toFloat()
        val childBottom = child.bottom.toFloat()

        val pointerCount = transformedEvent.pointerCount
        var isWithinBounds = false

        for (i in 0 until pointerCount) {
            val transformedX = transformedEvent.getX(i)
            val transformedY = transformedEvent.getY(i)

            if (transformedX in childLeft..childRight &&
                transformedY >= childTop && transformedY <= childBottom
            ) {
                isWithinBounds = true
                break
            }
        }

        if (!isWithinBounds) {
            if (transformedEvent !== event) {
                transformedEvent.recycle()
            }
            return false
        }

        val handled = child.dispatchTouchEvent(transformedEvent)

        if (transformedEvent !== event) {
            transformedEvent.recycle()
        }

        return handled
    }

    private fun transformTouchEventForChild(event: MotionEvent): MotionEvent {
        if (currentScale == 1.0f && translateX == 0f && translateY == 0f) {
            return event
        }

        val transformedEvent = MotionEvent.obtain(event)
        val pointerCount = event.pointerCount

        for (i in 0 until pointerCount) {
            val x = event.getX(i)
            val y = event.getY(i)
            val transformedX = (x - translateX) / currentScale
            val transformedY = (y - translateY) / currentScale
            transformedEvent.setLocation(transformedX, transformedY)
        }

        return transformedEvent
    }

}

