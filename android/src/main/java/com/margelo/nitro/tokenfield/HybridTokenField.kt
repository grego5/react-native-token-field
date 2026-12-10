package com.margelo.nitro.tokenfield

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.annotation.Keep
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.Promise

@Keep
class HybridTokenField @JvmOverloads constructor(
  private val reactContext: ThemedReactContext? = null,
) : HybridTokenFieldSpec() {
  private val main = Handler(Looper.getMainLooper())
  private var container: TokenScrollContainer? = null
  private var editText: TokenEditText? = null
  private var style: ResolvedStyle? = null
  private var styleDirty = true
  private var initialized = false
  @Volatile private var dropped = false
  private val pendingPromises = ArrayList<Promise<*>>()
  private var lastEmitted: List<DocumentPart>? = null
  private var hasCaret = false
  private var focusReported = false
  private var selectedTokenId: String? = null
  private var contentSizeSubscribed = false

  override var defaultValue: Array<TokenFieldSegment>? = null
  override var initialSelection: String? = null
  override var placeholder: String? = null
  override var editable: Boolean? = null
  override var allowFontScaling: Boolean? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var maxFontSizeMultiplier: Double? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var cursorColor: String? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var selectionColor: String? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var scrollEnabled: Boolean? = null
  override var submitBehavior: String? = null
  override var returnKeyType: String? = null
  override var contentInset: TokenFieldContentInset? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var textStyle: TokenFieldTextStyle? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var tokenStyle: TokenFieldTokenStyle? = null
    set(value) {
      field = value
      styleDirty = true
    }
  override var onChange: ((value: Array<TokenFieldSegment>) -> Unit)? = null
  override var onTokenSelect: ((selection: TokenFieldSelection) -> Unit)? = null
  override var onFocus: (() -> Unit)? = null
  override var onBlur: (() -> Unit)? = null
  override var onSubmitEditing: (() -> Unit)? = null
  override var onContentSizeChange: ((size: TokenFieldContentSize) -> Unit)? = null

  private val textWatcher = object : TextWatcher {
    private var lastChangeStart = 0
    private var lastChangeCount = 0

    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
      lastChangeStart = start
      lastChangeCount = count
    }
    override fun afterTextChanged(s: Editable?) {
      val changeStart = lastChangeStart
      val changeCount = lastChangeCount
      lastChangeStart = 0
      lastChangeCount = 0
      if (dropped) return
      val field = editText ?: return
      if (field.applying) return

      if (s != null && changeCount > 0) {
        val scanStart = changeStart.coerceIn(0, s.length)
        val scanEnd = (changeStart + changeCount).coerceIn(scanStart, s.length)
        var orphanIndexes: ArrayList<Int>? = null
        for (i in scanStart until scanEnd) {
          if (s[i] == TokenDocument.OBJECT_CHAR) {
            val spans = s.getSpans(i, i + 1, TokenSpan::class.java)
            if (spans.isEmpty()) {
              if (orphanIndexes == null) orphanIndexes = ArrayList()
              orphanIndexes.add(i)
            }
          }
        }
        if (orphanIndexes != null) {
          field.withApplying {
            for (i in orphanIndexes.indices.reversed()) {
              val idx = orphanIndexes[i]
              s.delete(idx, idx + 1)
            }
          }
        }
      }

      documentChanged()
      field.scheduleMeasure()
    }
  }

  private val focusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
    if (dropped) return@OnFocusChangeListener
    val field = editText ?: return@OnFocusChangeListener
    if (hasFocus) {
      if (field.isEditableMode) {
        if (field.selectedRange() != null) {
          hasCaret = true
        }
        if (!focusReported) {
          focusReported = true
          onFocus?.invoke()
        }
      }
    } else {
      if (focusReported) {
        focusReported = false
        onBlur?.invoke()
      }
    }
  }

  override val view: View
    get() {
      getOrCreateEditText()
      return checkNotNull(container)
    }

  private fun getOrCreateEditText(): TokenEditText {
    editText?.let { return it }
    val context = checkNotNull(reactContext) { "TokenField must be mounted by React Native" }
    return TokenEditText(context).also { field ->
      val scrollContainer = TokenScrollContainer(context, field)
      field.scrollContainer = scrollContainer
      container = scrollContainer
      field.addTextChangedListener(textWatcher)
      field.onFocusChangeListener = focusChangeListener
      field.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_NULL || actionId == EditorInfo.IME_ACTION_NONE) {
          return@setOnEditorActionListener false
        }
        handleEditorAction(field)
      }
      field.setOnKeyListener { _, keyCode, event ->
        if (keyCode != KeyEvent.KEYCODE_ENTER || event == null || event.isShiftPressed) {
          return@setOnKeyListener false
        }
        val behavior = submitBehavior ?: "newline"
        if (behavior != "blurAndSubmit" && behavior != "submit") {
          return@setOnKeyListener false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
          handleSubmitIfEnabled(field)
        }
        true
      }
      field.onSelectionChange = { _, _ ->
        if (!dropped) {
          if (field.hasFocus()) {
            hasCaret = true
          }
          clearSelection()
        }
      }
      field.onTokenTap = { id, start ->
        if (!dropped) {
          select(id, start)
        }
      }
      field.onPasteParts = { parts, start, end ->
        handlePasteParts(parts, start, end)
      }
      editText = field
    }
  }

  private fun resolveStyle(field: TokenEditText): ResolvedStyle {
    val resolved = ResolvedStyle(
      context = field.context,
      textStyle = textStyle,
      tokenStyle = tokenStyle,
      allowFontScaling = allowFontScaling ?: true,
      maxFontSizeMultiplier = maxFontSizeMultiplier ?: 0.0,
      cursorColor = cursorColor,
      selectionColor = selectionColor,
      contentInset = contentInset,
    )
    style = resolved
    styleDirty = false
    return resolved
  }

  private fun requireStyle(): ResolvedStyle = checkNotNull(style)

  private fun ensureInitialized(field: TokenEditText) {
    if (initialized) return
    val currentStyle = if (styleDirty || style == null) resolveStyle(field) else style!!
    initialized = true
    val initialParts = mapSegmentsToParts(defaultValue)
    container?.applyContentInset(currentStyle)
    field.render(initialParts, currentStyle)
    field.withApplying {
      if (initialSelection == "start") {
        field.setSelection(0)
        container?.scrollTo(0, 0)
      } else {
        field.setSelection(field.length())
      }
    }
    field.scheduleMeasure()
    if (onChange != null) {
      lastEmitted = field.parts()
    }
  }

  private fun applyDocumentEdit(
    field: TokenEditText,
    restartInput: Boolean = false,
    block: () -> Unit,
  ) {
    field.withApplying(block)
    documentChanged()
    field.scheduleMeasure()
    if (restartInput && field.hasFocus()) {
      inputMethodManager(field)?.restartInput(field)
    }
  }

  override fun afterUpdate() {
    if (dropped) return
    val field = getOrCreateEditText()

    var styleChanged = false
    val currentStyle = if (styleDirty || style == null) {
      val previous = style
      val next = resolveStyle(field)
      styleChanged = !initialized || next != previous
      next
    } else {
      style!!
    }

    if (!initialized) {
      ensureInitialized(field)
    } else if (styleChanged) {
      container?.applyContentInset(currentStyle)
      field.restyle(currentStyle)
    }

    if ((field.hint?.toString() ?: "") != (placeholder ?: "")) {
      field.hint = placeholder
    }

    val nextEditable = editable ?: true
    if (nextEditable != field.isEditableMode) {
      if (field.hasFocus()) {
        field.clearFocus()
        hideKeyboard(field)
      }
      field.setEditableMode(nextEditable)
    }

    container?.scrollEnabled = scrollEnabled ?: true

    val behavior = submitBehavior ?: "newline"
    val submitsOnReturn = behavior == "blurAndSubmit" || behavior == "submit"
    val nextUseEnterAction = submitsOnReturn || (returnKeyType != null && returnKeyType != "default")
    val nextImeOptions = parseImeOptions(returnKeyType, submitsOnReturn)
    if (field.imeOptions != nextImeOptions || field.useEnterAction != nextUseEnterAction) {
      field.imeOptions = nextImeOptions
      field.useEnterAction = nextUseEnterAction
      if (field.hasFocus()) {
        inputMethodManager(field)?.restartInput(field)
      }
    }

    if (onChange == null) {
      lastEmitted = null
    } else if (lastEmitted == null) {
      lastEmitted = field.parts()
    }

    val shouldSubscribeSize = onContentSizeChange != null
    if (shouldSubscribeSize != contentSizeSubscribed) {
      contentSizeSubscribed = shouldSubscribeSize
      field.onContentSize = if (shouldSubscribeSize) {
        { widthDp, heightDp ->
          if (!dropped) {
            onContentSizeChange?.invoke(TokenFieldContentSize(widthDp, heightDp))
          }
        }
      } else {
        null
      }
    }
  }

  override fun onDropView() {
    val unsettled = synchronized(pendingPromises) {
      if (dropped) return
      dropped = true
      val copy = pendingPromises.toList()
      pendingPromises.clear()
      copy
    }
    for (promise in unsettled) {
      promise.reject(IllegalStateException("TokenField view has been dropped"))
    }
    main.removeCallbacksAndMessages(null)
    val field = editText
    if (field != null) {
      field.removeTextChangedListener(textWatcher)
      field.onFocusChangeListener = null
      field.setOnEditorActionListener(null)
      field.setOnKeyListener(null)
      if (field.hasFocus()) {
        field.clearFocus()
      }
      hideKeyboard(field)
    }
    container?.release()
    if (container == null) {
      field?.release()
    }
    onChange = null
    onTokenSelect = null
    onFocus = null
    onBlur = null
    onSubmitEditing = null
    onContentSizeChange = null
    lastEmitted = null
    selectedTokenId = null
    contentSizeSubscribed = false
  }

  // MARK: - Imperative methods

  override fun focus() {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      if (!field.isEditableMode) return@post
      val preserveStart = !hasCaret && initialSelection == "start"
      if (field.requestFocus()) {
        if (preserveStart) {
          // ArrowKeyMovementMethod.onTakeFocus jumps to length() if layout is still null.
          field.withApplying {
            field.setSelection(0)
            container?.scrollTo(0, 0)
          }
        }
        inputMethodManager(field)?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
      }
    }
  }

  override fun blur() {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      field.clearFocus()
      hideKeyboard(field)
    }
  }

  override fun setValue(value: Array<TokenFieldSegment>) {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      clearSelection()
      val currentStyle = requireStyle()
      val parts = mapSegmentsToParts(value)
      applyDocumentEdit(field) {
        field.render(parts, currentStyle)
        field.setSelection(field.length())
      }
    }
  }

  override fun insertToken(token: TokenFieldToken) {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      if (field.findSpan(token.id) != null) return@post

      field.clearComposingText()
      val editableText = field.editableText ?: return@post
      val range = if (field.isEditableMode && hasCaret) field.selectedRange() else null
      val start = range?.first ?: editableText.length
      val end = if (range != null) range.last + 1 else editableText.length

      val part = DocumentPart.Token(token.id, token.label, token.data)
      val replacement = field.tokenText(part, requireStyle())

      applyDocumentEdit(field, restartInput = true) {
        editableText.replace(start, end, replacement)
        if (field.isEditableMode) {
          field.setSelection(start + 1)
        }
      }
    }
  }

  override fun updateToken(token: TokenFieldToken) {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      val (oldSpan, range) = field.findSpan(token.id) ?: return@post
      val updated = TokenSpan(token.id, token.label, token.data, oldSpan.selected, requireStyle())

      applyDocumentEdit(field) {
        field.replaceToken(oldSpan, range, updated)
        field.requestLayout()
      }
    }
  }

  override fun removeToken(id: String) {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      val range = field.findSpan(id)?.second ?: return@post
      val editableText = field.editableText ?: return@post

      applyDocumentEdit(field) {
        editableText.delete(range.first, range.last + 1)
      }
    }
  }

  override fun selectToken(id: String) {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      val range = field.findSpan(id)?.second ?: return@post
      select(id, range.first)
    }
  }

  override fun clearTokenSelection() {
    main.post {
      if (dropped) return@post
      val field = getOrCreateEditText()
      ensureInitialized(field)
      clearSelection()
    }
  }

  private fun <T> queryField(read: (TokenEditText) -> T): Promise<T> {
    val promise = Promise<T>()
    synchronized(pendingPromises) {
      if (dropped) {
        promise.reject(IllegalStateException("TokenField view has been dropped"))
        return promise
      }
      pendingPromises.add(promise)
    }
    main.post {
      val removed = synchronized(pendingPromises) { pendingPromises.remove(promise) }
      if (!removed) return@post
      if (dropped) {
        promise.reject(IllegalStateException("TokenField view has been dropped"))
        return@post
      }
      val field = getOrCreateEditText()
      ensureInitialized(field)
      promise.resolve(read(field))
    }
    return promise
  }

  override fun getValue(): Promise<Array<TokenFieldSegment>> =
    queryField { field -> mapPartsToSegments(field.parts()) }

  override fun measureToken(id: String): Promise<TokenFieldRect?> =
    queryField { field ->
      field.findSpan(id)?.let { (span, range) -> field.tokenRectDp(span, range.first) }
    }

  // MARK: - Selection

  private fun setSelected(id: String?) {
    val previousId = selectedTokenId
    selectedTokenId = id
    val field = editText ?: return
    val currentStyle = requireStyle()

    if (previousId != null) {
      field.replaceToken(previousId) { old ->
        TokenSpan(old.id, old.label, old.data, false, currentStyle)
      }
    }
    if (id != null) {
      field.replaceToken(id) { old ->
        TokenSpan(old.id, old.label, old.data, true, currentStyle)
      }
    }
    field.invalidate()
  }

  private fun select(id: String, start: Int) {
    if (selectedTokenId == id) return
    setSelected(id)
    val field = editText
    if (field != null && field.isEditableMode && field.hasFocus()) {
      field.withApplying {
        field.setSelection((start + 1).coerceIn(0, field.length()))
      }
    }
    onTokenSelect?.let { listener ->
      val rect = field?.findSpan(id)?.let { (span, range) -> field.tokenRectDp(span, range.first) }
      listener(TokenFieldSelection(id, rect))
    }
  }

  private fun clearSelection() {
    if (selectedTokenId == null) return
    setSelected(null)
    onTokenSelect?.invoke(TokenFieldSelection(null, null))
  }

  // MARK: - Paste

  private fun handlePasteParts(parts: List<DocumentPart>, start: Int, end: Int) {
    if (dropped) return
    val field = editText ?: return
    if (!field.isEditableMode) return
    ensureInitialized(field)
    val currentStyle = requireStyle()
    val editableText = field.editableText ?: return

    field.clearComposingText()
    val clampedStart = start.coerceIn(0, editableText.length)
    val clampedEnd = end.coerceIn(clampedStart, editableText.length)
    val renamed = TokenDocument.renameConflictingTokens(
      parts = parts,
      existingIds = field.allTokenIds(clampedStart, clampedEnd),
    )
    val replacement = field.buildSpannable(renamed, currentStyle)

    applyDocumentEdit(field, restartInput = true) {
      editableText.replace(clampedStart, clampedEnd, replacement)
      field.setSelection(clampedStart + replacement.length)
    }
  }

  // MARK: - Change detection & helpers

  private fun documentChanged() {
    if (dropped) return
    val field = editText ?: return

    val selected = selectedTokenId
    val listener = onChange
    if (listener == null) {
      if (selected != null && field.findSpan(selected) == null) {
        selectedTokenId = null
        onTokenSelect?.invoke(TokenFieldSelection(null, null))
      }
      return
    }

    val current = field.parts()
    if (selected != null && current.none { it is DocumentPart.Token && it.id == selected }) {
      selectedTokenId = null
      onTokenSelect?.invoke(TokenFieldSelection(null, null))
    }
    if (current != lastEmitted) {
      lastEmitted = current
      listener(mapPartsToSegments(current))
    }
  }

  private fun handleEditorAction(field: TokenEditText): Boolean {
    if (dropped || !field.isEditableMode) return true
    if (handleSubmitIfEnabled(field)) return true
    val editableText = field.editableText ?: return true
    val range = field.selectedRange()
    val start = range?.first ?: editableText.length
    val end = if (range != null) range.last + 1 else editableText.length
    editableText.replace(start, end, "\n")
    field.setSelection(start + 1)
    return true
  }

  private fun handleSubmitIfEnabled(field: TokenEditText): Boolean {
    if (dropped || !field.isEditableMode) return false
    val behavior = submitBehavior ?: "newline"
    if (behavior != "blurAndSubmit" && behavior != "submit") return false
    if (behavior == "blurAndSubmit") {
      field.clearFocus()
      hideKeyboard(field)
    }
    onSubmitEditing?.invoke()
    return true
  }

  private fun parseImeOptions(raw: String?, submitsOnReturn: Boolean): Int = when (raw) {
    "done" -> EditorInfo.IME_ACTION_DONE
    "go" -> EditorInfo.IME_ACTION_GO
    "next" -> EditorInfo.IME_ACTION_NEXT
    "search" -> EditorInfo.IME_ACTION_SEARCH
    "send" -> EditorInfo.IME_ACTION_SEND
    else -> if (submitsOnReturn) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_UNSPECIFIED
  }

  private fun inputMethodManager(field: View): InputMethodManager? =
    field.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

  private fun hideKeyboard(field: View) {
    inputMethodManager(field)?.hideSoftInputFromWindow(field.windowToken, 0)
  }

  private fun mapSegmentsToParts(segments: Array<TokenFieldSegment>?): List<DocumentPart> {
    if (segments == null || segments.isEmpty()) return emptyList()
    val parts = ArrayList<DocumentPart>(segments.size)
    for (segment in segments) {
      val hasText = segment.text != null
      val hasToken = segment.token != null
      if (hasText == hasToken) continue
      if (hasText) {
        parts.add(DocumentPart.Text(segment.text!!))
      } else {
        val token = segment.token!!
        parts.add(DocumentPart.Token(token.id, token.label, token.data))
      }
    }
    return TokenDocument.normalize(parts)
  }

  private fun mapPartsToSegments(parts: List<DocumentPart>): Array<TokenFieldSegment> =
    Array(parts.size) { index ->
      when (val part = parts[index]) {
        is DocumentPart.Text -> TokenFieldSegment(text = part.text, token = null)
        is DocumentPart.Token -> TokenFieldSegment(
          text = null,
          token = TokenFieldToken(id = part.id, label = part.label, data = part.data),
        )
      }
    }
}
