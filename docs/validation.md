# Validation

## Local checks

Standalone validation harnesses and scripts live in `lab/`; local build and test outputs go under `lab/build/` (gitignored).

From the repository root:

```sh
npm run nitrogen
npm run nitrogen   # second run should report no changes
npm run typecheck
node lab/test/segments.test.ts
```

Standalone Swift document tests (Windows or macOS with `swiftc`):

```powershell
New-Item -ItemType Directory -Force -Path lab/build/swift-tests | Out-Null
swiftc ios/TokenDocument.swift lab/test/TokenDocumentTest.swift -o lab/build/swift-tests/TokenDocumentTest.exe
.\lab\build\swift-tests\TokenDocumentTest.exe
```

Android library compile and JVM unit tests (refresh the installed local package in `example/` first):

```powershell
Remove-Item -Recurse -Force example\node_modules\react-native-token-field -ErrorAction SilentlyContinue
npm --prefix example install --install-links
npm --prefix example run typecheck
npm --prefix example run android:prebuild
.\example\android\gradlew.bat -p example\android :react-native-token-field:assembleDebug :react-native-token-field:testDebugUnitTest
```

## Example app setup

Start Metro from `example/`:

```sh
npm run start
```

- **Android**: refresh the local package (`npm install --install-links`), then `npm run android:prebuild` and `npm run android:debug` (or `npx expo run:android`).
- **iOS** (macOS / Xcode required): refresh the local package (`npm install --install-links`), then `npx expo prebuild --platform ios --no-install` and `npx expo run:ios`.

## Runtime checklist

Run against the example app (`example/App.tsx`).

### Document, rendering, and methods
- [ ] (iOS) Pills render on the baseline and wrap with text across lines.
- [ ] (Android) Pills render on the baseline and wrap with text across lines.
- [ ] (iOS) Insert, update, remove, and `setValue` each emit one `onChange`.
- [ ] (Android) Insert, update, remove, and `setValue` each emit one `onChange`.
- [ ] (iOS) Caret steps over a pill in one move; Backspace deletes a pill whole; text typed right after a pill is plain.
- [ ] (Android) Caret steps over a pill in one move; Backspace deletes a pill whole; text typed right after a pill is plain.
- [ ] (iOS) Field grows to `maxHeight`, then scrolls internally inside the parent `ScrollView`.
- [ ] (Android) Field grows to `maxHeight`, then scrolls internally inside the parent `ScrollView`.
- [ ] (iOS) Placeholder shows only when the field is empty.
- [ ] (Android) Hint shows only when the field is empty.
- [ ] (iOS) `Insert duplicate ID` is a silent no-op (no throw, no `onChange`).
- [ ] (Android) `Insert duplicate ID` is a silent no-op (no throw, no `onChange`).
- [ ] (iOS) `Remove and reinsert` in the same tick logs two `onChange` events and places the token at the caret.
- [ ] (Android) `Remove and reinsert` in the same tick logs two `onChange` events and places the token at the caret.
- [ ] (iOS) `Unmount after command` emits nothing from the unmounted mount and does not crash; `Mount` restores working buttons under StrictMode.
- [ ] (Android) `Unmount after command` emits nothing from the unmounted mount with no crash or exception in `adb logcat`; `Mount` restores working buttons under StrictMode.
- [ ] (iOS) `Remount and insert` (command issued before `hybridRef` arrives) applies after `defaultValue` and logs one `onChange`; the first button press after remount works.
- [ ] (Android) `Remount and insert` (command issued before `hybridRef` arrives) applies after `defaultValue` and logs one `onChange`; the first button press after remount works.
- [ ] (iOS) Toggling `Activity: Hidden` then `Visible` keeps the mounted native view working: toolbar inserts and method buttons continue to apply after reveal.
- [ ] (Android) Toggling `Activity: Hidden` then `Visible` keeps the mounted native view working: toolbar inserts and method buttons continue to apply after reveal.

### Read-only mode and optional listeners
- [ ] (iOS) `Editable` off blocks typing, paste, and cut; `Focus` shows no keyboard and logs no `onFocus`; methods still edit; `+ <label>` appends without disturbing text selection; turning `Editable` off while focused logs one `onBlur`; turning `Editable` back on during a read-only text selection clears that selection cleanly so the next editing focus reports `onFocus`; long-pressing a pill in read-only mode does not show an unwanted image preview/share menu.
- [ ] (Android) `Editable` off blocks typing, paste, cut, and Backspace; `Focus` shows no keyboard and logs no `onFocus`; long-press text selection logs no `onFocus`; methods still edit; `+ <label>` appends; turning `Editable` off while focused logs one `onBlur` and hides the keyboard; turning `Editable` back on during a read-only text selection clears focus cleanly so the next editing focus reports `onFocus`.
- [ ] (iOS) `Listeners` off logs no `onChange` or `onContentSizeChange`; deleting a selected pill still logs `onTokenSelect({})`; turning `Listeners` on logs nothing until the next edit.
- [ ] (Android) `Listeners` off logs no `onChange` or `onContentSizeChange`; deleting a selected pill still logs `onTokenSelect({})`; turning `Listeners` on logs nothing until the next edit.
- [ ] (iOS) Toggling `Fixed height` on then off returns immediately to content height without waiting for an edit.
- [ ] (Android) Toggling `Fixed height` on then off returns immediately to content height without waiting for an edit.

