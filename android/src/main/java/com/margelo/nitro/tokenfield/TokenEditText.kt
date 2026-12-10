package com.margelo.nitro.tokenfield

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import android.text.InputType
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.method.KeyListener
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

internal class TokenEditText(context: Context) : EditText(context) {
  companion object {
    const val DEFAULT_INPUT_TYPE: Int =
      InputType.TYPE_CLASS_TEXT or
        InputType.TYPE_TEXT_FLAG_MULTI_LINE or
        InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
  }

  private val defaultTextColors: ColorStateList = textColors
  private val defaultHintTextColors: ColorStateList = hintTextColors
  private val defaultHighlightColor: Int = highlightColor
  private var defaultCursorDrawable: Drawable? = null
  private val measureFontMetrics: Paint.FontMetrics = Paint.FontMetrics()
  private val defaultKeyListener: KeyListener?
  private val touchSlopSq: Float = run {
    val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    slop * slop
  }

  private var measurePending = false
  private val measureTask = Runnable { measureContentSize() }

  private var lastReportedWidth: Double? = null
  private var lastReportedHeight: Double? = null

  private var pendingTokenId: String? = null
  private var downX: Float = 0f
  private var downY: Float = 0f
  private var downTime: Long = 0L

  var scrollContainer: TokenScrollContainer? = null
  var applying: Boolean = false
  var isEditableMode: Boolean = true
    private set
  var useEnterAction: Boolean = false
  private var released: Boolean = false

  inline fun withApplying(block: () -> Unit) {
    val wasApplying = applying
    applying = true
    try {
      block()
    } finally {
      applying = wasApplying
    }
  }

  var onTokenTap: ((id: String, start: Int) -> Unit)? = null
  var onSelectionChange: ((selStart: Int, selEnd: Int) -> Unit)? = null
  var onPasteParts: ((parts: List<DocumentPart>, start: Int, end: Int) -> Unit)? = null

  var onContentSize: ((widthDp: Double, heightDp: Double) -> Unit)? = null
    set(value) {
      field = value
      lastReportedWidth = null
      lastReportedHeight = null
      if (value != null && !released) {
        scheduleMeasure()
      } else {
        cancelMeasure()
      }
    }

