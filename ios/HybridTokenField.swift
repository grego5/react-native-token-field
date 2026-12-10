import NitroModules
import UIKit

final class HybridTokenField: HybridTokenFieldSpec {
  private final class Relay: NSObject, UITextViewDelegate {
    weak var owner: HybridTokenField?

    init(_ owner: HybridTokenField) {
      self.owner = owner
    }

    func textView(
      _ textView: UITextView,
      shouldChangeTextIn range: NSRange,
      replacementText text: String
    ) -> Bool {
      owner?.handleShouldChangeText(in: range, replacementText: text) ?? true
    }

    func textViewDidChange(_ textView: UITextView) {
      owner?.handleTextViewDidChange()
    }

    func textViewDidChangeSelection(_ textView: UITextView) {
      owner?.handleSelectionDidChange()
    }

    func textViewDidBeginEditing(_ textView: UITextView) {
      owner?.handleDidBeginEditing()
    }

    func textViewDidEndEditing(_ textView: UITextView) {
      owner?.handleDidEndEditing()
    }
  }

  private let textView = TokenTextView()
  private lazy var relay = Relay(self)
  private var style = ResolvedStyle(textStyle: nil, tokenStyle: nil)
  private var styleDirty = true
  private var initialized = false
  private var dropped = false
  private var lastEmitted: [DocumentPart]?
  private var hasCaret = false
  private var focusReported = false
  private var selectedTokenId: String?
  private var suppressSelectionClear = false
  private var contentSizeSubscribed = false
  private var contentSizeObserver: NSObjectProtocol?

  var defaultValue: [TokenFieldSegment]?
  var initialSelection: String?
  var placeholder: String?
  var editable: Bool?
  var allowFontScaling: Bool? {
    didSet { styleDirty = true }
  }
  var maxFontSizeMultiplier: Double? {
    didSet { styleDirty = true }
  }
  var cursorColor: String? {
    didSet { styleDirty = true }
  }
  var selectionColor: String? {
    didSet { styleDirty = true }
  }
  var scrollEnabled: Bool?
  var submitBehavior: String?
  var returnKeyType: String?
  var contentInset: TokenFieldContentInset? {
    didSet { styleDirty = true }
  }
  var textStyle: TokenFieldTextStyle? {
    didSet { styleDirty = true }
  }
  var tokenStyle: TokenFieldTokenStyle? {
    didSet { styleDirty = true }
  }
  var onChange: ((_ value: [TokenFieldSegment]) -> Void)?
  var onTokenSelect: ((_ selection: TokenFieldSelection) -> Void)?
  var onFocus: (() -> Void)?
  var onBlur: (() -> Void)?
  var onSubmitEditing: (() -> Void)?
  var onContentSizeChange: ((_ size: TokenFieldContentSize) -> Void)?

  var view: UIView { textView }

  override init() {
    super.init()
    textView.delegate = relay
    textView.onTokenTap = { [weak self] id, range in
      self?.handleTokenTap(id: id, range: range)
    }
    textView.onPasteParts = { [weak self] parts, range in
      self?.handlePasteParts(parts, in: range)
    }
    contentSizeObserver = NotificationCenter.default.addObserver(
      forName: UIContentSizeCategory.didChangeNotification,
      object: nil,
      queue: .main
    ) { [weak self] _ in
      self?.handleContentSizeCategoryChanged()
    }
  }

  deinit {
    if let observer = contentSizeObserver {
      NotificationCenter.default.removeObserver(observer)
      contentSizeObserver = nil
    }
  }

  // MARK: - Lifecycle & props

  private func resolveStyle() -> ResolvedStyle {
    ResolvedStyle(
      textStyle: textStyle,
      tokenStyle: tokenStyle,
      allowFontScaling: allowFontScaling ?? true,
      maxFontSizeMultiplier: maxFontSizeMultiplier ?? 0,
      cursorColor: cursorColor,
      selectionColor: selectionColor,
      contentInset: contentInset
    )
  }

