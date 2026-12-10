import { useImperativeHandle, useLayoutEffect, useMemo, useRef, useState, type ComponentProps, type Ref } from 'react';
import { I18nManager, processColor, StyleSheet, type HostComponent, type ViewProps, type ViewStyle } from 'react-native';
import { callback, getHostComponent } from 'react-native-nitro-modules';
import viewConfig from '../nitrogen/generated/shared/json/TokenFieldConfig.json';
import type {
  TokenFieldContentInset as NativeTokenFieldContentInset,
  TokenFieldContentSize,
  TokenFieldMethods as NativeTokenFieldMethods,
  TokenFieldProps as NativeTokenFieldProps,
  TokenFieldRect,
  TokenFieldSegment,
  TokenFieldSelection,
  TokenFieldTextStyle as NativeTokenFieldTextStyle,
  TokenFieldTokenStyle as NativeTokenFieldTokenStyle,
} from './TokenField.nitro';
import { fromNativeSegments, toNativeSegments, validateToken, type Segment, type Token } from './segments';

export type { Segment, Token } from './segments';
export type { TokenFieldContentSize, TokenFieldRect } from './TokenField.nitro';

/**
 * A static color string accepted by React Native's `processColor` (hex, `rgb()`/`rgba()`,
 * `hsl()`/`hsla()`, or a named color). `PlatformColor` and `DynamicColorIOS` are not supported
 * in v1 because the native bridge carries one fixed hex value.
 */
export type TokenFieldColor = string;

export type TokenFieldTextAlign = 'auto' | 'left' | 'right' | 'center';
export type TokenFieldWritingDirection = 'auto' | 'ltr' | 'rtl';
export type TokenFieldSubmitBehavior = 'newline' | 'blurAndSubmit' | 'submit';
export type TokenFieldReturnKeyType = 'default' | 'done' | 'go' | 'next' | 'search' | 'send';
export type TokenFieldInitialSelection = 'start' | 'end';
export type TokenFieldFontWeight =
  | 'normal'
  | 'bold'
  | '100'
  | '200'
  | '300'
  | '400'
  | '500'
  | '600'
  | '700'
  | '800'
  | '900';

export interface TokenFieldTextStyle {
  /** Points on iOS and sp/dp on Android. Scaled by system text size when `allowFontScaling` is true. */
  fontSize?: number;
  fontFamily?: string;
  fontWeight?: TokenFieldFontWeight;
  /** Points on iOS and sp/dp on Android. Scaled with `fontSize` when `allowFontScaling` is true. */
  lineHeight?: number;
  textAlign?: TokenFieldTextAlign;
  writingDirection?: TokenFieldWritingDirection;
  color?: TokenFieldColor;
  placeholderColor?: TokenFieldColor;
}

export interface TokenFieldTokenStyle {
  textColor?: TokenFieldColor;
  backgroundColor?: TokenFieldColor;
  selectedTextColor?: TokenFieldColor;
  selectedBackgroundColor?: TokenFieldColor;
  cornerRadius?: number;
  paddingHorizontal?: number;
  /** Outer horizontal margin on each side of the pill in pt/dp. Defaults to 2. */
  marginHorizontal?: number;
}

