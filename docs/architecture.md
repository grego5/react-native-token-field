# Architecture

React Native Token Field is a Nitro Modules hybrid view (`TokenField`) that renders a multiline text input whose document mixes free text with atomic, tappable pill tokens.

## Document ownership and uncontrolled model

- Native code owns the live document while the view is mounted.
- Following React Native `TextInput`'s `defaultValue`, the field is uncontrolled: `defaultValue` is read once before the first layout (later prop changes are ignored), `onChange` observes document changes, and the application mutates the document only through imperative methods (`setValue`, `insertToken`, `updateToken`, `removeToken`).
- This design avoids a JS/native echo loop and caret jumps during typing.
- Rendering the initial `defaultValue` does not emit `onChange`. Applications seed any mirrored state from the `defaultValue` they passed.

## Platform token representation

- Each token occupies exactly one Unicode Object Replacement Character (`U+FFFC`) in the platform text buffer:
  - **iOS** (`ios/HybridTokenField.swift`): an `NSTextAttachment` (`TokenAttachment`) inside a `UITextView`.
  - **Android** (`android/src/main/java/com/margelo/nitro/tokenfield/HybridTokenField.kt`, JNI registration in `android/src/main/cpp/OnLoad.cpp`): a `ReplacementSpan` (`TokenSpan`) inside an `EditText`.
- Tokens are atomic: the caret cannot enter a token, and pressing Backspace deletes the token as a whole.
- Neither JS nor native code parses placeholder syntax; the document crosses the boundary as structured segments.

## Segment contract and normalization

- Because Nitro variants cannot hold literal values, each segment crosses the native boundary as a flat struct:
  ```ts
  { text?: string; token?: { id: string; label: string; data?: string } }
  ```
  with exactly one field set.
- The public React wrapper maps between this flat struct and the public `{ type: 'text', text } | { type: 'token', token }` union. Native code never sees literal unions.
- Normalized segment invariants:
  - No empty text segments (`text === ''`).
  - No adjacent text segments (consecutive text is merged).
  - `text` never contains `U+FFFC`.

## Token ID identity and duplicate insert

- Token IDs are compared by exact UTF-16 code units on every platform, so `'\u00E9'` and `'e\u0301'` are distinct IDs.
  - Kotlin and JS `==` already compare exact UTF-16 code units.
  - Swift `String ==` uses canonical equivalence, so iOS code must compare token IDs and change-detection strings using `.utf16`.
- Only native code checks a newly inserted token against the live document. Calling `insertToken` with an ID already present in the document when the command runs is a silent no-op (no `onChange`, no error).
- The JS wrapper validates only token shape and duplicate IDs within a single document array passed to it.

## Command ordering and `onChange` semantics

- All mutating/control imperative methods (`focus`, `blur`, `setValue`, `insertToken`, `updateToken`, `removeToken`, `selectToken`, `clearTokenSelection`) return `void` and only enqueue work. `getValue()` and `measureToken(id)` enqueue on the same UI-thread FIFO queue and return `Promise`s resolving once preceding commands have run (rejecting if the view is unmounted/dropped first).
- Native code queues every command to the main/UI thread (`DispatchQueue.main.async` on iOS, `Handler(Looper.getMainLooper()).post` on Android) so calls apply in call order. Returning from a method does not mean the edit has been applied yet.
- React Native applies view props on the UI thread and generated bindings invoke `afterUpdate()` after a prop batch. Commands queued before the first `afterUpdate()` run after it on the main queue. Even so, if a command runs before `defaultValue` has been rendered, native code renders `defaultValue` first so the command applies to it.
- `onChange` observes document changes and is not a per-command acknowledgement:
  - Every document change—whether from user input or a method—emits one `onChange` with the full normalized document.
  - A no-op command (duplicate `insertToken`, unknown ID in `updateToken`/`removeToken`, identical `updateToken`, unchanged `setValue`) emits nothing.
  - Several commands may produce several events; apps must not count events to match commands.