  init {
    background = null
    setPadding(0, 0, 0, 0)
    gravity = Gravity.TOP or Gravity.START
    inputType = DEFAULT_INPUT_TYPE
    defaultKeyListener = keyListener
    isVerticalScrollBarEnabled = false
    includeFontPadding = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
    }
  }

  fun setEditableMode(editable: Boolean) {
    isEditableMode = editable
    if (editable) {
      keyListener = defaultKeyListener
      inputType = DEFAULT_INPUT_TYPE
      showSoftInputOnFocus = true
      isCursorVisible = true
    } else {
      keyListener = null
      showSoftInputOnFocus = false
      isCursorVisible = false
    }
  }

  override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
    val connection = super.onCreateInputConnection(outAttrs)
    if (useEnterAction) {
      outAttrs.imeOptions = outAttrs.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION.inv()
    }
    return connection
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    if (!released && onContentSize != null) {
      scheduleMeasure()
    }
  }

  fun scheduleMeasure() {
    if (released || onContentSize == null || measurePending) return
    measurePending = true
    post(measureTask)
  }

  private fun cancelMeasure() {
    if (!measurePending) return
    measurePending = false
    removeCallbacks(measureTask)
  }

  private fun measureContentSize() {
    measurePending = false
    if (released) return
    val callback = onContentSize ?: return
    if (width <= 0) return
    val availWidth = width - totalPaddingLeft - totalPaddingRight
    if (availWidth <= 0) return

    val container = scrollContainer
    val outerVerticalInset = (container?.paddingTop ?: 0) + (container?.paddingBottom ?: 0)
    var heightPx = (layout?.height ?: 0) + totalPaddingTop + totalPaddingBottom + outerVerticalInset
    if (length() == 0 && !hint.isNullOrEmpty()) {
      val hintLayout = StaticLayout.Builder
        .obtain(hint, 0, hint.length, paint, availWidth)
        .setIncludePad(false)
        .setLineSpacing(lineSpacingExtra, lineSpacingMultiplier)
        .build()
      heightPx = max(heightPx, hintLayout.height + totalPaddingTop + totalPaddingBottom + outerVerticalInset)
    }

    val density = resources.displayMetrics.density.toDouble()
    val reportedWidthPx = container?.width?.takeIf { it > 0 } ?: width
    val widthDp = reportedWidthPx / density
    val heightDp = heightPx / density
    if (widthDp != lastReportedWidth || heightDp != lastReportedHeight) {
      lastReportedWidth = widthDp
      lastReportedHeight = heightDp
      callback(widthDp, heightDp)
    }
  }

  private class SpanEntry(val span: TokenSpan, val start: Int, val end: Int)

  private fun appendNormalizedText(out: ArrayList<DocumentPart>, raw: String) {
    val cleaned = TokenDocument.stripObjectReplacement(raw)
    if (cleaned.isEmpty()) return
    val prev = out.lastOrNull()
    if (prev is DocumentPart.Text) {
      out[out.lastIndex] = DocumentPart.Text(prev.text + cleaned)
    } else {
      out.add(DocumentPart.Text(cleaned))
    }
  }

  fun parts(start: Int = 0, end: Int = length()): List<DocumentPart> {
    val editable = text ?: return emptyList()
    val clampedStart = start.coerceIn(0, editable.length)
    val clampedEnd = end.coerceIn(clampedStart, editable.length)
    if (clampedStart == clampedEnd) return emptyList()

    val spans = editable.getSpans(clampedStart, clampedEnd, TokenSpan::class.java)
    if (spans.isEmpty()) {
      val out = ArrayList<DocumentPart>(1)
      appendNormalizedText(out, editable.subSequence(clampedStart, clampedEnd).toString())
      return out
    }

    val entries = ArrayList<SpanEntry>(spans.size)
    for (span in spans) {
      val spanStart = editable.getSpanStart(span)
      val spanEnd = editable.getSpanEnd(span)
      if (spanStart >= clampedStart && spanEnd <= clampedEnd && spanEnd > spanStart) {
        entries.add(SpanEntry(span, spanStart, spanEnd))
      }
    }
    if (entries.size > 1) {
      entries.sortBy { it.start }
    }

    val out = ArrayList<DocumentPart>(entries.size * 2 + 1)
    var cursor = clampedStart
    for (entry in entries) {
      if (entry.start < cursor) continue
      if (entry.start > cursor) {
        appendNormalizedText(out, editable.subSequence(cursor, entry.start).toString())
      }
      out.add(DocumentPart.Token(entry.span.id, entry.span.label, entry.span.data))
      cursor = entry.end
    }
    if (cursor < clampedEnd) {
      appendNormalizedText(out, editable.subSequence(cursor, clampedEnd).toString())
    }
    return out
  }

  fun tokenText(part: DocumentPart.Token, style: ResolvedStyle): SpannableString {
    val span = TokenSpan(part.id, part.label, part.data, selected = false, resolvedStyle = style)
    return SpannableString(TokenDocument.OBJECT_CHAR.toString()).apply {
      setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
  }

  fun buildSpannable(
    parts: List<DocumentPart>,
    style: ResolvedStyle,
  ): SpannableStringBuilder {
    val builder = SpannableStringBuilder()
    for (part in parts) {
      when (part) {
        is DocumentPart.Text -> builder.append(part.text)
        is DocumentPart.Token -> {
          val pos = builder.length
          builder.append(TokenDocument.OBJECT_CHAR)
          val span = TokenSpan(part.id, part.label, part.data, selected = false, resolvedStyle = style)
          builder.setSpan(span, pos, pos + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
      }
    }
    return builder
  }

  fun applyBaseStyle(style: ResolvedStyle) {
    typeface = style.typeface
    setTextSize(TypedValue.COMPLEX_UNIT_PX, style.textSizePx)
    gravity = style.gravity
    textDirection = style.textDirection
    if (style.lineHeightPx != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        setLineHeight(style.lineHeightPx)
      } else {
        val fontHeight = paint.getFontMetricsInt(null)
        setLineSpacing(max(0f, (style.lineHeightPx - fontHeight).toFloat()), 1f)
      }
    } else {
      setLineSpacing(0f, 1f)
    }
    if (style.textColor != null) {
      setTextColor(style.textColor)
    } else {
      setTextColor(defaultTextColors)
    }
    if (style.placeholderColor != null) {
      setHintTextColor(style.placeholderColor)
    } else {
      setHintTextColor(defaultHintTextColors)
    }
    highlightColor = style.selectionColor ?: defaultHighlightColor
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      if (style.cursorColor != null) {
        if (defaultCursorDrawable == null) {
          defaultCursorDrawable = textCursorDrawable
        }
        val base = defaultCursorDrawable ?: textCursorDrawable
        val tinted = base?.constantState?.newDrawable()?.mutate() ?: base?.mutate()
        if (tinted != null) {
          tinted.setTint(style.cursorColor)
          textCursorDrawable = tinted
        }
      } else if (defaultCursorDrawable != null) {
        textCursorDrawable = defaultCursorDrawable
      }
    }
  }

  fun render(parts: List<DocumentPart>, style: ResolvedStyle) {
    applyBaseStyle(style)
    val builder = buildSpannable(parts, style)
    withApplying {
      setText(builder)
    }
  }

  fun restyle(style: ResolvedStyle) {
    applyBaseStyle(style)
    val editable = text ?: return
    val spans = editable.getSpans(0, editable.length, TokenSpan::class.java)
    withApplying {
      for (old in spans) {
        val start = editable.getSpanStart(old)
        val end = editable.getSpanEnd(old)
        if (start >= 0 && end > start) {
          editable.removeSpan(old)
          val replacement = TokenSpan(old.id, old.label, old.data, old.selected, style)
          editable.setSpan(replacement, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
      }
    }
    requestLayout()
    scheduleMeasure()
  }

  fun replaceToken(oldSpan: TokenSpan, range: IntRange, replacement: TokenSpan) {
    val editable = text ?: return
    withApplying {
      editable.removeSpan(oldSpan)
      editable.setSpan(replacement, range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
  }

  fun replaceToken(id: String, build: (TokenSpan) -> TokenSpan): Boolean {
    val (oldSpan, range) = findSpan(id) ?: return false
    replaceToken(oldSpan, range, build(oldSpan))
    return true
  }

  fun findSpan(id: String): Pair<TokenSpan, IntRange>? {
    val editable = text ?: return null
    val spans = editable.getSpans(0, editable.length, TokenSpan::class.java)
    for (span in spans) {
      if (span.id == id) {
        val start = editable.getSpanStart(span)
        val end = editable.getSpanEnd(span)
        if (start >= 0 && end > start) {
          return span to (start until end)
        }
      }
    }
    return null
  }

  fun allTokenIds(excludeStart: Int, excludeEnd: Int): Set<String> {
    val editable = text ?: return HashSet()
    val spans = editable.getSpans(0, editable.length, TokenSpan::class.java)
    val ids = HashSet<String>(spans.size)
    for (span in spans) {
      val spanStart = editable.getSpanStart(span)
      val spanEnd = editable.getSpanEnd(span)
      if (excludeEnd > excludeStart && spanStart < excludeEnd && spanEnd > excludeStart) {
        continue
      }
      ids.add(span.id)
    }
    return ids
  }

  /** Ordered selection range (`first` inclusive, `last + 1` exclusive), or null when no selection. */
  fun selectedRange(): IntRange? {
    val s = selectionStart
    val e = selectionEnd
    if (s < 0 || e < 0) return null
    return min(s, e) until max(s, e)
  }

  fun tokenRectDp(span: TokenSpan, start: Int): TokenFieldRect? {
    val currentLayout = layout ?: return null
    val editable = text ?: return null
    if (start < 0 || start >= editable.length) return null

    val container = scrollContainer
    val line = currentLayout.getLineForOffset(start)
    val anchorX = currentLayout.getPrimaryHorizontal(start) + totalPaddingLeft - scrollX
    val spanWidth = span.getSize(paint, editable, start, start + 1, null)
    val spanLeft = if (currentLayout.isRtlCharAt(start)) anchorX - spanWidth else anchorX
    val pillLeft = spanLeft + span.marginPx + left - (container?.scrollX ?: 0)
    val baseline = currentLayout.getLineBaseline(line) + totalPaddingTop - scrollY + top - (container?.scrollY ?: 0)
    paint.getFontMetrics(measureFontMetrics)
    val topPx = baseline + measureFontMetrics.ascent
    val bottomPx = baseline + measureFontMetrics.descent

    val density = resources.displayMetrics.density.toDouble()
    return TokenFieldRect(
      x = pillLeft / density,
      y = topPx / density,
      width = span.pillWidth / density,
      height = (bottomPx - topPx) / density,
    )
  }

  fun tokenAt(x: Float, y: Float): Pair<TokenSpan, Int>? {
    val currentLayout = layout ?: return null
    val editable = text ?: return null
    if (editable.isEmpty()) return null

    val offset = getOffsetForPosition(x, y)
    val slopPx = 2f * resources.displayMetrics.density
    val candidates = intArrayOf(offset - 1, offset)

    for (candidate in candidates) {
      if (candidate < 0 || candidate >= editable.length) continue
      val span = editable
        .getSpans(candidate, candidate + 1, TokenSpan::class.java)
        .firstOrNull { editable.getSpanStart(it) == candidate }
        ?: continue

      val line = currentLayout.getLineForOffset(candidate)
      val anchorX = currentLayout.getPrimaryHorizontal(candidate) + totalPaddingLeft - scrollX
      val pillWidth = span.getSize(paint, editable, candidate, candidate + 1, null)
      val left = if (currentLayout.isRtlCharAt(candidate)) anchorX - pillWidth else anchorX
      val right = left + pillWidth
      val top = currentLayout.getLineTop(line) + totalPaddingTop - scrollY
      val bottom = currentLayout.getLineBottom(line) + totalPaddingTop - scrollY

      if (x >= left - slopPx && x <= right + slopPx && y >= top - slopPx && y <= bottom + slopPx) {
        return span to candidate
      }
    }

    return null
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    val container = scrollContainer
    if (released) {
      if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
        container?.endNativeGesture(event)
      }
      return super.onTouchEvent(event)
    }

    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        val hit = tokenAt(event.x, event.y)
        pendingTokenId = hit?.first?.id
        if (pendingTokenId != null) {
          container?.startNativeGesture(event)
        }
        downX = event.x
        downY = event.y
        downTime = SystemClock.uptimeMillis()
        return super.onTouchEvent(event)
      }
      MotionEvent.ACTION_MOVE -> {
        if (pendingTokenId != null) {
          val dx = event.x - downX
          val dy = event.y - downY
          if (dx * dx + dy * dy > touchSlopSq) {
            pendingTokenId = null
          }
        }
        return super.onTouchEvent(event)
      }
      MotionEvent.ACTION_UP -> {
        container?.endNativeGesture(event)
        val expectedId = pendingTokenId
        pendingTokenId = null
        val elapsed = SystemClock.uptimeMillis() - downTime
        if (expectedId != null && elapsed < ViewConfiguration.getLongPressTimeout()) {
          val hit = tokenAt(event.x, event.y)
          if (hit != null && hit.first.id == expectedId) {
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.onTouchEvent(cancel)
            cancel.recycle()
            performClick()
            onTokenTap?.invoke(hit.first.id, hit.second)
            return true
          }
        }
        return super.onTouchEvent(event)
      }
      MotionEvent.ACTION_CANCEL -> {
        if (container != null && !container.isScrollingDrag) {
          container.endNativeGesture(event)
        }
        pendingTokenId = null
        return super.onTouchEvent(event)
      }
      else -> return super.onTouchEvent(event)
    }
  }

  override fun performClick(): Boolean = super.performClick()

  override fun onSelectionChanged(selStart: Int, selEnd: Int) {
    super.onSelectionChanged(selStart, selEnd)
    if (!released && !applying) {
      onSelectionChange?.invoke(selStart, selEnd)
    }
  }

  override fun onDragEvent(event: DragEvent?): Boolean = false

  private fun pastePlainText(clip: ClipData, start: Int, end: Int) {
    val text = clip.getItemAt(0)?.coerceToText(context)?.toString() ?: return
    val cleaned = TokenDocument.stripObjectReplacement(text)
    editableText.replace(start, end, cleaned)
    setSelection((start + cleaned.length).coerceIn(0, length()))
  }

  override fun onTextContextMenuItem(id: Int): Boolean {
    when (id) {
      android.R.id.copy, android.R.id.cut -> {
        val range = selectedRange()
        if (range == null || range.isEmpty()) {
          return super.onTextContextMenuItem(id)
        }
        val start = range.first
        val end = range.last + 1
        if (id == android.R.id.cut && !isEditableMode) {
          return true
        }
        val selectedParts = parts(start, end)
        val plain = TokenDocument.plainText(selectedParts)
        val nonce = UUID.randomUUID().toString()
        val clip = ClipData.newPlainText(null, plain)
        clip.description.extras = PersistableBundle().apply {
          putString(TokenClipboard.NONCE_KEY, nonce)
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(clip)
        TokenClipboard.entry = TokenClipboard.Entry(nonce, selectedParts)
        if (id == android.R.id.cut) {
          editableText.delete(start, end)
        }
        return true
      }

      android.R.id.paste, android.R.id.pasteAsPlainText -> {
        if (!isEditableMode) return true
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip ?: return true
        val range = selectedRange()
        val start = range?.first ?: length()
        val end = if (range != null) range.last + 1 else length()

        if (id == android.R.id.paste) {
          val entry = TokenClipboard.entry
          val nonce = clip.description.extras?.getString(TokenClipboard.NONCE_KEY)
          if (entry != null && nonce != null && nonce == entry.nonce) {
            onPasteParts?.invoke(entry.parts, start, end)
            return true
          }
          TokenClipboard.entry = null
        }

        pastePlainText(clip, start, end)
        return true
      }

      else -> return super.onTextContextMenuItem(id)
    }
  }

  fun release() {
    released = true
    pendingTokenId = null
    cancelMeasure()
    onContentSize = null
    onTokenTap = null
    onSelectionChange = null
    onPasteParts = null
    scrollContainer = null
  }
}
