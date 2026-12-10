import Foundation

enum DocumentPart: Equatable {
  case text(String)
  case token(id: String, label: String, data: String?)

  /// Exact UTF-16 comparison of every string, not Swift String ==.
  static func == (a: DocumentPart, b: DocumentPart) -> Bool {
    switch (a, b) {
    case (.text(let lhs), .text(let rhs)):
      return TokenDocument.same(lhs, rhs)
    case (
      .token(let lhsId, let lhsLabel, let lhsData),
      .token(let rhsId, let rhsLabel, let rhsData)
    ):
      return TokenDocument.same(lhsId, rhsId)
        && TokenDocument.same(lhsLabel, rhsLabel)
        && TokenDocument.same(lhsData, rhsData)
    default:
      return false
    }
  }
}

enum TokenDocument {
  static let objectCharacter: Character = "\u{FFFC}"
  static let objectScalar: UnicodeScalar = "\u{FFFC}"

  /// Code-unit equality. Swift String == treats "\u{E9}" and "e\u{301}" as equal; IDs and change detection must not.
  static func same(_ a: String, _ b: String) -> Bool {
    a.utf16.elementsEqual(b.utf16)
  }

  static func same(_ a: String?, _ b: String?) -> Bool {
    switch (a, b) {
    case (nil, nil):
      return true
    case (let lhs?, let rhs?):
      return same(lhs, rhs)
    default:
      return false
    }
  }

  /// Hashable wrapper over UTF-16 code units, for sets and dictionaries keyed by ID.
  struct ExactKey: Hashable {
    let raw: String

    init(_ s: String) {
      self.raw = s
    }

    static func == (lhs: ExactKey, rhs: ExactKey) -> Bool {
      TokenDocument.same(lhs.raw, rhs.raw)
    }

    func hash(into hasher: inout Hasher) {
      for unit in raw.utf16 {
        hasher.combine(unit)
      }
    }
  }

  static func strippingObjectReplacement(_ text: String) -> String {
    guard text.unicodeScalars.contains(objectScalar) else {
      return text
    }
    var scalars = String.UnicodeScalarView()
    scalars.reserveCapacity(text.unicodeScalars.count)
    for scalar in text.unicodeScalars where scalar != objectScalar {
      scalars.append(scalar)
    }
    return String(scalars)
  }

  /// Drops empty text, merges adjacent text, removes U+FFFC from text, and drops tokens whose ID (by ExactKey) already appeared.
  static func normalize(_ parts: [DocumentPart]) -> [DocumentPart] {
    var seenIds = Set<ExactKey>()
    var out: [DocumentPart] = []
    out.reserveCapacity(parts.count)

    for part in parts {
      switch part {
      case .text(let raw):
        let cleaned = strippingObjectReplacement(raw)
        if cleaned.isEmpty {
          continue
        }
        if case .text(let prev) = out.last {
          out[out.count - 1] = .text(prev + cleaned)
        } else {
          out.append(.text(cleaned))
        }
      case .token(let id, let label, let data):
        let key = ExactKey(id)
        if seenIds.insert(key).inserted {
          out.append(.token(id: id, label: label, data: data))
        }
      }
    }

    return out
  }

  /// Joins text segments with token labels for plain-text clipboard export.
  static func plainText(_ parts: [DocumentPart]) -> String {
    var out = ""
    for part in parts {
      switch part {
      case .text(let text):
        out.append(text)
      case .token(_, let label, _):
        out.append(label)
      }
    }
    return out
  }

  /// Renames pasted tokens whose ID clashes with `existingKeys` or repeats within `parts`.
  static func renameConflictingTokens(
    _ parts: [DocumentPart],
    existingKeys: Set<ExactKey>,
    generateId: () -> String = { UUID().uuidString }
  ) -> [DocumentPart] {
    var usedKeys = existingKeys
    var out: [DocumentPart] = []
    out.reserveCapacity(parts.count)

    for part in parts {
      switch part {
      case .text(let text):
        out.append(.text(text))
      case .token(let id, let label, let data):
        var finalId = id
        var key = ExactKey(finalId)
        while usedKeys.contains(key) {
          finalId = generateId()
          key = ExactKey(finalId)
        }
        usedKeys.insert(key)
        out.append(.token(id: finalId, label: label, data: data))
      }
    }

    return out
  }
}