- Duplicate suppression (`lastEmitted`) exists solely to skip emitting an `onChange` whose snapshot equals the previous emitted snapshot. Command decisions (duplicate-insert checks, ID lookups, selection clearing) always read the live text buffer, never `lastEmitted`.

## Optional events

- Events cost nothing when no listener is attached. The wrapper enables a native callback only when needed:
  - `onChange` only when the app provided it.
  - `onContentSizeChange` only when auto-height is active or the app provided it.
- Because Fabric sends `null` when an optional prop is removed and Nitro 0.37.2's `std::optional` / function-prop converters only treat `undefined` as absent, the wrapper sends explicit empty sentinels (`{ f: undefined }` for disabled callbacks, `{}` for omitted style/inset objects, `''` for `placeholder` / `cursorColor` / `selectionColor`, `true` for `editable` / `allowFontScaling` / `scrollEnabled`, `0` for `maxFontSizeMultiplier`, `'end'` for `initialSelection`, `'newline'` for `submitBehavior`, `'default'` for `returnKeyType`) rather than removing props.
- When `onChange` is unset, native code builds no document snapshot, sends nothing, and drops `lastEmitted`. When `onChange` transitions from unset to set (observed in `afterUpdate()`), native code seeds `lastEmitted` from the current document without emitting, so the next real change emits and an unchanged document still emits nothing.
- Selection clearing never depends on `onChange`: when an edit deletes the selected token, native code detects it by looking up the selected ID in the live text buffer.
- When `onContentSizeChange` is unset, native code does not measure for reporting and sends nothing. When it transitions from unset to set, native code forgets the last reported size and measures once so the new listener receives the current size.

## Selection rules

- Tapping a token selects it and emits `onTokenSelect({ tokenId, rect })`, where `rect` is the pill's visible view-local bounds in pt/dp (accounting for scroll offset and RTL).
- Tapping the already-selected token emits nothing.
- When the field has editing focus, tapping a token moves the caret to just after the token. A token tap never changes focus.
- Selection clears, emitting `onTokenSelect({})`, when:
  - the caret or text selection moves by any other means,
  - the selected token is deleted,
  - `setValue` is called, or
  - `clearTokenSelection` is called.
- `selectToken(id)` behaves like a tap; unknown IDs are ignored.

## Read-only behavior (`editable={false}`)

- `editable` defaults to `true`. Setting `editable={false}` blocks user edits only: typing, Backspace, dictation, paste, cut, drag/drop, and Writing Tools are blocked.
- Users can still select and copy text and tap tokens to select them.
- Imperative methods still apply and emit as usual. `insertToken` always appends at the end and leaves any user text selection untouched.
- `focus()` does nothing (no keyboard, no `onFocus`). `blur()` still ends focus and clears any text selection.
- Switching `editable` to `false` while the field has editing focus ends focus first, firing `onBlur` once and hiding the keyboard.
- `onFocus` and `onBlur` report editing focus only, and always in pairs. Selecting text in a read-only field does not emit `onFocus` or `onBlur`.

## Drop lifecycle and unmount