export interface TokenFieldProps extends Omit<ViewProps, 'onFocus' | 'onBlur'> {
  /**
   * Initial document read once on mount. Later changes to `defaultValue` are ignored.
   * Rendering `defaultValue` does not emit `onChange`, so apps mirroring the document should
   * seed their state from the `defaultValue` they passed.
   */
  defaultValue?: readonly Segment[];
  /**
   * Initial caret placement on mount: `'start'` (keeps the field scrolled to the top) or `'end'`
   * (default). Read once on mount.
   */
  initialSelection?: TokenFieldInitialSelection;
  placeholder?: string;
  /**
   * Defaults to `true`. `false` blocks user edits only: imperative methods still edit the
   * document, `insertToken` appends at the end, `focus()` does nothing, token taps still
   * select, and text can still be selected and copied.
   */
  editable?: boolean;
  /** Defaults to `true`. `false` disables system font scaling on both platforms. */
  allowFontScaling?: boolean;
  /** Maximum font scale multiplier when `allowFontScaling` is `true`. `0` or unset means uncapped. */
  maxFontSizeMultiplier?: number;
  /** Caret color. On iOS, controls `UITextView.tintColor` together with `selectionColor`. */
  cursorColor?: TokenFieldColor;
  /** Text selection highlight color. On iOS, used as `UITextView.tintColor` when `cursorColor` is unset. */
  selectionColor?: TokenFieldColor;
  /** Focuses the field on initial mount when `true`. */
  autoFocus?: boolean;
  /** Defaults to `true`. `false` disables internal vertical scrolling. */
  scrollEnabled?: boolean;
  /** Controls Return key behavior: `'newline'` (default), `'blurAndSubmit'`, or `'submit'`. */
  submitBehavior?: TokenFieldSubmitBehavior;
  /** Keyboard return key label: `'default'`, `'done'`, `'go'`, `'next'`, `'search'`, or `'send'`. */
  returnKeyType?: TokenFieldReturnKeyType;
  textStyle?: TokenFieldTextStyle;
  tokenStyle?: TokenFieldTokenStyle;
  /**
   * Observes document changes and is not a per-command acknowledgement. A command that leaves
   * the document unchanged emits nothing, and the initial `defaultValue` emits nothing.
   */
  onChange?: (value: Segment[]) => void;
  /** Fired when a token is selected (`tokenId` + visible view-local `rect` in pt/dp) or selection clears (`undefined`). */
  onTokenSelect?: (tokenId: string | undefined, rect?: TokenFieldRect) => void;
  /** Editing focus only. Text selection in a read-only field does not report focus. */
  onFocus?: () => void;
  onBlur?: () => void;
  /** Fired when the user presses Return while `submitBehavior` is `'submit'` or `'blurAndSubmit'`. */
  onSubmitEditing?: () => void;
  onContentSizeChange?: (size: TokenFieldContentSize) => void;
  ref?: Ref<TokenFieldHandle>;
}

/**
 * Imperative methods for mutating and controlling a mounted `TokenField`.
 *
 * Every method only enqueues work on the native UI thread in call order; returning does not
 * mean the edit has been applied.
 */
export interface TokenFieldHandle {
  /** Focuses the field for editing. Does nothing while `editable` is `false`. */
  focus(): void;
  blur(): void;
  /** Replaces the document. The caret moves to the end and any token selection clears. */
  setValue(value: readonly Segment[]): void;
  /**
   * Inserts a token at the caret (replacing selected text), or at the end when there was never
   * a caret. While `editable` is `false`, always appends at the end and leaves user text
   * selection untouched. If a token with the same ID is already present when the command runs,
   * native code ignores the insert silently.
   */
  insertToken(token: Token): void;
  /** Updates the label and data of an existing token. Unknown IDs are ignored. */
  updateToken(token: Token): void;
  removeToken(id: string): void;
  selectToken(id: string): void;
  clearTokenSelection(): void;
  /**
   * Resolves with the current normalized document after any previously enqueued imperative
   * mutations have run on the native UI thread.
   */
  getValue(): Promise<Segment[]>;
  /**
   * Resolves with the token's visible view-local bounds in pt/dp (accounting for scroll offset),
   * or `undefined` if the token is not found or the field has not laid out yet.
   */
  measureToken(id: string): Promise<TokenFieldRect | undefined>;
}

const RawNativeTokenField = getHostComponent<NativeTokenFieldProps, NativeTokenFieldMethods>(
  'TokenField',
  () => viewConfig,
);

// Fabric sends null when an optional prop is removed. Nitro 0.37.2's
// std::optional converter only accepts undefined (not null), and its function-prop
// unwrapper expects an object, so always send explicit empty/default values.
const DISABLED_CALLBACK = { f: undefined };
const EMPTY_CONTENT_INSET: NativeTokenFieldContentInset = {};
const EMPTY_TEXT_STYLE: NativeTokenFieldTextStyle = {};
const EMPTY_TOKEN_STYLE: NativeTokenFieldTokenStyle = {};

