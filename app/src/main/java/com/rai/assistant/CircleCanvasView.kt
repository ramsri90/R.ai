package com.rai.assistant

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class CircleCanvasView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val path = Path()
    private val paint = Paint().apply {
        color = Color.CYAN
        style = Paint.Style.STROKE
        strokeWidth = 10f
        isAntiAlias = true
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    
    private var onCircleDrawnListener: ((RectF) -> Unit)? = null
    private var lastX = 0f
    private var lastY = 0f
    private val bounds = RectF()

    fun setOnCircleDrawnListener(listener: (RectF) -> Unit) {
        onCircleDrawnListener = listener
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(path, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                path.reset()
                path.moveTo(x, y)
                lastX = x
                lastY = y
                bounds.set(x, y, x, y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                path.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2)
                lastX = x
                lastY = y
                
                bounds.left = minOf(bounds.left, x)
                bounds.top = minOf(bounds.top, y)
                bounds.right = maxOf(bounds.right, x)
                bounds.bottom = maxOf(bounds.bottom, y)
                
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                path.lineTo(x, y)
                invalidate()
                if (bounds.width() > 10 && bounds.height() > 10) {
                    onCircleDrawnListener?.invoke(bounds)
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
