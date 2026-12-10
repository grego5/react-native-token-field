import UIKit

final class TokenAttachment: NSTextAttachment {
  let id: String
  let label: String
  let data: String?
  let selected: Bool
  let marginHorizontal: CGFloat

  init(id: String, label: String, data: String?, style: ResolvedStyle, selected: Bool) {
    self.id = id
    self.label = label
    self.data = data
    self.selected = selected
    self.marginHorizontal = style.marginHorizontal
    super.init(data: nil, ofType: nil)

    let backgroundColor = selected ? style.selectedTokenBackgroundColor : style.tokenBackgroundColor
    let labelAttributes = selected ? style.selectedTokenLabelAttributes : style.tokenLabelAttributes
    let nsLabel = label as NSString
    let labelSize = nsLabel.size(withAttributes: labelAttributes)
    let pillWidth = ceil(labelSize.width) + 2 * style.paddingHorizontal
    let totalWidth = pillWidth + 2 * style.marginHorizontal
    let canvasSize = CGSize(width: totalWidth, height: style.pillHeight)

    let format = UIGraphicsImageRendererFormat.default()
    format.opaque = false
    let renderer = UIGraphicsImageRenderer(size: canvasSize, format: format)
    let rendered = renderer.image { _ in
      let rect = CGRect(x: style.marginHorizontal, y: 0, width: pillWidth, height: style.pillHeight)
      let path = UIBezierPath(roundedRect: rect, cornerRadius: style.cornerRadius)
      backgroundColor.setFill()
      path.fill()

      let labelOrigin = CGPoint(
        x: style.marginHorizontal + (pillWidth - labelSize.width) * 0.5,
        y: (style.pillHeight - labelSize.height) * 0.5
      )
      nsLabel.draw(at: labelOrigin, withAttributes: labelAttributes)
    }

    self.image = rendered
    self.bounds = CGRect(x: 0, y: style.font.descender, width: totalWidth, height: style.pillHeight)
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("init(coder:) is not supported")
  }

  static func string(
    id: String,
    label: String,
    data: String?,
    style: ResolvedStyle
  ) -> NSAttributedString {
    let attachment = TokenAttachment(id: id, label: label, data: data, style: style, selected: false)
    let result = NSMutableAttributedString(attachment: attachment)
    result.addAttributes(style.baseAttributes, range: NSRange(location: 0, length: result.length))
    return result
  }
}