  func afterUpdate() {
    guard !dropped else { return }
    var styleChanged = false
    if styleDirty {
      let nextStyle = resolveStyle()
      styleDirty = false
      if !initialized || nextStyle != style {
        style = nextStyle
        styleChanged = true
      }
    }

    if !initialized {
      ensureInitialized()
    } else if styleChanged {
      withSuppressedSelectionClear {
        textView.restyle(style)
      }
    }

    textView.setPlaceholder(placeholder, style: style)

    let nextEditable = editable ?? true
    if nextEditable != textView.isEditable {
      if textView.isFirstResponder {
        textView.resignFirstResponder()
      }
      textView.isEditable = nextEditable
    }

    let nextScrollEnabled = scrollEnabled ?? true
    if nextScrollEnabled != textView.isScrollEnabled {
      textView.isScrollEnabled = nextScrollEnabled
      textView.showsVerticalScrollIndicator = nextScrollEnabled
      textView.measureContentSizeIfNeeded()
    }

    let nextReturnKeyType = parseReturnKeyType(returnKeyType)
    if nextReturnKeyType != textView.returnKeyType {
      textView.returnKeyType = nextReturnKeyType
      if textView.isFirstResponder {
        textView.reloadInputViews()
      }
    }

    if onChange == nil {
      lastEmitted = nil
    } else if lastEmitted == nil {
      lastEmitted = textView.parts()
    }

    let shouldSubscribeSize = onContentSizeChange != nil
    if shouldSubscribeSize != contentSizeSubscribed {
      contentSizeSubscribed = shouldSubscribeSize
      if shouldSubscribeSize {
        textView.onContentSize = { [weak self] size in
          guard let self, !self.dropped else { return }
          self.onContentSizeChange?(TokenFieldContentSize(width: Double(size.width), height: Double(size.height)))
        }
      } else {
        textView.onContentSize = nil
      }
    }
  }

  private func withSuppressedSelectionClear(_ body: () -> Void) {
    let wasSuppressed = suppressSelectionClear
    suppressSelectionClear = true
    defer { suppressSelectionClear = wasSuppressed }
    body()
  }

  private func applyDocumentEdit(_ body: () -> Void) {
    withSuppressedSelectionClear {
      body()
      textView.typingAttributes = style.baseAttributes
    }
    textView.undoManager?.removeAllActions()
    textView.updatePlaceholderVisibility()
    documentChanged()
    textView.measureContentSizeIfNeeded()
  }

  private func ensureInitialized() {
    guard !initialized else { return }
    if styleDirty {
      style = resolveStyle()
      styleDirty = false
    }
    initialized = true
    let initialParts = mapSegmentsToParts(defaultValue ?? [])
    withSuppressedSelectionClear {
      textView.render(initialParts, style: style)
      if initialSelection == "start" {
        textView.selectedRange = NSRange(location: 0, length: 0)
        textView.contentOffset = .zero
      } else {
        let end = textView.textStorage.length
        textView.selectedRange = NSRange(location: end, length: 0)
      }
    }
    textView.measureContentSizeIfNeeded()
    if onChange != nil {
      lastEmitted = textView.parts()
    }
  }

  func onDropView() {
    if Thread.isMainThread {
      drop()
    } else {
      DispatchQueue.main.async { self.drop() }
    }
  }

  private func drop() {
    guard !dropped else { return }
    dropped = true
    if let observer = contentSizeObserver {
      NotificationCenter.default.removeObserver(observer)
      contentSizeObserver = nil
    }
    onChange = nil
    onTokenSelect = nil
    onFocus = nil
    onBlur = nil
    onSubmitEditing = nil
    onContentSizeChange = nil
    lastEmitted = nil
    selectedTokenId = nil
    contentSizeSubscribed = false
    textView.teardown()
    if textView.isFirstResponder {
      textView.resignFirstResponder()
    }
  }

  // MARK: - Imperative methods

