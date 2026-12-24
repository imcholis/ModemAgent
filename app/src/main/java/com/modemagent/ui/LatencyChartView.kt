package com.modemagent.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.modemagent.R
import com.modemagent.core.Stats

/**
 * Tiny dependency-free 24-hour latency chart (one bar per hour, average ms).
 * Empty hours are skipped; shows "Belum ada data" when no samples exist.
 */
class LatencyChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var values: List<Long> = emptyList()
    private val density = resources.displayMetrics.density

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.secondary)
        style = Paint.Style.FILL
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.muted)
        textSize = 12f * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.muted)
        textSize = 12f * resources.displayMetrics.scaledDensity
    }

    /** Feed the 24 hourly entries from [Stats.hourly]; -1 latency means no samples. */
    fun setData(hourly: List<Stats.HourStat>?) {
        values = hourly?.map { it.latencyAvgMs } ?: emptyList()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val data = if (values.size == 24) values else List(24) { i ->
            val start = 24 - values.size
            if (i >= start) values[i - start] else -1L
        }
        val valid = data.filter { it > 0 }
        if (valid.isEmpty()) {
            canvas.drawText("Belum ada data latensi 24 jam", w / 2f, h / 2f, emptyPaint)
            return
        }
        val max = valid.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val topPad = 13f * density
        val bottomPad = 14f * density
        val chartH = (h - bottomPad - topPad).coerceAtLeast(1f)
        val n = 24
        val slot = w / n
        val barW = (slot * 0.65f).coerceAtLeast(1f)
        for (i in 0 until n) {
            val v = data[i]
            if (v <= 0) continue
            val bh = (v.toFloat() / max.toFloat()) * chartH
            val left = i * slot + (slot - barW) / 2f
            canvas.drawRoundRect(
                left,
                topPad + chartH - bh,
                left + barW,
                topPad + chartH,
                2f,
                2f,
                barPaint
            )
        }
        val baseY = topPad + chartH
        canvas.drawRect(0f, baseY, w, baseY + 1f, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Latensi maks ${max} ms", 0f, 10f * density, labelPaint)
        val labelY = h - 2f
        canvas.drawText("24 jam lalu", 0f, labelY, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("sekarang", w, labelY, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
    }
}
