# API

## Install

Install the package alongside its `react-native-nitro-modules` peer dependency, then rebuild the native iOS and Android apps:

```sh
npm install @grego5/react-native-token-field react-native-nitro-modules
```

Requirements: React 19+, React Native 0.88+, Nitro Modules `^0.37.2`, iOS 16+, Android `minSdk` 24+.

## Basic usage

```tsx
import { useRef, useState } from 'react';
import { Button, View } from 'react-native';
import { TokenField, type Segment, type TokenFieldHandle } from '@grego5/react-native-token-field';

const INITIAL_VALUE: Segment[] = [
  { type: 'text', text: 'Hi ' },
  { type: 'token', id: 't1', label: 'Customer Name', data: 'customer.name' },
  { type: 'text', text: '!' },
];

export function TemplateScreen() {
  const fieldRef = useRef<TokenFieldHandle>(null);
  const [segments, setSegments] = useState<Segment[]>(INITIAL_VALUE);
  const [selectedId, setSelectedId] = useState<string | undefined>();

  return (
    <View>
      <TokenField
        ref={fieldRef}
        defaultValue={INITIAL_VALUE}
        placeholder="Write a message..."
        style={{ minHeight: 44, maxHeight: 160 }}
        onChange={setSegments}
        onTokenSelect={setSelectedId}
      />
      <Button
        title="+ Order #"
        onPress={() =>
          fieldRef.current?.insertToken({
            id: `tok-${Date.now()}`,
            label: 'Order #',
            data: 'order.number',
          })
        }
      />
      {selectedId ? (
        <Button title="Remove selected" onPress={() => fieldRef.current?.removeToken(selectedId)} />
      ) : null}
    </View>
  );
}
```

## Segments and tokens

```ts
export interface Token {
  id: string;
  label: string;
  data?: string;
}

export type Segment =
  | { type: 'text'; text: string }
  | ({ type: 'token' } & Token);
```

- **`data`**: opaque application string preserved across edits, copy, and paste. Identify a token's semantic meaning (such as a field key or serialized metadata) via `data`, not `id`.
- **Exact ID identity**: token IDs must be nonempty and unique within one field. IDs compare by exact UTF-16 code units on every platform, so `'\u00E9'` and `'e\u0301'` are distinct IDs.
- **New IDs on paste**: when a pasted token's ID already exists in the destination document (or repeats within the paste), native code assigns it a new UUID while keeping its `label` and `data`.
- **Normalization**: empty text segments are dropped, adjacent text segments are merged, and text segments may not contain `U+FFFC`.

## Uncontrolled model and command ordering

Native code owns the live document while the view is mounted (see [architecture](architecture.md)).

- **`defaultValue` is read once** on mount and does not emit `onChange`. Seed any mirrored React state from the `defaultValue` you passed. Never feed `onChange` back into `setValue`.
- **Methods enqueue work on the UI thread**: every mutating/control method on `TokenFieldHandle` returns `void` and posts its work to the native UI thread in call order. Returning from a method does not mean the edit has been applied yet. `getValue()` enqueues on the same UI-thread queue and resolves with the current normalized document after all preceding edits have run.
- **`onChange` observes document changes**, not individual commands. A no-op command emits nothing, and several commands may produce several events. Never wait for or count `onChange` calls to confirm a command.

## Props