  func focus() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      guard self.textView.isEditable else { return }
      self.textView.becomeFirstResponder()
    }
  }

  func blur() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      self.textView.resignFirstResponder()
    }
  }

  func setValue(value: [TokenFieldSegment]) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      self.clearSelection()
      let parts = self.mapSegmentsToParts(value)
      self.applyDocumentEdit {
        self.textView.render(parts, style: self.style)
        let end = self.textView.textStorage.length
        self.textView.selectedRange = NSRange(location: end, length: 0)
      }
    }
  }

  func insertToken(token: TokenFieldToken) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      if self.textView.findToken(byId: token.id) != nil {
        return
      }
      self.textView.unmarkText()
      let length = self.textView.textStorage.length
      let targetRange: NSRange
      if self.textView.isEditable && self.hasCaret {
        let current = self.textView.selectedRange
        let loc = max(0, min(current.location, length))
        let len = max(0, min(current.length, length - loc))
        targetRange = NSRange(location: loc, length: len)
      } else {
        targetRange = NSRange(location: length, length: 0)
      }

      let replacement = TokenAttachment.string(
        id: token.id,
        label: token.label,
        data: token.data,
        style: self.style
      )
      self.applyDocumentEdit {
        self.textView.textStorage.replaceCharacters(in: targetRange, with: replacement)
        if self.textView.isEditable {
          self.textView.selectedRange = NSRange(location: targetRange.location + 1, length: 0)
        }
      }
    }
  }

  func updateToken(token: TokenFieldToken) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      guard let found = self.textView.findToken(byId: token.id) else { return }
      let updated = TokenAttachment(
        id: token.id,
        label: token.label,
        data: token.data,
        style: self.style,
        selected: found.attachment.selected
      )
      self.applyDocumentEdit {
        self.textView.replaceToken(in: found.range, with: updated)
      }
    }
  }

  func removeToken(id: String) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      guard let found = self.textView.findToken(byId: id) else { return }
      let savedSelection = self.textView.selectedRange

      self.applyDocumentEdit {
        self.textView.textStorage.replaceCharacters(in: found.range, with: "")
        let newLength = self.textView.textStorage.length
        let shiftedLoc = savedSelection.location > found.range.location
          ? savedSelection.location - 1
          : savedSelection.location
        let nextLoc = max(0, min(shiftedLoc, newLength))
        let nextLen = max(0, min(savedSelection.length, newLength - nextLoc))
        self.textView.selectedRange = NSRange(location: nextLoc, length: nextLen)
      }
    }
  }

  func selectToken(id: String) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      guard let found = self.textView.findToken(byId: id) else { return }
      self.select(id: found.attachment.id, range: found.range)
    }
  }

  func clearTokenSelection() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else { return }
      self.ensureInitialized()
      self.clearSelection()
    }
  }

  private func queryField<T>(_ read: @escaping (HybridTokenField) -> T) -> Promise<T> {
    let promise = Promise<T>()
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped else {
        promise.reject(
          withError: NSError(
            domain: "TokenField",
            code: 1,
            userInfo: [NSLocalizedDescriptionKey: "TokenField view has been dropped"]
          )
        )
        return
      }
      self.ensureInitialized()
      promise.resolve(withResult: read(self))
    }
    return promise
  }

  func getValue() throws -> Promise<[TokenFieldSegment]> {
    queryField { field in
      field.mapPartsToSegments(field.textView.parts())
    }
  }

  func measureToken(id: String) throws -> Promise<TokenFieldRect?> {
    queryField { field in
      guard let found = field.textView.findToken(byId: id) else { return nil }
      return field.tokenFieldRect(for: found.range)
    }
  }

  // MARK: - Selection

  private func handleTokenTap(id: String, range: NSRange) {
    guard !dropped else { return }
    select(id: id, range: range)
  }

  private func setSelected(_ id: String?) {
    let previousId = selectedTokenId
    selectedTokenId = id

    withSuppressedSelectionClear {
      if let previousId {
        textView.replaceToken(id: previousId) { old in
          TokenAttachment(id: old.id, label: old.label, data: old.data, style: style, selected: false)
        }
      }
      if let id {
        textView.replaceToken(id: id) { old in
          TokenAttachment(id: old.id, label: old.label, data: old.data, style: style, selected: true)
        }
      }
    }
  }

  private func tokenFieldRect(for range: NSRange) -> TokenFieldRect? {
    guard let rect = textView.tokenRect(for: range) else { return nil }
    return TokenFieldRect(
      x: Double(rect.origin.x),
      y: Double(rect.origin.y),
      width: Double(rect.size.width),
      height: Double(rect.size.height)
    )
  }

  private func select(id: String, range: NSRange) {
    if let current = selectedTokenId, TokenDocument.same(current, id) {
      return
    }
    setSelected(id)
    if textView.isEditable && textView.isFirstResponder {
      withSuppressedSelectionClear {
        textView.selectedRange = NSRange(location: range.location + 1, length: 0)
        textView.typingAttributes = style.baseAttributes
      }
    }
    onTokenSelect?(TokenFieldSelection(tokenId: id, rect: tokenFieldRect(for: range)))
  }

  private func clearSelection() {
    guard selectedTokenId != nil else { return }
    setSelected(nil)
    onTokenSelect?(TokenFieldSelection(tokenId: nil, rect: nil))
  }

  // MARK: - Delegate & clipboard handlers

  private func handleShouldChangeText(in range: NSRange, replacementText text: String) -> Bool {
    guard !dropped else { return false }
    if text == "\n" {
      let behavior = submitBehavior ?? "newline"
      if behavior == "blurAndSubmit" || behavior == "submit" {
        if behavior == "blurAndSubmit", textView.isFirstResponder {
          textView.resignFirstResponder()
        }
        onSubmitEditing?()
        return false
      }
    }
    guard text.unicodeScalars.contains(TokenDocument.objectScalar) else {
      return true
    }
    let cleaned = TokenDocument.strippingObjectReplacement(text)
    if
      let start = textView.position(from: textView.beginningOfDocument, offset: range.location),
      let end = textView.position(from: start, offset: range.length),
      let textRange = textView.textRange(from: start, to: end)
    {
      textView.replace(textRange, withText: cleaned)
    }
    return false
  }

  private func handleTextViewDidChange() {
    guard !dropped else { return }
    textView.typingAttributes = style.baseAttributes
    textView.updatePlaceholderVisibility()
    documentChanged()
    textView.measureContentSizeIfNeeded()
  }

  private func handleSelectionDidChange() {
    guard !dropped else { return }
    if textView.isFirstResponder {
      hasCaret = true
      textView.typingAttributes = style.baseAttributes
    }
    if !suppressSelectionClear {
      clearSelection()
    }
  }

  private func handleDidBeginEditing() {
    guard !dropped else { return }
    if textView.isEditable {
      if textView.selectedRange.location != NSNotFound {
        hasCaret = true
      }
      if !focusReported {
        focusReported = true
        onFocus?()
      }
    }
  }

  private func handleDidEndEditing() {
    guard !dropped else { return }
    if focusReported {
      focusReported = false
      onBlur?()
    }
  }

  private func handlePasteParts(_ parts: [DocumentPart], in range: NSRange) {
    guard !dropped, textView.isEditable else { return }
    ensureInitialized()

    textView.unmarkText()
    let fullLength = textView.textStorage.length
    let loc = max(0, min(range.location, fullLength))
    let len = max(0, min(range.length, fullLength - loc))
    let clamped = NSRange(location: loc, length: len)

    let renamedParts = TokenDocument.renameConflictingTokens(
      parts,
      existingKeys: textView.allTokenKeys(excluding: clamped)
    )
    let replacement = textView.attributedString(for: renamedParts, style: style)
    applyDocumentEdit {
      textView.textStorage.replaceCharacters(in: clamped, with: replacement)
      textView.selectedRange = NSRange(location: clamped.location + replacement.length, length: 0)
    }
  }

  private func handleContentSizeCategoryChanged() {
    guard !dropped, initialized else { return }
    let nextStyle = resolveStyle()
    styleDirty = false
    guard nextStyle != style else { return }
    style = nextStyle
    withSuppressedSelectionClear {
      textView.restyle(style)
    }
    textView.setPlaceholder(placeholder, style: style)
  }

  // MARK: - Change detection & mapping

  private func documentChanged() {
    guard !dropped else { return }
    guard let onChange else {
      if let selected = selectedTokenId, textView.findToken(byId: selected) == nil {
        selectedTokenId = nil
        onTokenSelect?(TokenFieldSelection(tokenId: nil, rect: nil))
      }
      return
    }

    let parts = textView.parts()
    if let selected = selectedTokenId {
      let stillPresent = parts.contains { part in
        if case .token(let id, _, _) = part {
          return TokenDocument.same(id, selected)
        }
        return false
      }
      if !stillPresent {
        selectedTokenId = nil
        onTokenSelect?(TokenFieldSelection(tokenId: nil, rect: nil))
      }
    }
    if parts != lastEmitted {
      lastEmitted = parts
      onChange(mapPartsToSegments(parts))
    }
  }

  private func parseReturnKeyType(_ raw: String?) -> UIReturnKeyType {
    switch raw {
    case "done": return .done
    case "go": return .go
    case "next": return .next
    case "search": return .search
    case "send": return .send
    default: return .default
    }
  }

  private func mapSegmentsToParts(_ segments: [TokenFieldSegment]) -> [DocumentPart] {
    var parts: [DocumentPart] = []
    parts.reserveCapacity(segments.count)
    for segment in segments {
      let hasText = segment.text != nil
      let hasToken = segment.token != nil
      guard hasText != hasToken else { continue }
      if let text = segment.text {
        parts.append(.text(text))
      } else if let token = segment.token {
        parts.append(.token(id: token.id, label: token.label, data: token.data))
      }
    }
    return TokenDocument.normalize(parts)
  }

  private func mapPartsToSegments(_ parts: [DocumentPart]) -> [TokenFieldSegment] {
    parts.map { part in
      switch part {
      case .text(let text):
        return TokenFieldSegment(text: text, token: nil)
      case .token(let id, let label, let data):
        return TokenFieldSegment(
          text: nil,
          token: TokenFieldToken(id: id, label: label, data: data)
        )
      }
    }
  }
}