// React Native's ViewProps declares onFocus/onBlur as event handlers, which intersects with
// Nitro's wrapped callback props on HostComponent. Re-declare those two props with Nitro's wrapper.
type NativeTokenFieldHostProps = Omit<ComponentProps<typeof RawNativeTokenField>, 'onFocus' | 'onBlur'> & {
  onFocus?: ReturnType<typeof callback<() => void>> | typeof DISABLED_CALLBACK;
  onBlur?: ReturnType<typeof callback<() => void>> | typeof DISABLED_CALLBACK;
};

const NativeTokenField = RawNativeTokenField as unknown as HostComponent<NativeTokenFieldHostProps>;

type NativeCommand = (target: NativeTokenFieldMethods) => void;
type PendingCommand = { run: NativeCommand; cancel?: () => void };
type CommandLink = { enqueue: ((run: NativeCommand, cancel?: () => void) => void) | null };

const HEX_COLOR = /^#[\da-f]{6}([\da-f]{2})?$/i;

function hexByte(value: number): string {
  return value.toString(16).padStart(2, '0');
}

function normalizeColor(name: string, value: TokenFieldColor | undefined): string | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'string') {
    throw new Error(`${name} must be a valid color string`);
  }
  if (HEX_COLOR.test(value)) return value;
  const processed = processColor(value);
  if (typeof processed !== 'number') {
    throw new Error(`${name} must be a valid color string`);
  }
  const argb = processed >>> 0;
  const a = (argb >>> 24) & 0xff;
  const r = (argb >>> 16) & 0xff;
  const g = (argb >>> 8) & 0xff;
  const b = argb & 0xff;
  return a === 0xff
    ? `#${hexByte(r)}${hexByte(g)}${hexByte(b)}`
    : `#${hexByte(r)}${hexByte(g)}${hexByte(b)}${hexByte(a)}`;
}

function validatePositive(name: string, value: number | undefined): number | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'number' || !Number.isFinite(value) || value <= 0) {
    throw new Error(`${name} must be a positive finite number`);
  }
  return value;
}

function validateNonNegative(name: string, value: number | undefined): number | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'number' || !Number.isFinite(value) || value < 0) {
    throw new Error(`${name} must be a nonnegative finite number`);
  }
  return value;
}

const VALID_FONT_WEIGHTS = new Set<string>([
  'normal',
  'bold',
  '100',
  '200',
  '300',
  '400',
  '500',
  '600',
  '700',
  '800',
  '900',
]);
const VALID_TEXT_ALIGNS = new Set<string>(['auto', 'left', 'right', 'center']);
const VALID_WRITING_DIRECTIONS = new Set<string>(['auto', 'ltr', 'rtl']);
const VALID_SUBMIT_BEHAVIORS = new Set<string>(['newline', 'blurAndSubmit', 'submit']);
const VALID_RETURN_KEY_TYPES = new Set<string>(['default', 'done', 'go', 'next', 'search', 'send']);
const VALID_INITIAL_SELECTIONS = new Set<string>(['start', 'end']);

function validateMaxFontSizeMultiplier(value: number | undefined): number {
  if (value === undefined || value === 0) return 0;
  if (typeof value !== 'number' || !Number.isFinite(value) || value < 1) {
    throw new Error('maxFontSizeMultiplier must be 0 or a finite number >= 1');
  }
  return value;
}

function validateFontFamily(value: string | undefined): string | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'string') {
    throw new Error('textStyle.fontFamily must be a string');
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : undefined;
}

function validateEnum(name: string, value: string | undefined, allowed: Set<string>): string | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'string' || !allowed.has(value)) {
    throw new Error(`${name} has invalid value: ${String(value)}`);
  }
  return value;
}

function resolvePaddingNumber(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0 ? value : undefined;
}

