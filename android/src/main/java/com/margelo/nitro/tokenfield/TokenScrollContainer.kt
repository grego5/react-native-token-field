package com.margelo.nitro.tokenfield

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.ScrollView
import com.facebook.react.uimanager.events.NativeGestureUtil

internal class TokenScrollContainer(
  context: Context,
  val editText: TokenEditText,
) : ScrollView(context) {
  private var layoutPending = false
  private val layoutTask = Runnable { layoutInPlace() }
  private var released = false
  private var nativeGestureActive = false
  var isScrollingDrag: Boolean = false
    private set

  var scrollEnabled: Boolean = true
    set(value) {
      if (field == value) return
      field = value
      isVerticalScrollBarEnabled = value
      if (!value && scrollY != 0) {
        super.scrollTo(scrollX, 0)
      }
    }

  init {
    clipToPadding = false
    isFillViewport = true
    isVerticalScrollBarEnabled = true
    isScrollbarFadingEnabled = true
    overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
    addView(
      editText,
      LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
    )
  }

  fun applyContentInset(style: ResolvedStyle) {
    if (
      paddingLeft != style.insetLeftPx ||
      paddingTop != style.insetTopPx ||
      paddingRight != style.insetRightPx ||
      paddingBottom != style.insetBottomPx
    ) {
      setPadding(style.insetLeftPx, style.insetTopPx, style.insetRightPx, style.insetBottomPx)
      requestLayout()
    }
  }

  fun startNativeGesture(event: MotionEvent) {
    if (nativeGestureActive) return
    nativeGestureActive = true
    NativeGestureUtil.notifyNativeGestureStarted(this, event)
  }

  fun endNativeGesture(event: MotionEvent) {
    if (!nativeGestureActive) return
    nativeGestureActive = false
    NativeGestureUtil.notifyNativeGestureEnded(this, event)
  }

  override fun canScrollVertically(direction: Int): Boolean =
    scrollEnabled && super.canScrollVertically(direction)

  override fun scrollTo(x: Int, y: Int) {
    super.scrollTo(x, if (scrollEnabled) y else 0)
  }

  override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
    if (released) {
      if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
        isScrollingDrag = false
        endNativeGesture(ev)
      }
      return false
    }
    when (ev.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        isScrollingDrag = false
        endNativeGesture(ev)
        if (scrollEnabled && (canScrollVertically(1) || canScrollVertically(-1))) {
          parent?.requestDisallowInterceptTouchEvent(true)
        }
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        isScrollingDrag = false
        parent?.requestDisallowInterceptTouchEvent(false)
      }
    }
    if (!scrollEnabled) return false
    val intercepted = super.onInterceptTouchEvent(ev)
    if (intercepted) {
      isScrollingDrag = true
      startNativeGesture(ev)
    }
    return intercepted
  }

  override fun onTouchEvent(ev: MotionEvent): Boolean {
    if (released) {
      if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
        isScrollingDrag = false
        endNativeGesture(ev)
      }
      return false
    }
    if (!scrollEnabled) return false
    val handled = super.onTouchEvent(ev)
    if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
      isScrollingDrag = false
      parent?.requestDisallowInterceptTouchEvent(false)
      endNativeGesture(ev)
    }
    return handled
  }

  override fun requestLayout() {
    super.requestLayout()
    if (released || layoutPending || !isAttachedToWindow) return
    layoutPending = true
    post(layoutTask)
  }

  private fun cancelLayout() {
    if (!layoutPending) return
    layoutPending = false
    removeCallbacks(layoutTask)
  }

  private fun layoutInPlace() {
    cancelLayout()
    if (released || width <= 0 || height <= 0) return
    measure(
      MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
    )
    layout(left, top, right, bottom)
  }

  override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
    super.onLayout(changed, l, t, r, b)
    if (!released) {
      editText.scheduleMeasure()
    }
  }

  fun release() {
    released = true
    cancelLayout()
    editText.release()
  }
}
