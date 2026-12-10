import Foundation

/// In-process clipboard cache tied to a pasteboard write by a per-copy nonce.
/// Accessed only on the main thread.
enum TokenClipboard {
  static let nonceType = "com.grego5.tokenfield.nonce"
  static var entry: (nonce: String, parts: [DocumentPart])?
}
