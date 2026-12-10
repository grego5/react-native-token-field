package com.margelo.nitro.tokenfield

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import com.facebook.react.common.assets.ReactFontManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** `#RRGGBB` or `#RRGGBBAA` to an Android ARGB color, or null when absent or malformed. */
internal fun parseHexColor(hex: String?): Int? {
  if (hex == null || !hex.startsWith("#") || (hex.length != 7 && hex.length != 9)) return null
  val rgb = if (hex.length == 9) hex.substring(1, 7) else hex.substring(1)
  val alpha = if (hex.length == 9) hex.substring(7) else "FF"
  return try {
    Color.parseColor("#$alpha$rgb")
  } catch (_: IllegalArgumentException) {
    null
  }
}

internal class ResolvedStyle(
  context: Context,
  textStyle: TokenFieldTextStyle?,
  tokenStyle: TokenFieldTokenStyle?,
  allowFontScaling: Boolean = true,
  maxFontSizeMultiplier: Double = 0.0,
  cursorColor: String? = null,
  selectionColor: String? = null,
  contentInset: TokenFieldContentInset? = null,
) {
  val textSizePx: Float
  val lineHeightPx: Int?
  val typeface: Typeface
  val tokenTypeface: Typeface
  val gravity: Int
  val textDirection: Int
  val textColor: Int?
  val placeholderColor: Int?
  val cursorColor: Int?
  val selectionColor: Int?
  val tokenTextColor: Int
  val tokenBackgroundColor: Int
  val selectedTokenTextColor: Int
  val selectedTokenBackgroundColor: Int
  val cornerRadiusPx: Float
  val paddingPx: Float
  val marginHorizontalPx: Float
  val insetTopPx: Int
  val insetRightPx: Int
  val insetBottomPx: Int
  val insetLeftPx: Int

  // Shared UI-thread drawing resources and scratch buffers (excluded from equals/hashCode).
  val normalBgPaint: Paint
  val selectedBgPaint: Paint
  val normalLabelPaint: TextPaint
  val selectedLabelPaint: TextPaint
  val pillRect: RectF = RectF()
  val fontMetrics: Paint.FontMetrics = Paint.FontMetrics()

  init {
    val metrics = context.resources.displayMetrics
    val maxScale = maxFontSizeMultiplier.toFloat()
    val fontSizeRaw = (textStyle?.fontSize?.toFloat() ?: 16f).takeIf { it > 0f } ?: 16f
    textSizePx = resolveScaledPx(fontSizeRaw, metrics, allowFontScaling, maxScale)

    val lineHeightRaw = textStyle?.lineHeight?.toFloat()?.takeIf { it > 0f }
    lineHeightPx = lineHeightRaw?.let {
      resolveScaledPx(it, metrics, allowFontScaling, maxScale).roundToInt().coerceAtLeast(1)
    }

    val weight = parseFontWeight(textStyle?.fontWeight)
    val tokenWeight = max(weight, 500)
    val family = textStyle?.fontFamily?.takeIf { it.isNotEmpty() }
    typeface = resolveTypeface(context, family, weight)
    tokenTypeface = resolveTypeface(context, family, tokenWeight)

    gravity = parseGravity(textStyle?.textAlign)
    textDirection = parseTextDirection(textStyle?.writingDirection)
    textColor = parseHexColor(textStyle?.color)
    placeholderColor = parseHexColor(textStyle?.placeholderColor)
    this.cursorColor = parseHexColor(cursorColor)
    this.selectionColor = parseHexColor(selectionColor)
    tokenTextColor = parseHexColor(tokenStyle?.textColor) ?: DEFAULT_TOKEN_TEXT_COLOR
    tokenBackgroundColor = parseHexColor(tokenStyle?.backgroundColor) ?: DEFAULT_TOKEN_BG_COLOR
    selectedTokenTextColor = parseHexColor(tokenStyle?.selectedTextColor) ?: DEFAULT_SELECTED_TEXT_COLOR
    selectedTokenBackgroundColor = parseHexColor(tokenStyle?.selectedBackgroundColor) ?: DEFAULT_SELECTED_BG_COLOR

    val cornerRadiusDp = tokenStyle?.cornerRadius?.toFloat() ?: 6f
    val paddingDp = tokenStyle?.paddingHorizontal?.toFloat() ?: 6f
    val marginDp = tokenStyle?.marginHorizontal?.toFloat() ?: 2f
    cornerRadiusPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, cornerRadiusDp, metrics)
    paddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, paddingDp, metrics)
    marginHorizontalPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, marginDp, metrics)
    insetTopPx = dpToPxInt(contentInset?.top, metrics)
    insetRightPx = dpToPxInt(contentInset?.right, metrics)
    insetBottomPx = dpToPxInt(contentInset?.bottom, metrics)
    insetLeftPx = dpToPxInt(contentInset?.left, metrics)

    normalBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = tokenBackgroundColor
    }
    selectedBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = selectedTokenBackgroundColor
    }
    normalLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      typeface = tokenTypeface
      textSize = textSizePx
      color = tokenTextColor
    }
    selectedLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      typeface = tokenTypeface
      textSize = textSizePx
      color = selectedTokenTextColor
    }
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ResolvedStyle) return false
    return textSizePx == other.textSizePx &&
      lineHeightPx == other.lineHeightPx &&
      typeface == other.typeface &&
      tokenTypeface == other.tokenTypeface &&
      gravity == other.gravity &&
      textDirection == other.textDirection &&
      textColor == other.textColor &&
      placeholderColor == other.placeholderColor &&
      cursorColor == other.cursorColor &&
      selectionColor == other.selectionColor &&
      tokenTextColor == other.tokenTextColor &&
      tokenBackgroundColor == other.tokenBackgroundColor &&
      selectedTokenTextColor == other.selectedTokenTextColor &&
      selectedTokenBackgroundColor == other.selectedTokenBackgroundColor &&
      cornerRadiusPx == other.cornerRadiusPx &&
      paddingPx == other.paddingPx &&
      marginHorizontalPx == other.marginHorizontalPx &&
      insetTopPx == other.insetTopPx &&
      insetRightPx == other.insetRightPx &&
      insetBottomPx == other.insetBottomPx &&
      insetLeftPx == other.insetLeftPx
  }

  override fun hashCode(): Int {
    var result = textSizePx.hashCode()
    result = 31 * result + (lineHeightPx ?: 0)
    result = 31 * result + typeface.hashCode()
    result = 31 * result + tokenTypeface.hashCode()
    result = 31 * result + gravity
    result = 31 * result + textDirection
    result = 31 * result + (textColor ?: 0)
    result = 31 * result + (placeholderColor ?: 0)
    result = 31 * result + (cursorColor ?: 0)
    result = 31 * result + (selectionColor ?: 0)
    result = 31 * result + tokenTextColor
    result = 31 * result + tokenBackgroundColor
    result = 31 * result + selectedTokenTextColor
    result = 31 * result + selectedTokenBackgroundColor
    result = 31 * result + cornerRadiusPx.hashCode()
    result = 31 * result + paddingPx.hashCode()
    result = 31 * result + marginHorizontalPx.hashCode()
    result = 31 * result + insetTopPx
    result = 31 * result + insetRightPx
    result = 31 * result + insetBottomPx
    result = 31 * result + insetLeftPx
    return result
  }

  private companion object {
    const val DEFAULT_TOKEN_TEXT_COLOR = 0xFF1C64F2.toInt()
    const val DEFAULT_TOKEN_BG_COLOR = 0xFFE1EFFE.toInt()
    const val DEFAULT_SELECTED_TEXT_COLOR = 0xFFFFFFFF.toInt()
    const val DEFAULT_SELECTED_BG_COLOR = 0xFF1C64F2.toInt()

    fun dpToPxInt(dp: Double?, metrics: DisplayMetrics): Int {
      val safe = dp?.toFloat()?.takeIf { it > 0f } ?: return 0
      return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, safe, metrics).roundToInt()
    }

    fun resolveScaledPx(
      raw: Float,
      metrics: DisplayMetrics,
      allowFontScaling: Boolean,
      maxFontSizeMultiplier: Float,
    ): Float {
      val dpPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, raw, metrics)
      if (!allowFontScaling) return dpPx
      val spPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, raw, metrics)
      return if (maxFontSizeMultiplier >= 1f) {
        min(spPx, dpPx * maxFontSizeMultiplier)
      } else {
        spPx
      }
    }

    fun parseFontWeight(raw: String?): Int = when (raw) {
      "100" -> 100
      "200" -> 200
      "300" -> 300
      "400", "normal", null -> 400
      "500" -> 500
      "600" -> 600
      "700", "bold" -> 700
      "800" -> 800
      "900" -> 900
      else -> 400
    }

    fun resolveTypeface(context: Context, family: String?, weight: Int): Typeface {
      if (family != null) {
        return ReactFontManager.getInstance().getTypeface(family, Typeface.NORMAL, weight, context.assets)
      }
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        if (weight == 400) Typeface.DEFAULT else Typeface.create(Typeface.DEFAULT, weight, false)
      } else {
        if (weight >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      }
    }

    fun parseGravity(textAlign: String?): Int = when (textAlign) {
      "left" -> Gravity.TOP or Gravity.LEFT
      "right" -> Gravity.TOP or Gravity.RIGHT
      "center" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
      else -> Gravity.TOP or Gravity.START
    }

    fun parseTextDirection(writingDirection: String?): Int = when (writingDirection) {
      "ltr" -> View.TEXT_DIRECTION_LTR
      "rtl" -> View.TEXT_DIRECTION_RTL
      else -> View.TEXT_DIRECTION_INHERIT
    }
  }
}
