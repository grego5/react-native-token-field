import UIKit

/// `#RRGGBB` or `#RRGGBBAA` to a color, or nil when malformed.
func parseHexColor(_ hex: String?) -> UIColor? {
  guard let hex, hex.first == "#", hex.count == 7 || hex.count == 9 else {
    return nil
  }
  guard let rgba = UInt32(hex.dropFirst(), radix: 16) else {
    return nil
  }
  let value = hex.count == 7 ? (rgba << 8) | 255 : rgba
  return UIColor(
    red: CGFloat((value >> 24) & 255) / 255,
    green: CGFloat((value >> 16) & 255) / 255,
    blue: CGFloat((value >> 8) & 255) / 255,
    alpha: CGFloat(value & 255) / 255
  )
}

struct ResolvedStyle: Equatable {
  private static let defaultTokenTextColor = UIColor(
    red: 0x1C / 255.0,
    green: 0x64 / 255.0,
    blue: 0xF2 / 255.0,
    alpha: 1
  )
  private static let defaultTokenBackgroundColor = UIColor(
    red: 0xE1 / 255.0,
    green: 0xEF / 255.0,
    blue: 0xFE / 255.0,
    alpha: 1
  )
  private static let defaultSelectedTokenTextColor = UIColor(red: 1, green: 1, blue: 1, alpha: 1)
  private static let defaultSelectedTokenBackgroundColor = defaultTokenTextColor

  let font: UIFont
  let tokenFont: UIFont
  let lineHeight: CGFloat?
  let textAlignment: NSTextAlignment
  let baseWritingDirection: NSWritingDirection
  let semanticContentAttribute: UISemanticContentAttribute
  let textColor: UIColor
  let placeholderColor: UIColor
  let tintColor: UIColor?
  let tokenTextColor: UIColor
  let tokenBackgroundColor: UIColor
  let selectedTokenTextColor: UIColor
  let selectedTokenBackgroundColor: UIColor
  let cornerRadius: CGFloat
  let paddingHorizontal: CGFloat
  let marginHorizontal: CGFloat
  let contentInset: UIEdgeInsets
  let pillHeight: CGFloat
  let paragraphStyle: NSParagraphStyle
  let baseAttributes: [NSAttributedString.Key: Any]
  let placeholderAttributes: [NSAttributedString.Key: Any]
  let tokenLabelAttributes: [NSAttributedString.Key: Any]
  let selectedTokenLabelAttributes: [NSAttributedString.Key: Any]

  static func == (lhs: ResolvedStyle, rhs: ResolvedStyle) -> Bool {
    lhs.font == rhs.font
      && lhs.tokenFont == rhs.tokenFont
      && lhs.lineHeight == rhs.lineHeight
      && lhs.textAlignment == rhs.textAlignment
      && lhs.baseWritingDirection == rhs.baseWritingDirection
      && lhs.textColor == rhs.textColor
      && lhs.placeholderColor == rhs.placeholderColor
      && lhs.tintColor == rhs.tintColor
      && lhs.tokenTextColor == rhs.tokenTextColor
      && lhs.tokenBackgroundColor == rhs.tokenBackgroundColor
      && lhs.selectedTokenTextColor == rhs.selectedTokenTextColor
      && lhs.selectedTokenBackgroundColor == rhs.selectedTokenBackgroundColor
      && lhs.cornerRadius == rhs.cornerRadius
      && lhs.paddingHorizontal == rhs.paddingHorizontal
      && lhs.marginHorizontal == rhs.marginHorizontal
      && lhs.contentInset == rhs.contentInset
  }

  private static func scaledMetric(
    _ raw: CGFloat,
    allowFontScaling: Bool,
    maxFontSizeMultiplier: Double
  ) -> CGFloat {
    guard allowFontScaling else { return raw }
    let scaled = UIFontMetrics.default.scaledValue(for: raw)
    if maxFontSizeMultiplier >= 1 {
      return min(scaled, raw * CGFloat(maxFontSizeMultiplier))
    }
    return scaled
  }

  private static func parseFontWeight(_ raw: String?) -> (weight: UIFont.Weight, explicit: Bool) {
    guard let raw else { return (.regular, false) }
    switch raw {
    case "100": return (.ultraLight, true)
    case "200": return (.thin, true)
    case "300": return (.light, true)
    case "400", "normal": return (.regular, true)
    case "500": return (.medium, true)
    case "600": return (.semibold, true)
    case "700", "bold": return (.bold, true)
    case "800": return (.heavy, true)
    case "900": return (.black, true)
    default: return (.regular, false)
    }
  }

  private static func resolveFont(
    family: String?,
    size: CGFloat,
    weight: UIFont.Weight,
    explicitWeight: Bool
  ) -> UIFont {
    if let family, !family.isEmpty {
      if !explicitWeight, let named = UIFont(name: family, size: size) {
        return named
      }
      if !UIFont.fontNames(forFamilyName: family).isEmpty {
        let descriptor = UIFontDescriptor(fontAttributes: [
          .family: family,
          .traits: [UIFontDescriptor.TraitKey.weight: weight],
        ])
        return UIFont(descriptor: descriptor, size: size)
      }
      if let named = UIFont(name: family, size: size) {
        return named
      }
    }
    return UIFont.systemFont(ofSize: size, weight: weight)
  }

