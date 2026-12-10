import UIKit
import UniformTypeIdentifiers

final class TokenTextView: UITextView {
  private final class DropBlocker: NSObject, UITextDropDelegate {
    func textDroppableView(
      _ textDroppableView: UIView & UITextDroppable,
      proposalForDrop drop: any UITextDropRequest
    ) -> UITextDropProposal {
      UITextDropProposal(operation: .cancel)
    }
  }

  private final class TapDelegate: NSObject, UIGestureRecognizerDelegate {
    weak var owner: TokenTextView?

    init(_ owner: TokenTextView) {
      self.owner = owner
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
      guard let owner else { return false }
      return owner.token(at: touch.location(in: owner)) != nil
    }
  }

  private let placeholderLabel = UILabel()
  private let dropBlocker = DropBlocker()
  private lazy var tapDelegate = TapDelegate(self)
  private var tokenTap: UITapGestureRecognizer?
  private var defaultTintColor: UIColor?
  private var currentPlaceholderText: String?
  private var currentPlaceholderFont: UIFont?
  private var currentPlaceholderColor: UIColor?
  private var currentPlaceholderLineHeight: CGFloat?
  private var currentPlaceholderAlignment: NSTextAlignment?
  private var currentPlaceholderDirection: NSWritingDirection?
  private var lastReportedSize: CGSize?
  private var lastMeasuredWidth: CGFloat?
  private var lastPlaceholderWidth: CGFloat?

  var onTokenTap: ((String, NSRange) -> Void)?
  var onPasteParts: (([DocumentPart], NSRange) -> Void)?

  var onContentSize: ((CGSize) -> Void)? {
    didSet {
      lastReportedSize = nil
      lastMeasuredWidth = nil
      if onContentSize != nil {
        measureContentSizeIfNeeded()
      }
    }
  }

  override init(frame: CGRect, textContainer: NSTextContainer?) {
    super.init(frame: frame, textContainer: textContainer)
    configure()
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("init(coder:) is not supported")
  }

  private func configure() {
    defaultTintColor = tintColor
    textContainerInset = .zero
    textContainer.lineFragmentPadding = 0
    backgroundColor = .clear
    isScrollEnabled = true
    allowsEditingTextAttributes = false
    textDragInteraction?.isEnabled = false
    textDropDelegate = dropBlocker
    if #available(iOS 18.0, *) {
      writingToolsBehavior = .none
    }

    placeholderLabel.numberOfLines = 0
    placeholderLabel.isUserInteractionEnabled = false
    placeholderLabel.backgroundColor = .clear
    addSubview(placeholderLabel)

    let tap = UITapGestureRecognizer(target: self, action: #selector(handleTokenTap(_:)))
    tap.delegate = tapDelegate
    tokenTap = tap
    addGestureRecognizer(tap)

    if let existing = gestureRecognizers {
      for recognizer in existing {
        if let otherTap = recognizer as? UITapGestureRecognizer, otherTap !== tap {
          otherTap.require(toFail: tap)
        }
      }
    }
  }

  override func addGestureRecognizer(_ gestureRecognizer: UIGestureRecognizer) {
    super.addGestureRecognizer(gestureRecognizer)
    if let tokenTap, let otherTap = gestureRecognizer as? UITapGestureRecognizer, otherTap !== tokenTap {
      otherTap.require(toFail: tokenTap)
    }
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    let width = bounds.width
    let inset = textContainerInset
    let availWidth = max(0, width - inset.left - inset.right)
    if !placeholderLabel.isHidden {
      if availWidth > 0 {
        if availWidth != lastPlaceholderWidth {
          lastPlaceholderWidth = availWidth
          let fitting = placeholderLabel.sizeThatFits(CGSize(width: availWidth, height: .greatestFiniteMagnitude))
          placeholderLabel.frame = CGRect(x: inset.left, y: inset.top, width: availWidth, height: ceil(fitting.height))
        }
      } else if lastPlaceholderWidth != 0 {
        lastPlaceholderWidth = 0
        placeholderLabel.frame = .zero
      }
    }
    if width != lastMeasuredWidth {
      measureContentSizeIfNeeded()
    }
  }