function extractStylePadding(flat: ViewStyle | null | undefined): {
  top: number | undefined;
  right: number | undefined;
  bottom: number | undefined;
  left: number | undefined;
  strippedStyle: ViewStyle | undefined;
} {
  if (!flat) {
    return { top: undefined, right: undefined, bottom: undefined, left: undefined, strippedStyle: undefined };
  }
  const hasPadding =
    flat.padding !== undefined ||
    flat.paddingVertical !== undefined ||
    flat.paddingHorizontal !== undefined ||
    flat.paddingTop !== undefined ||
    flat.paddingRight !== undefined ||
    flat.paddingBottom !== undefined ||
    flat.paddingLeft !== undefined ||
    flat.paddingStart !== undefined ||
    flat.paddingEnd !== undefined;

  if (!hasPadding) {
    return { top: undefined, right: undefined, bottom: undefined, left: undefined, strippedStyle: undefined };
  }

  const base = resolvePaddingNumber(flat.padding);
  const vertical = resolvePaddingNumber(flat.paddingVertical) ?? base;
  const horizontal = resolvePaddingNumber(flat.paddingHorizontal) ?? base;
  const top = resolvePaddingNumber(flat.paddingTop) ?? vertical;
  const bottom = resolvePaddingNumber(flat.paddingBottom) ?? vertical;
  const start = resolvePaddingNumber(flat.paddingStart);
  const end = resolvePaddingNumber(flat.paddingEnd);
  const isRTL = I18nManager.isRTL;
  const left = (isRTL ? end : start) ?? resolvePaddingNumber(flat.paddingLeft) ?? horizontal;
  const right = (isRTL ? start : end) ?? resolvePaddingNumber(flat.paddingRight) ?? horizontal;

  const {
    padding: _p,
    paddingVertical: _pv,
    paddingHorizontal: _ph,
    paddingTop: _pt,
    paddingRight: _pr,
    paddingBottom: _pb,
    paddingLeft: _pl,
    paddingStart: _ps,
    paddingEnd: _pe,
    ...rest
  } = flat;

  return { top, right, bottom, left, strippedStyle: rest };
}

function prepareContentInset(
  top: number | undefined,
  right: number | undefined,
  bottom: number | undefined,
  left: number | undefined,
): NativeTokenFieldContentInset {
  if (top === undefined && right === undefined && bottom === undefined && left === undefined) {
    return EMPTY_CONTENT_INSET;
  }
  return { top, right, bottom, left };
}

function prepareTextStyle(
  fontSize: number | undefined,
  fontFamily: string | undefined,
  fontWeight: TokenFieldFontWeight | undefined,
  lineHeight: number | undefined,
  textAlign: TokenFieldTextAlign | undefined,
  writingDirection: TokenFieldWritingDirection | undefined,
  color: TokenFieldColor | undefined,
  placeholderColor: TokenFieldColor | undefined,
): NativeTokenFieldTextStyle {
  if (
    fontSize === undefined &&
    fontFamily === undefined &&
    fontWeight === undefined &&
    lineHeight === undefined &&
    textAlign === undefined &&
    writingDirection === undefined &&
    color === undefined &&
    placeholderColor === undefined
  ) {
    return EMPTY_TEXT_STYLE;
  }
  return {
    fontSize: validatePositive('textStyle.fontSize', fontSize),
    fontFamily: validateFontFamily(fontFamily),
    fontWeight: validateEnum('textStyle.fontWeight', fontWeight, VALID_FONT_WEIGHTS),
    lineHeight: validatePositive('textStyle.lineHeight', lineHeight),
    textAlign: validateEnum('textStyle.textAlign', textAlign, VALID_TEXT_ALIGNS),
    writingDirection: validateEnum('textStyle.writingDirection', writingDirection, VALID_WRITING_DIRECTIONS),
    color: normalizeColor('textStyle.color', color),
    placeholderColor: normalizeColor('textStyle.placeholderColor', placeholderColor),
  };
}

function prepareTokenStyle(
  textColor: TokenFieldColor | undefined,
  backgroundColor: TokenFieldColor | undefined,
  selectedTextColor: TokenFieldColor | undefined,
  selectedBackgroundColor: TokenFieldColor | undefined,
  cornerRadius: number | undefined,
  paddingHorizontal: number | undefined,
  marginHorizontal: number | undefined,
): NativeTokenFieldTokenStyle {
  if (
    textColor === undefined &&
    backgroundColor === undefined &&
    selectedTextColor === undefined &&
    selectedBackgroundColor === undefined &&
    cornerRadius === undefined &&
    paddingHorizontal === undefined &&
    marginHorizontal === undefined
  ) {
    return EMPTY_TOKEN_STYLE;
  }
  return {
    textColor: normalizeColor('tokenStyle.textColor', textColor),
    backgroundColor: normalizeColor('tokenStyle.backgroundColor', backgroundColor),
    selectedTextColor: normalizeColor('tokenStyle.selectedTextColor', selectedTextColor),
    selectedBackgroundColor: normalizeColor('tokenStyle.selectedBackgroundColor', selectedBackgroundColor),
    cornerRadius: validatePositive('tokenStyle.cornerRadius', cornerRadius),
    paddingHorizontal: validateNonNegative('tokenStyle.paddingHorizontal', paddingHorizontal),
    marginHorizontal: validateNonNegative('tokenStyle.marginHorizontal', marginHorizontal),
  };
}