  private static func parseTextAlignment(_ raw: String?) -> NSTextAlignment {
    switch raw {
    case "left": return .left
    case "right": return .right
    case "center": return .center
    default: return .natural
    }
  }

  private static func parseWritingDirection(_ raw: String?) -> (NSWritingDirection, UISemanticContentAttribute) {
    switch raw {
    case "ltr": return (.leftToRight, .forceLeftToRight)
    case "rtl": return (.rightToLeft, .forceRightToLeft)
    default: return (.natural, .unspecified)
    }
  }

  init(
    textStyle: TokenFieldTextStyle?,
    tokenStyle: TokenFieldTokenStyle?,
    allowFontScaling: Bool = true,
    maxFontSizeMultiplier: Double = 0,
    cursorColor: String? = nil,
    selectionColor: String? = nil,
    contentInset: TokenFieldContentInset? = nil
  ) {
    let rawFontSize = CGFloat(textStyle?.fontSize ?? 16)
    let safeFontSize = rawFontSize > 0 ? rawFontSize : 16
    let scaledSize = Self.scaledMetric(
      safeFontSize,
      allowFontScaling: allowFontScaling,
      maxFontSizeMultiplier: maxFontSizeMultiplier
    )
    let parsedWeight = Self.parseFontWeight(textStyle?.fontWeight)
    let tokenWeight: UIFont.Weight = parsedWeight.weight.rawValue > UIFont.Weight.medium.rawValue
      ? parsedWeight.weight
      : .medium
    self.font = Self.resolveFont(
      family: textStyle?.fontFamily,
      size: scaledSize,
      weight: parsedWeight.weight,
      explicitWeight: parsedWeight.explicit
    )
    self.tokenFont = Self.resolveFont(
      family: textStyle?.fontFamily,
      size: scaledSize,
      weight: tokenWeight,
      explicitWeight: true
    )
    if let rawLineHeight = textStyle?.lineHeight, rawLineHeight > 0 {
      self.lineHeight = Self.scaledMetric(
        CGFloat(rawLineHeight),
        allowFontScaling: allowFontScaling,
        maxFontSizeMultiplier: maxFontSizeMultiplier
      )
    } else {
      self.lineHeight = nil
    }
    self.textAlignment = Self.parseTextAlignment(textStyle?.textAlign)
    let direction = Self.parseWritingDirection(textStyle?.writingDirection)
    self.baseWritingDirection = direction.0
    self.semanticContentAttribute = direction.1
    self.textColor = parseHexColor(textStyle?.color) ?? UIColor.label
    self.placeholderColor = parseHexColor(textStyle?.placeholderColor) ?? UIColor.placeholderText
    self.tintColor = parseHexColor(cursorColor) ?? parseHexColor(selectionColor)
    self.tokenTextColor = parseHexColor(tokenStyle?.textColor) ?? Self.defaultTokenTextColor
    self.tokenBackgroundColor = parseHexColor(tokenStyle?.backgroundColor) ?? Self.defaultTokenBackgroundColor
    self.selectedTokenTextColor = parseHexColor(tokenStyle?.selectedTextColor) ?? Self.defaultSelectedTokenTextColor
    self.selectedTokenBackgroundColor = parseHexColor(tokenStyle?.selectedBackgroundColor) ?? Self.defaultSelectedTokenBackgroundColor
    self.cornerRadius = CGFloat(tokenStyle?.cornerRadius ?? 6)
    self.paddingHorizontal = CGFloat(tokenStyle?.paddingHorizontal ?? 6)
    self.marginHorizontal = CGFloat(tokenStyle?.marginHorizontal ?? 2)
    self.contentInset = UIEdgeInsets(
      top: max(0, CGFloat(contentInset?.top ?? 0)),
      left: max(0, CGFloat(contentInset?.left ?? 0)),
      bottom: max(0, CGFloat(contentInset?.bottom ?? 0)),
      right: max(0, CGFloat(contentInset?.right ?? 0))
    )
    self.pillHeight = ceil(self.font.lineHeight)

    let paragraph = NSMutableParagraphStyle()
    paragraph.alignment = self.textAlignment
    paragraph.baseWritingDirection = self.baseWritingDirection
    if let lineHeight = self.lineHeight {
      paragraph.minimumLineHeight = lineHeight
      paragraph.maximumLineHeight = lineHeight
    }
    self.paragraphStyle = paragraph

    self.baseAttributes = [
      .font: self.font,
      .foregroundColor: self.textColor,
      .paragraphStyle: self.paragraphStyle,
    ]
    self.placeholderAttributes = [
      .font: self.font,
      .foregroundColor: self.placeholderColor,
      .paragraphStyle: self.paragraphStyle,
    ]
    self.tokenLabelAttributes = [
      .font: self.tokenFont,
      .foregroundColor: self.tokenTextColor,
    ]
    self.selectedTokenLabelAttributes = [
      .font: self.tokenFont,
      .foregroundColor: self.selectedTokenTextColor,
    ]
  }
}