- Unmount is terminal for a mount on both sides of the bridge.
- **Native (`onDropView`)**:
  - Sets `dropped = true` on the main thread (iOS hops to the main thread if called off it). Never resets `dropped`.
  - Sets every callback property to `nil` / `null`.
  - Removes observers and listeners, and cancels posted layout/measure tasks (`removeCallbacks` on Android).
  - Every queued command block begins with `guard !dropped` (iOS) / `if (dropped) return` (Android).
  - iOS view recycling stays disabled (`HybridTokenField` must not conform to Nitro's `RecyclableView`, so generated `isTokenFieldRecyclable()` returns `false`).
- **JS wrapper**:
  - Stores the native handle received from `hybridRef` for the component's mounted lifetime, including when React hides and reveals a mounted tree (`<Activity mode="hidden">` or `Suspense` / `react-freeze`) without remounting the host view.
  - Builds each imperative `TokenFieldHandle` per layout-effect activation around a small link object. On cleanup (hide or unmount), the wrapper marks the mount inactive, clears pending commands immediately, and severs the link (`enqueue = null`) so any retained handle becomes inert and does not keep the native view alive.
  - Drops any callback already dispatched by Nitro while inactive or after unmount so no prop callback runs after unmount.
- Native code invokes callbacks only from the main thread and never after drop. Because Nitro dispatches JS callbacks asynchronously, events arrive after native state has already updated.

## Clipboard cache and write identity

- Copy and cut inside the app preserve tokens via an in-process cache keyed by write identity rather than copied text.
- Each copy writes a fresh nonce alongside the plain text:
  - **iOS**: in the same pasteboard item.
  - **Android**: in `ClipDescription` extras.
- Paste restores tokens from the cache only when a cache entry exists and the clipboard's non-null nonce matches it. Any other clipboard content pastes as plain text, even if the plain text is identical.
- If a pasted token's ID already exists in the destination document, native code assigns it a new UUID. Applications should identify a token's semantic meaning via `data`, not `id`.

## Auto-height flow

- Standard `style` padding props (`padding*`) are extracted by the JS wrapper (stripped from Fabric's `style` to avoid double-application) and passed natively as `contentInset` (`UITextView.textContainerInset` on iOS, `TokenScrollContainer` `ScrollView` padding with `clipToPadding = false` on Android). Native code measures content size in display points (including `contentInset`) and reports it via `onContentSizeChange`.
- The JS wrapper applies the reported height to the view style, and Yoga clamps it with the application's `minHeight` and `maxHeight`.

## Default styles

Style colors are static strings (`TokenFieldColor`) converted to hex RGB/RGBA (`#RRGGBB` or `#RRGGBBAA`) by the wrapper. `PlatformColor` and `DynamicColorIOS` are not supported in v1.

| Property | Default |
| --- | --- |
| `allowFontScaling` | `true` |
| `maxFontSizeMultiplier` | `0` (uncapped) |
| `cursorColor` | Platform default caret color (`UITextView.tintColor` on iOS, `textCursorDrawable` on Android API 29+) |
| `selectionColor` | Platform default selection color (`UITextView.tintColor` fallback on iOS, `EditText.highlightColor` on Android) |
| `textStyle.fontSize` | `16` (points on iOS, sp/dp on Android; scaled by system text size when `allowFontScaling` is `true`) |
| `textStyle.fontFamily` | Platform default system font (`UIFont.systemFont` on iOS, `Typeface.DEFAULT` on Android; custom fonts resolved via `UIFont` / `ReactFontManager`) |
| `textStyle.fontWeight` | `'normal'` (`400`) |
| `textStyle.lineHeight` | Platform default line height (scaled with `fontSize` when set) |
| `textStyle.textAlign` | `'auto'` (`.natural` on iOS, `Gravity.START` on Android) |
| `textStyle.writingDirection` | `'auto'` (`.natural` on iOS, `TEXT_DIRECTION_INHERIT` on Android) |
| `textStyle.color` | Platform default label color (`UIColor.label` on iOS, `EditText` default text color on Android) |
| `textStyle.placeholderColor` | Platform default placeholder color (`UIColor.placeholderText` on iOS, `EditText` default hint color on Android) |
| `tokenStyle.textColor` | `#1C64F2` |
| `tokenStyle.backgroundColor` | `#E1EFFE` |
| `tokenStyle.selectedTextColor` | `#FFFFFF` |
| `tokenStyle.selectedBackgroundColor` | `#1C64F2` |
| `tokenStyle.cornerRadius` | `6` |
| `tokenStyle.paddingHorizontal` | `6` |
| `tokenStyle.marginHorizontal` | `2` (outer horizontal margin on each side of the pill in pt/dp) |
| Pill label font | Field font at medium weight (or heavier if `textStyle.fontWeight` exceeds medium) |
