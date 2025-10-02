package com.opoojkk.scalablelayout

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 支持双指缩放和单指拖拽的ViewGroup
 * - 双指缩放以ACTION_DOWN事件的中心为缩放中心
 * - 单指拖拽移动整个视图
 * - 子View可以正常响应点击事件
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

    // 缩放和平移相关
    private var currentScale = 1.0f
    private var translateX = 0f
    private var translateY = 0f

    // 缩放中心点（双指按下时的中心）
    private var scalePivotX = 0f
    private var scalePivotY = 0f

    // 用于单指拖拽
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isDragging = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // 用于区分点击和拖拽
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var hasMoved = false

    // 缩放手势检测器
    private val scaleGestureDetector: ScaleGestureDetector
    private var isScaling = false

    // 矩阵用于坐标转换
    private val transformMatrix = Matrix()
    private val inverseMatrix = Matrix()

    // 以1倍缩放时的内容宽高（像素）作为逻辑画布尺寸，用于判断是否允许拖动与边界约束
    // 由外部传入（单位：px）。若为0则默认等于当前View的宽/高。
    private var baseContentWidthAt1x: Float = 0f
        set(value) {
            field = value
            clampTranslations()
            invalidate()
        }

    private var baseContentHeightAt1x: Float = 0f
        set(value) {
            field = value
            clampTranslations()
            invalidate()
        }

    init {
        // 启用子View绘制
        setWillNotDraw(false)

        // 初始化缩放手势检测器
        scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())
    }

    /**
     * 缩放手势监听器
     */
    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            // 只有双指或多指触摸才允许缩放
            // 通过检查当前触摸点数量来确保是多点触摸
            // 注意：ScaleGestureDetector本身无法直接获取pointer count，
            // 但只有在多点触摸时才会真正触发缩放手势
            isScaling = true
            isDragging = false

            // 记录缩放中心点（在屏幕坐标系中）
            scalePivotX = detector.focusX
            scalePivotY = detector.focusY

            Log.d(TAG, "Scale begin, pivot: ($scalePivotX, $scalePivotY)")
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val scaleFactor = detector.scaleFactor
            // 当内容已完全可见时，不允许继续缩小（仅拦截缩小方向）
            if (scaleFactor < 1f && isContentFullyVisible()) {
                Log.d(TAG, "onScale blocked: content fully visible, prevent zoom-out")
                return true
            }
            val oldScale = currentScale

            // 计算新的缩放值
            currentScale *= scaleFactor
            currentScale = max(MIN_SCALE, min(currentScale, MAX_SCALE))

            // 计算实际应用的缩放因子
            val actualScaleFactor = currentScale / oldScale

            // 以缩放中心点进行缩放，需要调整平移量
            // 公式: 新的平移 = 旧的平移 * scaleFactor + pivot * (1 - scaleFactor)
            translateX = translateX * actualScaleFactor + scalePivotX * (1 - actualScaleFactor)
            translateY = translateY * actualScaleFactor + scalePivotY * (1 - actualScaleFactor)

            // 缩放后对平移进行边界约束
            clampTranslations()
            invalidate()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            isScaling = false
            Log.d(TAG, "Scale end, final scale: $currentScale")
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // 只有在多点触摸时才让缩放检测器处理事件
        if (ev.pointerCount >= 2) {
            scaleGestureDetector.onTouchEvent(ev)
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialTouchX = ev.x
                initialTouchY = ev.y
                lastTouchX = ev.x
                lastTouchY = ev.y
                hasMoved = false
                isScaling = false
                isDragging = false
                Log.d(TAG, "Intercept ACTION_DOWN")
                // 拦截整个手势流，确保后续事件进入 onTouchEvent
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // 多点触摸，准备缩放
                hasMoved = true
                isDragging = false
                Log.d(TAG, "Intercept ACTION_POINTER_DOWN, pointerCount: ${ev.pointerCount}")
                // 拦截事件，不让子View处理
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                // 一旦我们在 DOWN 时拦截了，后续事件都会到 onTouchEvent，这里继续拦截即可
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                Log.d(TAG, "Intercept ACTION_UP/CANCEL")
                isDragging = false
                isScaling = false
                // 继续拦截，保持手势一致性
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // 从多指变为单指，重置状态以便可以继续拖拽
                Log.d(TAG, "Intercept ACTION_POINTER_UP, pointerCount: ${ev.pointerCount}")
                if (ev.pointerCount == 2) {
                    // 获取保留的手指的位置
                    val index = if (ev.actionIndex == 0) 1 else 0
                    initialTouchX = ev.getX(index)
                    initialTouchY = ev.getY(index)
                    lastTouchX = ev.getX(index)
                    lastTouchY = ev.getY(index)
                    isScaling = false
                    hasMoved = false
                    // 立即允许拖拽，不需要等待移动超过touchSlop
                    isDragging = true
                    Log.d(TAG, "Set isDragging = true after pointer up")
                }
                // 继续拦截，事件交给 onTouchEvent 处理
                return true
            }
        }
        Log.d(TAG, "onInterceptTouchEvent: event action: ${ev.actionMasked}, returning false")
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // 处理缩放（多点触摸时）
        if (event.pointerCount >= 2) {
            scaleGestureDetector.onTouchEvent(event)
            // 在缩放开始时，记录为缩放状态
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                hasMoved = false
                Log.d(TAG, "onTouchEvent ACTION_DOWN")
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // 多点触摸
                Log.d(TAG, "onTouchEvent ACTION_POINTER_DOWN")
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                Log.d(
                    TAG,
                    "onTouchEvent: ACTION_MOVE, isScaling: $isScaling, pointerCount: ${event.pointerCount}, isDragging: $isDragging"
                )
                if (!isScaling && event.pointerCount == 1) {
                    // 在 onTouchEvent 内部应用拖拽阈值，避免轻微抖动
                    val dxTry = event.x - initialTouchX
                    val dyTry = event.y - initialTouchY
                    Log.d(TAG, "onTouchEvent: dxTry=$dxTry, dyTry=$dyTry, touchSlop=$touchSlop")
                    if (!isDragging && (abs(dxTry) > touchSlop || abs(dyTry) > touchSlop)) {
                        // 仅当内容在该轴上超过可视区域时，才允许开始拖拽
                        Log.d(
                            TAG,
                            "onTouchEvent: canPanHorizontally=${canPanHorizontally()}, canPanVertically=${canPanVertically()}"
                        )
                        Log.d(
                            TAG,
                            "onTouchEvent: baseContent=($baseContentWidthAt1x, $baseContentHeightAt1x), view=($width, $height), scale=$currentScale"
                        )
                        if (canPanHorizontally() || canPanVertically()) {
                            isDragging = true
                        }
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }

                    if (isDragging) {
                        // 单指拖拽
                        var dx = event.x - lastTouchX
                        var dy = event.y - lastTouchY

                        // 在不允许拖动的轴上禁用位移
                        if (!canPanHorizontally()) dx = 0f
                        if (!canPanVertically()) dy = 0f

                        translateX += dx
                        translateY += dy

                        lastTouchX = event.x
                        lastTouchY = event.y

                        Log.d(
                            TAG,
                            "onTouchEvent ACTION_MOVE, dragging: dx=$dx, dy=$dy, translate=($translateX, $translateY)"
                        )
                        // 拖拽后进行边界约束
                        clampTranslations()
                        invalidate()
                    }
                } else {
                    Log.d(
                        TAG,
                        "onTouchEvent ACTION_MOVE, NOT dragging: isScaling=$isScaling, pointerCount=${event.pointerCount}, isDragging=$isDragging"
                    )
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                Log.d(TAG, "onTouchEvent ACTION_UP/CANCEL")
                isDragging = false
                isScaling = false
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // 一个手指抬起
                Log.d(TAG, "onTouchEvent ACTION_POINTER_UP, pointerCount: ${event.pointerCount}")
                if (event.pointerCount == 2) {
                    // 从两指变为一指，更新最后触摸点
                    val index = if (event.actionIndex == 0) 1 else 0
                    lastTouchX = event.getX(index)
                    lastTouchY = event.getY(index)
                    // 重置缩放状态，允许拖拽
                    isScaling = false
                    isDragging = canPanHorizontally() || canPanVertically()
                    Log.d(TAG, "onTouchEvent set isDragging = true")
                }
                return true
            }
        }
        Log.d(TAG, "onTouchEvent: event action: ${event.actionMasked}, returning false")
        return super.onTouchEvent(event)
    }

    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()

        // 应用平移和缩放变换
        canvas.translate(translateX, translateY)
        canvas.scale(currentScale, currentScale, 0f, 0f)

        super.dispatchDraw(canvas)

        canvas.restore()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // 视图尺寸变化后重算边界与居中
        clampTranslations()
    }

    /**
     * 重置缩放和平移
     */
    fun reset() {
        currentScale = 1.0f
        translateX = 0f
        translateY = 0f
        // 重置后执行一次边界约束与可能的居中
        clampTranslations()
        invalidate()
        Log.d(TAG, "Reset to initial state")
    }

    /**
     * 以视图中心为基准放大
     */
    fun zoomIn() {
        val centerX = width / 2f
        val centerY = height / 2f
        zoomToPoint(1.2f, centerX, centerY)
    }

    /**
     * 以视图中心为基准缩小
     */
    fun zoomOut() {
        val centerX = width / 2f
        val centerY = height / 2f
        zoomToPoint(0.8f, centerX, centerY)
    }

    /**
     * 以指定点为中心进行缩放
     */
    private fun zoomToPoint(factor: Float, pivotX: Float, pivotY: Float) {
        // 当内容已完全可见时，不允许继续缩小（仅拦截缩小方向）
        if (factor < 1f && isContentFullyVisible()) {
            Log.d(TAG, "zoomToPoint blocked: content fully visible, prevent zoom-out")
            return
        }
        val oldScale = currentScale
        currentScale *= factor
        currentScale = max(MIN_SCALE, min(currentScale, MAX_SCALE))

        val actualFactor = currentScale / oldScale

        translateX = translateX * actualFactor + pivotX * (1 - actualFactor)
        translateY = translateY * actualFactor + pivotY * (1 - actualFactor)

        // 缩放后对平移进行边界约束
        clampTranslations()
        invalidate()
    }

    /**
     * 获取当前缩放比例
     */
    fun getScale(): Float = currentScale

    /**
     * 设置缩放比例
     */
    fun setScale(scale: Float, pivotX: Float = width / 2f, pivotY: Float = height / 2f) {
        val newScale = max(MIN_SCALE, min(scale, MAX_SCALE))
        // 当内容已完全可见时，不允许继续缩小（仅拦截缩小方向）
        if (newScale < currentScale && isContentFullyVisible()) {
            Log.d(TAG, "setScale blocked: content fully visible, prevent zoom-out")
            return
        }
        val factor = newScale / currentScale
        zoomToPoint(factor, pivotX, pivotY)
    }

    /**
     * 内容在当前缩放与视图尺寸下是否完全可见（宽高都不超过视口）。
     * 若 baseContent 宽/高未显式设置，则使用视图当前宽/高。
     */
    private fun isContentFullyVisible(): Boolean {
        if (width == 0 || height == 0) return false
        val contentW = if (baseContentWidthAt1x > 0f) baseContentWidthAt1x else width.toFloat()
        val contentH = if (baseContentHeightAt1x > 0f) baseContentHeightAt1x else height.toFloat()
        val scaledW = contentW * currentScale
        val scaledH = contentH * currentScale
        val fullyVisible = scaledW <= width && scaledH <= height
        return fullyVisible
    }

    /**
     * 设置1倍缩放时的内容尺寸（像素）
     */
    fun setBaseContentSize(widthAt1x: Float, heightAt1x: Float) {
        baseContentWidthAt1x = widthAt1x
        baseContentHeightAt1x = heightAt1x
        clampTranslations()
        invalidate()
    }

    /**
     * 是否在水平方向允许拖拽（内容大于视口）
     */
    private fun canPanHorizontally(): Boolean {
        val contentW = if (baseContentWidthAt1x > 0f) baseContentWidthAt1x else width.toFloat()
        val scaledContentWidth = contentW * currentScale
        Log.d(
            TAG,
            "canPanHorizontally: baseContentWidthAt1x=$baseContentWidthAt1x, viewWidth=$width, currentScale=$currentScale, scaledContentWidth=$scaledContentWidth"
        )
        return scaledContentWidth > width
    }

    /**
     * 是否在垂直方向允许拖拽（内容大于视口）
     */
    private fun canPanVertically(): Boolean {
        val contentH = if (baseContentHeightAt1x > 0f) baseContentHeightAt1x else height.toFloat()
        val scaledContentHeight = contentH * currentScale
        return scaledContentHeight > height
    }

    /**
     * 依据内容尺寸与当前缩放，对 translateX/translateY 进行边界约束；
     * 若某一轴内容未超过视口，则在该轴自动居中并禁止拖动。
     *
     * 注意：当前矩阵为先平移再以原点缩放，因此平移在屏幕坐标中会被缩放系数放大；
     * 这里统一以未缩放的逻辑坐标计算可行范围：
     *   允许范围为 [viewSize/scale - contentSize, 0]
     *   若内容未超过视口，则取居中 translate = (viewSize/scale - contentSize)/2
     */
    private fun clampTranslations() {
        if (width == 0 || height == 0) return

        val s = currentScale

        // 水平方向
        val contentW = if (baseContentWidthAt1x > 0f) baseContentWidthAt1x else width.toFloat()
        val viewWOverS = width / s
        if (contentW * s <= width) {
            // 居中并锁定
            translateX = (viewWOverS - contentW) / 2f
        } else {
            val minTx = viewWOverS - contentW // 最左
            val maxTx = 0f                    // 最右
            translateX = translateX.coerceIn(minTx, maxTx)
        }

        // 垂直方向
        val contentH = if (baseContentHeightAt1x > 0f) baseContentHeightAt1x else height.toFloat()
        val viewHOverS = height / s
        if (contentH * s <= height) {
            translateY = (viewHOverS - contentH) / 2f
        } else {
            val minTy = viewHOverS - contentH
            val maxTy = 0f
            translateY = translateY.coerceIn(minTy, maxTy)
        }
    }
}