### Selection and taps
- [ ] (iOS) Tapping a pill selects it; tapping another moves selection; tapping the same pill again logs nothing; in a focused field the caret lands after the pill; tapping text clears selection with no added delay.
- [ ] (Android) Tapping a pill selects it; tapping another moves selection; tapping the same pill again logs nothing; in a focused field the caret lands after the pill; tapping text clears selection; dragging from a pill scrolls without selecting.
- [ ] (iOS) `Select first token`, toolbar field updates, `Remove`, and `Done` work; read-only field selects on tap without showing the keyboard.
- [ ] (Android) `Select first token`, toolbar field updates, `Remove`, and `Done` work; read-only field selects on tap without showing the keyboard.

### Clipboard, input, and system features
- [ ] (iOS) Copy/cut/paste of mixed text and pills restores pills with new IDs (including from the read-only field to the editor).
- [ ] (Android) Copy/cut/paste of mixed text and pills restores pills with new IDs (including from the read-only field to the editor); "Paste as plain text" pastes plain labels.
- [ ] (iOS) Identical-text overwrite (copy pill `Name`, copy plain `Name` in Notes, paste) pastes plain text `Name`.
- [ ] (Android) Identical-text overwrite (copy pill `Name`, copy plain `Name` in Chrome, paste) pastes plain text `Name`.
- [ ] (iOS) Fresh-launch paste of ordinary text before any field copy pastes plain text.
- [ ] (Android) Fresh-launch paste of ordinary text before any field copy pastes plain text.
- [ ] (iOS) Immediate paste right after copying a pill restores the pill (nonce check, not `changeCount` timing); switching to Notes without copying and returning still restores the pill.
- [ ] (Android) Backward selection (Shift+Left on hardware keyboard) with insert, copy, cut, and paste matches the visible selection.
- [ ] (iOS) Text drag and drop is disabled; Writing Tools is not offered on iOS 18+; Dynamic Type Larger Text resizes text and pills live; marked Japanese kana commits before `insertToken`.
- [ ] (Android) Drag and drop from another app is refused; Gboard (and Samsung Keyboard if available) autocorrect, swipe typing, voice typing, held Backspace across pills, and `insertToken` while composing work cleanly.

### Unit-tested cross-platform fixture
- [x] Composed `'\u00E9'` and decomposed `'e\u0301'` token IDs remain distinct across JS (`lab/test/segments.test.ts`), Swift (`lab/test/TokenDocumentTest.swift`), and Kotlin (`android/src/test/java/com/margelo/nitro/tokenfield/TokenDocumentTest.kt`).

## Large-document measurement

Procedure (run in a release build on one physical device per platform):

1. Build release:
   - iOS: `npx expo run:ios --configuration Release`
   - Android: `npx expo run:android --variant release`
2. Tap `Large document` (~300 tokens, ~20,000 characters across 200 lines).
3. Open the React Native performance monitor and type steadily for 30 seconds in the middle of the document, once with `Listeners` on and once with `Listeners` off.
4. Record the device, JS/UI frame rates, and whether keystrokes visibly lag.

Status: **Not run** (no physical iOS or Android devices were available in this environment).

## Recorded coverage and known gaps

### What ran
- **Host environment**: Windows.
- **Bindings & TypeScript**: `npm run nitrogen` (verified idempotent on second run), `npm run typecheck`, `npm --prefix example run typecheck`, and `node lab/test/segments.test.ts` all passed.
- **Swift unit tests**: `swiftc ios/TokenDocument.swift lab/test/TokenDocumentTest.swift` compiled and passed on Windows.
- **Android library build & JVM unit tests**: `expo prebuild --platform android --no-install` and `.\example\android\gradlew.bat -p example\android :react-native-token-field:assembleDebug :react-native-token-field:testDebugUnitTest` built the C++ bindings, Kotlin sources, and AAR, and passed all JUnit tests in `TokenDocumentTest.kt`.

### What did not run
- **iOS pod compilation and simulator/device checks**: not run (requires macOS / Xcode).
- **Android emulator/device runtime checks and keyboard matrix** (Gboard, Samsung Keyboard): not run.
- **Large-document release performance measurement**: not run.

### Known gaps
- **Dynamic color objects**: `PlatformColor` and `DynamicColorIOS` are not supported in v1; only static `TokenFieldColor` strings are supported.
- **Screen readers**: VoiceOver (iOS) and TalkBack (Android) announcements for `TokenAttachment` / `TokenSpan` pills have not been verified or customized.
- **Right-to-left (RTL) hit testing**: Android `tokenAt` adjusts pill bounds with `Layout.isRtlCharAt`, and iOS uses `firstRect(for:)`, but neither platform has been verified on-device with RTL or mixed BiDi text.
- **Keyboard clipboard suggestions**: Android IME clipboard chips (such as Gboard's clipboard bar) bypass `onTextContextMenuItem` and insert plain text labels.
- **On-device keyboard matrix**: Gboard, Samsung Keyboard, and iOS Japanese kana / Writing Tools runtime checks remain pending physical device testing.
