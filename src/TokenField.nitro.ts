import type { HybridView, HybridViewMethods, HybridViewProps } from 'react-native-nitro-modules';

export interface TokenFieldToken {
  /** Unique within one field. */
  id: string;
  /** Text drawn inside the pill. */
  label: string;
  /** Opaque app data, preserved through edits, copy, and paste. */
  data?: string;
}

/** Exactly one of `text` or `token` is set. `text` never contains U+FFFC. */
export interface TokenFieldSegment {
  text?: string;
  token?: TokenFieldToken;
}

/** Colors are hex RGB or RGBA with a leading #. Omitted values use the defaults in docs/architecture.md. */
export interface TokenFieldTextStyle {
  /** Points on iOS and sp/dp on Android. Scaled by system text size when allowFontScaling is true. */
  fontSize?: number;
  fontFamily?: string;
  /** 'normal', 'bold', or '100'..'900'. */
  fontWeight?: string;
  /** Points on iOS and sp/dp on Android. Scaled with fontSize when allowFontScaling is true. */
  lineHeight?: number;
  /** 'auto', 'left', 'right', or 'center'. */
  textAlign?: string;
  /** 'auto', 'ltr', or 'rtl'. */
  writingDirection?: string;
  color?: string;
  placeholderColor?: string;
}

export interface TokenFieldTokenStyle {
  textColor?: string;
  backgroundColor?: string;
  selectedTextColor?: string;
  selectedBackgroundColor?: string;
  cornerRadius?: number;
  paddingHorizontal?: number;
  /** Outer horizontal margin on each side of the pill in pt/dp. Defaults to 2. */
  marginHorizontal?: number;
}

export interface TokenFieldContentInset {
  top?: number;
  right?: number;
  bottom?: number;
  left?: number;
}

export interface TokenFieldContentSize {
  width: number;
  height: number;
}

export interface TokenFieldRect {
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface TokenFieldSelection {
  /** The selected token, or undefined when the selection cleared. */
  tokenId?: string;
  /** Visible view-local pill bounds in pt/dp, or undefined when cleared or not yet laid out. */
  rect?: TokenFieldRect;
}

export interface TokenFieldProps extends HybridViewProps {
  /** Read once, before the first layout. Later changes are ignored. */
  defaultValue?: TokenFieldSegment[];
  /** Initial caret position on mount: 'start' or 'end' (default 'end'). Read once. */
  initialSelection?: string;
  placeholder?: string;
  /**
   * Defaults to true. False blocks user edits only: methods still change the document,
   * token taps still select, and text can still be selected and copied.
   */
  editable?: boolean;
  /** Defaults to true. False disables system font scaling on both platforms. */
  allowFontScaling?: boolean;
  /** Maximum font scale multiplier when allowFontScaling is true. 0 or unset means uncapped. */
  maxFontSizeMultiplier?: number;
  /** Caret color as #RRGGBB or #RRGGBBAA. Empty or unset uses the platform default. */
  cursorColor?: string;
  /** Selection highlight color as #RRGGBB or #RRGGBBAA. Empty or unset uses the platform default. */
  selectionColor?: string;
  /** Defaults to true. False disables internal vertical scrolling. */
  scrollEnabled?: boolean;
  /** 'newline' (default), 'blurAndSubmit', or 'submit'. */
  submitBehavior?: string;
  /** 'default', 'done', 'go', 'next', 'search', or 'send'. */
  returnKeyType?: string;
  /** Inner content padding in pt/dp. Content scrolls through the inset area without clipping. */
  contentInset?: TokenFieldContentInset;
  textStyle?: TokenFieldTextStyle;
  tokenStyle?: TokenFieldTokenStyle;
  /** Unset means no document snapshots are built or sent. */
  onChange?: (value: TokenFieldSegment[]) => void;
  onTokenSelect?: (selection: TokenFieldSelection) => void;
  /** Editing focus only. Text selection in a read-only field does not report focus. */
  onFocus?: () => void;
  onBlur?: () => void;
  /** Fired when the user submits via the keyboard return key while submitBehavior is not 'newline'. */
  onSubmitEditing?: () => void;
  /**
   * Content size in display points, including no padding (native insets are zero).
   * Unset means no size is measured for reporting or sent.
   */
  onContentSizeChange?: (size: TokenFieldContentSize) => void;
}

export interface TokenFieldMethods extends HybridViewMethods {
  /** Does nothing while `editable` is false. */
  focus(): void;
  blur(): void;
  /** Replaces the document. The caret moves to the end and the selection clears. */
  setValue(value: TokenFieldSegment[]): void;
  /**
   * Inserts at the caret, replacing selected text, or at the end when there was never a caret.
   * While `editable` is false, always inserts at the end and leaves any user text selection alone.
   */
  insertToken(token: TokenFieldToken): void;
  /** Changes the label and data of an existing token. Unknown IDs are ignored. */
  updateToken(token: TokenFieldToken): void;
  removeToken(id: string): void;
  selectToken(id: string): void;
  clearTokenSelection(): void;
  /** Resolves with the current normalized document after any previously enqueued edits. */
  getValue(): Promise<TokenFieldSegment[]>;
  /** Resolves with the token's visible view-local bounds in pt/dp, or undefined if not found or not yet laid out. */
  measureToken(id: string): Promise<TokenFieldRect | undefined>;
}

export type TokenField = HybridView<TokenFieldProps, TokenFieldMethods>;
