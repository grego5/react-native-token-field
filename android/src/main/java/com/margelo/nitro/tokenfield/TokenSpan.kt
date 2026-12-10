package com.margelo.nitro.tokenfield

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.ReplacementSpan
import kotlin.math.ceil

internal class TokenSpan(
  val id: String,
  val label: String,
  val data: String?,
  val selected: Boolean,
  private val resolvedStyle: ResolvedStyle,
) : ReplacementSpan() {
  private val bgPaint = if (selected) resolvedStyle.selectedBgPaint else resolvedStyle.normalBgPaint
  private val labelPaint = if (selected) resolvedStyle.selectedLabelPaint else resolvedStyle.normalLabelPaint
  private val labelWidth: Float = labelPaint.measureText(label)
  val marginPx: Int = ceil(resolvedStyle.marginHorizontalPx).toInt()
  val pillWidth: Int = ceil(labelWidth + 2f * resolvedStyle.paddingPx).toInt()
  private val totalWidth: Int = pillWidth + 2 * marginPx

  override fun getSize(
    paint: Paint,
    text: CharSequence?,
    start: Int,
    end: Int,
    fm: Paint.FontMetricsInt?,
  ): Int {
    if (fm != null) {
      paint.getFontMetricsInt(fm)
    }
    return totalWidth
  }

  override fun draw(
    canvas: Canvas,
    text: CharSequence?,
    start: Int,
    end: Int,
    x: Float,
    top: Int,
    y: Int,
    bottom: Int,
    paint: Paint,
  ) {
    val fm = resolvedStyle.fontMetrics
    paint.getFontMetrics(fm)
    val pillLeft = x + marginPx
    val pillRect = resolvedStyle.pillRect
    pillRect.set(pillLeft, y + fm.ascent, pillLeft + pillWidth, y + fm.descent)
    canvas.drawRoundRect(pillRect, resolvedStyle.cornerRadiusPx, resolvedStyle.cornerRadiusPx, bgPaint)

    val labelX = pillLeft + (pillWidth - labelWidth) * 0.5f
    canvas.drawText(label, labelX, y.toFloat(), labelPaint)
  }
}