  func setPlaceholder(_ text: String?, style: ResolvedStyle) {
    let textChanged = !TokenDocument.same(currentPlaceholderText, text)
    let fontChanged = currentPlaceholderFont != style.font
    let lineHeightChanged = currentPlaceholderLineHeight != style.lineHeight
    let alignmentChanged = currentPlaceholderAlignment != style.textAlignment
    let directionChanged = currentPlaceholderDirection != style.baseWritingDirection
    let colorChanged = currentPlaceholderColor != style.placeholderColor
    let needsMeasure = textChanged || fontChanged || lineHeightChanged
    if !needsMeasure && !alignmentChanged && !directionChanged && !colorChanged {
      return
    }
    currentPlaceholderText = text
    currentPlaceholderFont = style.font
    currentPlaceholderColor = style.placeholderColor
    currentPlaceholderLineHeight = style.lineHeight
    currentPlaceholderAlignment = style.textAlignment
    currentPlaceholderDirection = style.baseWritingDirection

    placeholderLabel.textAlignment = style.textAlignment
    placeholderLabel.semanticContentAttribute = style.semanticContentAttribute
    if let text, !text.isEmpty {
      placeholderLabel.attributedText = NSAttributedString(string: text, attributes: style.placeholderAttributes)
    } else {
      placeholderLabel.attributedText = nil
    }
    if needsMeasure {
      lastPlaceholderWidth = nil
    }
    updatePlaceholderVisibility()
    setNeedsLayout()
    if needsMeasure && textStorage.length == 0 {
      measureContentSizeIfNeeded()
    }
  }

  func updatePlaceholderVisibility() {
    let hasText = textStorage.length > 0
    let hasPlaceholder = !(currentPlaceholderText ?? "").isEmpty
    let shouldHide = hasText || !hasPlaceholder
    let wasHidden = placeholderLabel.isHidden
    placeholderLabel.isHidden = shouldHide
    if wasHidden && !shouldHide {
      lastPlaceholderWidth = nil
      setNeedsLayout()
    }
  }

  func measureContentSizeIfNeeded() {
    guard let onContentSize, bounds.width > 0 else { return }
    lastMeasuredWidth = bounds.width
    let fitting = sizeThatFits(CGSize(width: bounds.width, height: .greatestFiniteMagnitude))
    var height = ceil(fitting.height)
    if textStorage.length == 0 {
      let inset = textContainerInset
      let availWidth = max(0, bounds.width - inset.left - inset.right)
      let placeholderHeight = availWidth > 0
        ? placeholderLabel.sizeThatFits(CGSize(width: availWidth, height: .greatestFiniteMagnitude)).height
        : 0
      height = max(height, ceil(placeholderHeight + inset.top + inset.bottom))
    }
    let size = CGSize(width: bounds.width, height: height)
    if size != lastReportedSize {
      lastReportedSize = size
      onContentSize(size)
    }
  }

  func parts() -> [DocumentPart] {
    parts(in: NSRange(location: 0, length: textStorage.length))
  }

  func parts(in range: NSRange) -> [DocumentPart] {
    let fullLength = textStorage.length
    let location = max(0, min(range.location, fullLength))
    let length = max(0, min(range.length, fullLength - location))
    if length == 0 {
      return []
    }
    let clamped = NSRange(location: location, length: length)
    let rawString = textStorage.string as NSString
    var out: [DocumentPart] = []

    textStorage.enumerateAttribute(.attachment, in: clamped, options: []) { value, subRange, _ in
      if let token = value as? TokenAttachment {
        out.append(.token(id: token.id, label: token.label, data: token.data))
      } else if value == nil {
        let cleaned = TokenDocument.strippingObjectReplacement(rawString.substring(with: subRange))
        if cleaned.isEmpty {
          return
        }
        if case .text(let prev) = out.last {
          out[out.count - 1] = .text(prev + cleaned)
        } else {
          out.append(.text(cleaned))
        }
      }
    }

    return out
  }