`TokenFieldProps` extends `Omit<ViewProps, 'onFocus' | 'onBlur'>`. Default style values are defined in [architecture.md](architecture.md#default-styles).

| Prop | Type | Default | Description |
| --- | --- | --- | --- |
| `defaultValue` | `readonly Segment[]` | `[]` | Initial document read once on mount. Later changes are ignored. |
| `initialSelection` | `'start' \| 'end'` | `'end'` | Initial caret placement on mount (`'start'` keeps the field scrolled to the top; `'end'` places the caret at the end). Read once on mount. |
| `placeholder` | `string` | — | Placeholder text shown only when the document is empty. |
| `editable` | `boolean` | `true` | When `false`, blocks user edits only (see [Read-only mode](#read-only-mode)). |
| `allowFontScaling` | `boolean` | `true` | When `false`, disables system font scaling for `fontSize` and `lineHeight` on both platforms. |
| `maxFontSizeMultiplier` | `number` | `0` (uncapped) | Maximum font scale multiplier when `allowFontScaling` is `true` (`0` or unset = uncapped; otherwise `>= 1`). |
| `cursorColor` | `TokenFieldColor` | Platform default | Caret color. On Android, tints the cursor drawable (API 29+). On iOS, sets `UITextView.tintColor`. |
| `selectionColor` | `TokenFieldColor` | Platform default | Text selection highlight color. On iOS, used as `UITextView.tintColor` when `cursorColor` is unset. |
| `autoFocus` | `boolean` | `false` | Focuses the field on initial mount when `true`. |
| `scrollEnabled` | `boolean` | `true` | When `false`, disables internal vertical scrolling so an outer scroll view can handle drags. |
| `submitBehavior` | `'newline' \| 'blurAndSubmit' \| 'submit'` | `'newline'` | Controls the keyboard Return key: inserts a newline (`'newline'`), blurs and fires `onSubmitEditing` (`'blurAndSubmit'`), or keeps focus and fires `onSubmitEditing` (`'submit'`). |
| `returnKeyType` | `'default' \| 'done' \| 'go' \| 'next' \| 'search' \| 'send'` | `'default'` | Keyboard return key label. |
| `textStyle` | `TokenFieldTextStyle` | `fontSize: 16`, platform label/placeholder colors | Field typography and alignment: `fontSize`, `fontFamily`, `fontWeight`, `lineHeight`, `textAlign`, `writingDirection`, `color`, and `placeholderColor`. |
| `tokenStyle` | `TokenFieldTokenStyle` | `#1C64F2` on `#E1EFFE`, selected `#FFFFFF` on `#1C64F2`, `cornerRadius: 6`, `paddingHorizontal: 6`, `marginHorizontal: 2` | Pill colors, corner radius, horizontal padding, and outer horizontal margin (separates pills from the caret and adjacent text). Pill labels use the field font at medium weight. |
| `onChange` | `(value: Segment[]) => void` | — | Fired after every document change (user or method) with the full normalized document. |
| `onTokenSelect` | `(tokenId: string \| undefined, rect?: TokenFieldRect) => void` | — | Fired when a token is selected (`tokenId` and visible view-local `rect` `{ x, y, width, height }` in pt/dp, accounting for scroll offset) or selection clears (`undefined`). |
| `onFocus` | `() => void` | — | Fired when editing focus begins. |
| `onBlur` | `() => void` | — | Fired when editing focus ends. |
| `onSubmitEditing` | `() => void` | — | Fired when the user presses Return while `submitBehavior` is `'submit'` or `'blurAndSubmit'`. |
| `onContentSizeChange` | `(size: TokenFieldContentSize) => void` | — | Fired when measured content size (`{ width, height }` in display points) changes. |
| `ref` | `Ref<TokenFieldHandle>` | — | Imperative handle for mutating and controlling the field. |

### Colors

`TokenFieldColor` is a static color string accepted by React Native's `processColor` (hex, `rgb()`/`rgba()`, `hsl()`/`hsla()`, or named color). `PlatformColor` and `DynamicColorIOS` are not supported in v1 because the native bridge carries a fixed hex value. To follow dark mode, pass different color strings derived from the app's color scheme (for example via `useColorScheme()`).

### Read-only mode

Setting `editable={false}` blocks user edits only (typing, Backspace, dictation, paste, cut, drag/drop, and Writing Tools). Users can still select and copy text and tap tokens to select them. Imperative methods still edit the document and emit `onChange`, `insertToken` appends at the end without disturbing user text selection, and `focus()` does nothing. Switching `editable` to `false` while focused blurs the field first (`onBlur` fires once). `onFocus` and `onBlur` report editing focus only, never read-only text selection.

### Performance and listener cost

- Omit `onChange` when the app does not need live snapshots: native code then builds and sends none.
- When `style` sets an explicit `height` and `onContentSizeChange` is omitted, size events stay entirely native.
- Every `onChange` carries the whole document, so its cost scales with document size (see the [large-document measurement](validation.md#large-document-measurement)).

## Imperative methods (`TokenFieldHandle`)

| Method | Behavior and no-op cases |
| --- | --- |
| `focus()` | Focuses the field for editing. No-op when `editable` is `false`. |
| `blur()` | Ends editing focus and clears any text selection. |
| `setValue(value)` | Replaces the document, moves the caret to the end, and clears token selection. Throws synchronously for malformed tokens, `U+FFFC` in text, or duplicate IDs within `value`. |
| `insertToken(token)` | Inserts at the caret (replacing selected text), or at the end when there was never a caret or while `editable` is `false`. Throws synchronously for an empty `id` or `label`. If a token with the same ID already exists in the live document when the command runs, native code silently ignores it (no throw, no `onChange`). |
| `updateToken(token)` | Updates `label` and `data` of an existing token, preserving its selection state. Throws synchronously for an empty `id` or `label`. Unknown IDs and identical updates are silent no-ops. |
| `removeToken(id)` | Deletes the token with `id`. Unknown IDs are silent no-ops. |
| `selectToken(id)` | Selects the token with `id` (same rules as tapping it). Unknown IDs or already-selected IDs are silent no-ops. |
| `clearTokenSelection()` | Clears any selected token and emits `onTokenSelect(undefined)`. No-op when nothing is selected. |
| `getValue()` | Returns `Promise<Segment[]>` resolving with the live normalized document after all previously enqueued commands have run on the native UI thread. Rejects if the field is unmounted/dropped before completion. |
| `measureToken(id)` | Returns `Promise<TokenFieldRect \| undefined>` resolving with the token's visible view-local `{ x, y, width, height }` in pt/dp (accounting for scroll offset and RTL), or `undefined` if unknown or not yet laid out. Rejects if the field is unmounted/dropped before completion. |

A handle retained after unmount or hide is inert: cleanup severs the handle's command link so its `void` methods do nothing, `getValue()` and `measureToken()` reject, no prop callback fires after teardown, and the retained handle does not keep the native view alive (while the component keeps its internal native ref across hide/reveal cycles until unmount).

## Sizing and padding

Standard `style` padding props (`padding`, `paddingVertical`, `paddingHorizontal`, `paddingTop`/`Right`/`Bottom`/`Left`, `paddingStart`/`End`) are forwarded as native inner content insets (`textContainerInset` on iOS, `ScrollView` padding with `clipToPadding = false` on Android) so text has breathing room at rest and scrolls through the padded area to the border edge without clipping.

- When `style.height` is omitted, the wrapper automatically applies the measured height from `onContentSizeChange` (including vertical padding), and Yoga clamps it using `style.minHeight` and `style.maxHeight`. Content taller than `maxHeight` scrolls internally.
- When `style.height` is set explicitly, auto-height is disabled.

## Clipboard behavior and limits

- Copy and cut inside the app preserve tokens through an in-process cache keyed by a per-copy nonce written alongside the plain text (not by text equality).
- Text copied outside the app—even if identical to a token's label—pastes as plain text.
- Android's "Paste as plain text" pastes plain labels without clearing the cache.
- Keyboard clipboard suggestion bars (such as Gboard's clipboard chip) commit plain text through the input connection and arrive as plain labels.

## Templates

The library does not parse or emit placeholder syntax. Applications that use `TokenField` for message templates serialize segments in app code, as in [`example/TextTemplateEditor.tsx`](../example/TextTemplateEditor.tsx):

```ts
import type { Segment } from '@grego5/react-native-token-field';

export function toTemplateString(value: readonly Segment[]): string {
  return value
    .map((segment) => (segment.type === 'text' ? segment.text : `{{${segment.data ?? ''}}}`))
    .join('');
}
```