export function TokenField({
  defaultValue,
  initialSelection,
  placeholder,
  editable,
  allowFontScaling,
  maxFontSizeMultiplier,
  cursorColor,
  selectionColor,
  autoFocus,
  scrollEnabled,
  submitBehavior,
  returnKeyType,
  textStyle,
  tokenStyle,
  onChange,
  onTokenSelect,
  onFocus,
  onBlur,
  onSubmitEditing,
  onContentSizeChange,
  ref,
  style,
  ...viewProps
}: TokenFieldProps) {
  const nativeDefaultValue = useMemo(() => toNativeSegments(defaultValue ?? []), []);

  const nativeMaxFontSizeMultiplier = validateMaxFontSizeMultiplier(maxFontSizeMultiplier);
  const nativeCursorColor = useMemo(
    () => normalizeColor('cursorColor', cursorColor) ?? '',
    [cursorColor],
  );
  const nativeSelectionColor = useMemo(
    () => normalizeColor('selectionColor', selectionColor) ?? '',
    [selectionColor],
  );
  const nativeSubmitBehavior =
    validateEnum('submitBehavior', submitBehavior, VALID_SUBMIT_BEHAVIORS) ?? 'newline';
  const nativeReturnKeyType =
    validateEnum('returnKeyType', returnKeyType, VALID_RETURN_KEY_TYPES) ?? 'default';
  const nativeInitialSelection =
    validateEnum('initialSelection', initialSelection, VALID_INITIAL_SELECTIONS) ?? 'end';

  const flatStyle = useMemo(() => StyleSheet.flatten(style), [style]);
  const extractedPadding = useMemo(() => extractStylePadding(flatStyle), [flatStyle]);
  const nativeContentInset = useMemo(
    () =>
      prepareContentInset(
        extractedPadding.top,
        extractedPadding.right,
        extractedPadding.bottom,
        extractedPadding.left,
      ),
    [extractedPadding.top, extractedPadding.right, extractedPadding.bottom, extractedPadding.left],
  );

  const textFontSize = textStyle?.fontSize;
  const textFontFamily = textStyle?.fontFamily;
  const textFontWeight = textStyle?.fontWeight;
  const textLineHeight = textStyle?.lineHeight;
  const textAlign = textStyle?.textAlign;
  const textWritingDirection = textStyle?.writingDirection;
  const textColor = textStyle?.color;
  const placeholderColor = textStyle?.placeholderColor;
  const nativeTextStyle = useMemo(
    () =>
      prepareTextStyle(
        textFontSize,
        textFontFamily,
        textFontWeight,
        textLineHeight,
        textAlign,
        textWritingDirection,
        textColor,
        placeholderColor,
      ),
    [
      textFontSize,
      textFontFamily,
      textFontWeight,
      textLineHeight,
      textAlign,
      textWritingDirection,
      textColor,
      placeholderColor,
    ],
  );

  const tokenTextColor = tokenStyle?.textColor;
  const tokenBgColor = tokenStyle?.backgroundColor;
  const tokenSelectedTextColor = tokenStyle?.selectedTextColor;
  const tokenSelectedBgColor = tokenStyle?.selectedBackgroundColor;
  const tokenCornerRadius = tokenStyle?.cornerRadius;
  const tokenPaddingHorizontal = tokenStyle?.paddingHorizontal;
  const tokenMarginHorizontal = tokenStyle?.marginHorizontal;
  const nativeTokenStyle = useMemo(
    () =>
      prepareTokenStyle(
        tokenTextColor,
        tokenBgColor,
        tokenSelectedTextColor,
        tokenSelectedBgColor,
        tokenCornerRadius,
        tokenPaddingHorizontal,
        tokenMarginHorizontal,
      ),
    [
      tokenTextColor,
      tokenBgColor,
      tokenSelectedTextColor,
      tokenSelectedBgColor,
      tokenCornerRadius,
      tokenPaddingHorizontal,
      tokenMarginHorizontal,
    ],
  );

  const active = useRef(false);
  const didAutoFocus = useRef(false);
  const native = useRef<NativeTokenFieldMethods | null>(null);
  const pending = useRef<PendingCommand[]>([]);
  const inFlightCancelers = useRef<Set<() => void>>(new Set());
  const activeLink = useRef<CommandLink | null>(null);
  const [contentHeight, setContentHeight] = useState<number | undefined>(undefined);

  const callbacks = useRef({
    onChange,
    onTokenSelect,
    onFocus,
    onBlur,
    onSubmitEditing,
    onContentSizeChange,
  });
  useLayoutEffect(() => {
    const current = callbacks.current;
    current.onChange = onChange;
    current.onTokenSelect = onTokenSelect;
    current.onFocus = onFocus;
    current.onBlur = onBlur;
    current.onSubmitEditing = onSubmitEditing;
    current.onContentSizeChange = onContentSizeChange;
  });

  useLayoutEffect(() => {
    active.current = true;
    if (autoFocus && !didAutoFocus.current) {
      didAutoFocus.current = true;
      const target = native.current;
      if (target) {
        target.focus();
      } else {
        pending.current.push({
          run: (instance) => instance.focus(),
          cancel: () => {
            didAutoFocus.current = false;
          },
        });
      }
    }
    return () => {
      active.current = false;
      const cancelled = pending.current.splice(0, pending.current.length);
      for (const entry of cancelled) {
        entry.cancel?.();
      }
      if (inFlightCancelers.current.size > 0) {
        const cancelers = Array.from(inFlightCancelers.current);
        inFlightCancelers.current.clear();
        for (const cancel of cancelers) {
          cancel();
        }
      }
      if (activeLink.current) {
        activeLink.current.enqueue = null;
        activeLink.current = null;
      }
    };
  }, []);

  const [nativeCallbacks] = useState(() => ({
    onChange: callback((value: TokenFieldSegment[]) => {
      if (!active.current) return;
      const mapped = fromNativeSegments(value);
      callbacks.current.onChange?.(mapped);
    }),
    onTokenSelect: callback((selection: TokenFieldSelection) => {
      if (!active.current) return;
      callbacks.current.onTokenSelect?.(selection.tokenId, selection.rect);
    }),
    onFocus: callback(() => {
      if (!active.current) return;
      callbacks.current.onFocus?.();
    }),
    onBlur: callback(() => {
      if (!active.current) return;
      callbacks.current.onBlur?.();
    }),
    onSubmitEditing: callback(() => {
      if (!active.current) return;
      callbacks.current.onSubmitEditing?.();
    }),
    onContentSizeChange: callback((size: TokenFieldContentSize) => {
      if (!active.current) return;
      const nextHeight = Math.round(size.height);
      setContentHeight((prev) => (prev === nextHeight ? prev : nextHeight));
      callbacks.current.onContentSizeChange?.(size);
    }),
    hybridRef: callback((instance: NativeTokenFieldMethods) => {
      native.current = instance;
      if (!active.current) return;
      if (pending.current.length > 0) {
        const queued = pending.current.splice(0, pending.current.length);
        for (const entry of queued) {
          entry.run(instance);
        }
      }
    }),
  }));

  useImperativeHandle(
    ref,
    () => {
      if (activeLink.current) {
        activeLink.current.enqueue = null;
      }
      const link: CommandLink = {
        enqueue(run, cancel) {
          const target = native.current;
          if (target) {
            run(target);
          } else {
            pending.current.push({ run, cancel });
          }
        },
      };
      activeLink.current = link;

      function enqueuePromise<T>(
        name: string,
        run: (target: NativeTokenFieldMethods) => Promise<T>,
      ): Promise<T> {
        const enqueue = link.enqueue;
        if (!enqueue) {
          return Promise.reject(new Error('TokenField is not mounted'));
        }
        return new Promise<T>((resolve, reject) => {
          let settled = false;
          const cancel = () => {
            if (settled) return;
            settled = true;
            inFlightCancelers.current.delete(cancel);
            reject(new Error(`TokenField was unmounted before ${name} completed`));
          };
          enqueue(
            (target) => {
              if (settled) return;
              inFlightCancelers.current.add(cancel);
              run(target).then(
                (result) => {
                  inFlightCancelers.current.delete(cancel);
                  if (settled) return;
                  settled = true;
                  resolve(result);
                },
                (error) => {
                  inFlightCancelers.current.delete(cancel);
                  if (settled) return;
                  settled = true;
                  reject(error);
                },
              );
            },
            cancel,
          );
        });
      }

      return {
        focus() {
          link.enqueue?.((target) => target.focus());
        },
        blur() {
          link.enqueue?.((target) => target.blur());
        },
        setValue(value: readonly Segment[]) {
          const enqueue = link.enqueue;
          if (!enqueue) return;
          const next = toNativeSegments(value);
          enqueue((target) => target.setValue(next));
        },
        insertToken(token: Token) {
          const enqueue = link.enqueue;
          if (!enqueue) return;
          const next = validateToken(token);
          enqueue((target) => target.insertToken(next));
        },
        updateToken(token: Token) {
          const enqueue = link.enqueue;
          if (!enqueue) return;
          const next = validateToken(token);
          enqueue((target) => target.updateToken(next));
        },
        removeToken(id: string) {
          link.enqueue?.((target) => target.removeToken(id));
        },
        selectToken(id: string) {
          link.enqueue?.((target) => target.selectToken(id));
        },
        clearTokenSelection() {
          link.enqueue?.((target) => target.clearTokenSelection());
        },
        getValue(): Promise<Segment[]> {
          return enqueuePromise('getValue', (target) => target.getValue().then(fromNativeSegments));
        },
        measureToken(id: string): Promise<TokenFieldRect | undefined> {
          return enqueuePromise('measureToken', (target) => target.measureToken(id));
        },
      };
    },
    [],
  );

  const autoHeight = flatStyle?.height === undefined;
  const baseStyle = extractedPadding.strippedStyle ?? style;
  const heightStyle = useMemo(
    () => (contentHeight !== undefined ? { height: contentHeight } : undefined),
    [contentHeight],
  );
  const resolvedStyle = useMemo(
    () => (autoHeight && heightStyle !== undefined ? [baseStyle, heightStyle] : baseStyle),
    [autoHeight, baseStyle, heightStyle],
  );

  return (
    <NativeTokenField
      {...viewProps}
      style={resolvedStyle}
      defaultValue={nativeDefaultValue}
      initialSelection={nativeInitialSelection}
      placeholder={placeholder ?? ''}
      editable={editable ?? true}
      allowFontScaling={allowFontScaling ?? true}
      maxFontSizeMultiplier={nativeMaxFontSizeMultiplier}
      cursorColor={nativeCursorColor}
      selectionColor={nativeSelectionColor}
      scrollEnabled={scrollEnabled ?? true}
      submitBehavior={nativeSubmitBehavior}
      returnKeyType={nativeReturnKeyType}
      contentInset={nativeContentInset}
      textStyle={nativeTextStyle}
      tokenStyle={nativeTokenStyle}
      onChange={onChange ? nativeCallbacks.onChange : DISABLED_CALLBACK}
      onTokenSelect={onTokenSelect ? nativeCallbacks.onTokenSelect : DISABLED_CALLBACK}
      onFocus={onFocus ? nativeCallbacks.onFocus : DISABLED_CALLBACK}
      onBlur={onBlur ? nativeCallbacks.onBlur : DISABLED_CALLBACK}
      onSubmitEditing={onSubmitEditing ? nativeCallbacks.onSubmitEditing : DISABLED_CALLBACK}
      onContentSizeChange={autoHeight || onContentSizeChange ? nativeCallbacks.onContentSizeChange : DISABLED_CALLBACK}
      hybridRef={nativeCallbacks.hybridRef}
    />
  );
}