  func attributedString(
    for parts: [DocumentPart],
    style: ResolvedStyle
  ) -> NSAttributedString {
    let result = NSMutableAttributedString()
    for part in parts {
      switch part {
      case .text(let text):
        result.append(NSAttributedString(string: text))
      case .token(let id, let label, let data):
        let attachment = TokenAttachment(id: id, label: label, data: data, style: style, selected: false)
        result.append(NSAttributedString(attachment: attachment))
      }
    }
    if result.length > 0 {
      result.addAttributes(style.baseAttributes, range: NSRange(location: 0, length: result.length))
    }
    return result
  }

  private func applyViewStyle(_ style: ResolvedStyle) {
    if textContainerInset != style.contentInset {
      textContainerInset = style.contentInset
      lastPlaceholderWidth = nil
      setNeedsLayout()
    }
    textAlignment = style.textAlignment
    semanticContentAttribute = style.semanticContentAttribute
    tintColor = style.tintColor ?? defaultTintColor
    typingAttributes = style.baseAttributes
  }

  func render(_ parts: [DocumentPart], style: ResolvedStyle) {
    attributedText = attributedString(for: parts, style: style)
    applyViewStyle(style)
    updatePlaceholderVisibility()
  }

  func replaceToken(in range: NSRange, with attachment: TokenAttachment) {
    textStorage.beginEditing()
    textStorage.addAttribute(.attachment, value: attachment, range: range)
    textStorage.endEditing()
  }

  @discardableResult
  func replaceToken(id: String, build: (TokenAttachment) -> TokenAttachment) -> Bool {
    guard let found = findToken(byId: id) else { return false }
    replaceToken(in: found.range, with: build(found.attachment))
    return true
  }

  func restyle(_ style: ResolvedStyle) {
    let savedSelection = selectedRange
    let fullLength = textStorage.length
    let fullRange = NSRange(location: 0, length: fullLength)

    textStorage.beginEditing()
    if fullLength > 0 {
      textStorage.addAttributes(style.baseAttributes, range: fullRange)
      var replacements: [(NSRange, TokenAttachment)] = []
      textStorage.enumerateAttribute(.attachment, in: fullRange, options: []) { value, range, _ in
        if let token = value as? TokenAttachment {
          let rebuilt = TokenAttachment(
            id: token.id,
            label: token.label,
            data: token.data,
            style: style,
            selected: token.selected
          )
          replacements.append((range, rebuilt))
        }
      }
      for (range, attachment) in replacements {
        textStorage.addAttribute(.attachment, value: attachment, range: range)
      }
    }
    textStorage.endEditing()

    selectedRange = savedSelection
    applyViewStyle(style)
    measureContentSizeIfNeeded()
  }

  func tokenRect(for range: NSRange) -> CGRect? {
    let length = textStorage.length
    guard range.location >= 0, range.length > 0, range.location + range.length <= length else {
      return nil
    }
    guard
      let start = position(from: beginningOfDocument, offset: range.location),
      let end = position(from: beginningOfDocument, offset: range.location + range.length),
      let textRange = textRange(from: start, to: end)
    else {
      return nil
    }
    let rect = firstRect(for: textRange)
    guard !rect.isNull && !rect.isInfinite else { return nil }
    let margin = (textStorage.attribute(.attachment, at: range.location, effectiveRange: nil) as? TokenAttachment)?
      .marginHorizontal ?? 0
    return CGRect(
      x: rect.origin.x - contentOffset.x + margin,
      y: rect.origin.y - contentOffset.y,
      width: max(0, rect.size.width - 2 * margin),
      height: rect.size.height
    )
  }

  func token(at point: CGPoint) -> (attachment: TokenAttachment, range: NSRange)? {
    let length = textStorage.length
    guard length > 0, let position = closestPosition(to: point) else { return nil }
    let offset = self.offset(from: beginningOfDocument, to: position)

    for candidate in [offset - 1, offset] {
      guard candidate >= 0, candidate < length else { continue }
      guard let attachment = textStorage.attribute(.attachment, at: candidate, effectiveRange: nil) as? TokenAttachment
      else {
        continue
      }
      guard
        let start = self.position(from: beginningOfDocument, offset: candidate),
        let end = self.position(from: beginningOfDocument, offset: candidate + 1),
        let textRange = textRange(from: start, to: end)
      else {
        continue
      }
      let rect = firstRect(for: textRange)
      if !rect.isNull && !rect.isInfinite && rect.insetBy(dx: -2, dy: -2).contains(point) {
        return (attachment, NSRange(location: candidate, length: 1))
      }
    }

    return nil
  }

  func findToken(byId id: String) -> (attachment: TokenAttachment, range: NSRange)? {
    let fullRange = NSRange(location: 0, length: textStorage.length)
    var found: (TokenAttachment, NSRange)?
    textStorage.enumerateAttribute(.attachment, in: fullRange, options: []) { value, range, stop in
      if let token = value as? TokenAttachment, TokenDocument.same(token.id, id) {
        found = (token, range)
        stop.pointee = true
      }
    }
    return found
  }

  func allTokenKeys(excluding excludedRange: NSRange) -> Set<TokenDocument.ExactKey> {
    let fullRange = NSRange(location: 0, length: textStorage.length)
    var keys = Set<TokenDocument.ExactKey>()
    textStorage.enumerateAttribute(.attachment, in: fullRange, options: []) { value, range, _ in
      if excludedRange.length > 0 && NSIntersectionRange(range, excludedRange).length > 0 {
        return
      }
      if let token = value as? TokenAttachment {
        keys.insert(TokenDocument.ExactKey(token.id))
      }
    }
    return keys
  }

  @objc private func handleTokenTap(_ recognizer: UITapGestureRecognizer) {
    guard recognizer.state == .ended else { return }
    let point = recognizer.location(in: self)
    if let hit = token(at: point) {
      onTokenTap?(hit.attachment.id, hit.range)
    }
  }

  private func writeSelectionToPasteboard() -> Bool {
    guard selectedRange.length > 0 else { return false }
    let selectedParts = parts(in: selectedRange)
    let plain = TokenDocument.plainText(selectedParts)
    let nonce = UUID().uuidString
    UIPasteboard.general.setItems(
      [[
        UTType.utf8PlainText.identifier: plain,
        TokenClipboard.nonceType: Data(nonce.utf8),
      ]],
      options: [.localOnly: true]
    )
    TokenClipboard.entry = (nonce: nonce, parts: selectedParts)
    return true
  }

  override func copy(_ sender: Any?) {
    if !writeSelectionToPasteboard() {
      super.copy(sender)
    }
  }

  override func cut(_ sender: Any?) {
    guard isEditable, selectedRange.length > 0, let textRange = selectedTextRange else {
      return
    }
    _ = writeSelectionToPasteboard()
    replace(textRange, withText: "")
  }

  override func paste(_ sender: Any?) {
    guard isEditable else { return }
    guard let plain = UIPasteboard.general.string else { return }
    let nonceData = UIPasteboard.general.data(forPasteboardType: TokenClipboard.nonceType)
    let nonce = nonceData.flatMap { String(data: $0, encoding: .utf8) }

    if let entry = TokenClipboard.entry, let nonce, TokenDocument.same(nonce, entry.nonce) {
      onPasteParts?(entry.parts, selectedRange)
      return
    }

    TokenClipboard.entry = nil
    let sanitized = TokenDocument.strippingObjectReplacement(plain)
    if let textRange = selectedTextRange {
      replace(textRange, withText: sanitized)
    }
  }

  override func pasteAndMatchStyle(_ sender: Any?) {
    paste(sender)
  }

  func teardown() {
    if let tap = tokenTap {
      removeGestureRecognizer(tap)
      tokenTap = nil
    }
    onTokenTap = nil
    onPasteParts = nil
    onContentSize = nil
    textDropDelegate = nil
    delegate = nil
  }
}
