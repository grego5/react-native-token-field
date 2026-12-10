import Foundation

private func expect(_ condition: Bool, _ message: String) {
  if !condition {
    fputs("FAIL: \(message)\n", stderr)
    exit(1)
  }
}

@main
enum TokenDocumentTest {
  static func main() {
    // 1. Merges adjacent text and drops empty text.
    expect(
      TokenDocument.normalize([.text("a"), .text(""), .text("b")]) == [.text("ab")],
      "merge adjacent text and drop empty"
    )

    // 2. Strips U+FFFC from text.
    expect(
      TokenDocument.normalize([.text("x\u{FFFC}y")]) == [.text("xy")],
      "strip U+FFFC from text"
    )

    // 3. Duplicate token ID keeps the first.
    expect(
      TokenDocument.normalize([
        .token(id: "t1", label: "First", data: "a"),
        .token(id: "t1", label: "Second", data: "b"),
      ]) == [.token(id: "t1", label: "First", data: "a")],
      "duplicate ID keeps first"
    )

    // 4. Drops empty text between adjacent tokens.
    expect(
      TokenDocument.normalize([
        .token(id: "t1", label: "One", data: nil),
        .text(""),
        .token(id: "t2", label: "Two", data: nil),
      ]) == [
        .token(id: "t1", label: "One", data: nil),
        .token(id: "t2", label: "Two", data: nil),
      ],
      "empty text between tokens dropped"
    )

    // 5. Shared fixture: composed U+00E9 and decomposed e+U+0301 are distinct.
    let precomposed = "\u{E9}"
    let decomposed = "e\u{301}"
    expect(!TokenDocument.same(precomposed, decomposed), "same() distinguishes UTF-16 code units")
    expect(
      TokenDocument.normalize([
        .token(id: precomposed, label: "Pre", data: nil),
        .token(id: decomposed, label: "Dec", data: nil),
      ]) == [
        .token(id: precomposed, label: "Pre", data: nil),
        .token(id: decomposed, label: "Dec", data: nil),
      ],
      "composed and decomposed IDs both survive normalize"
    )

    // 6. DocumentPart == uses exact UTF-16 equality for data and text.
    expect(
      DocumentPart.token(id: "a", label: "L", data: "x") != DocumentPart.token(id: "a", label: "L", data: "y"),
      "token data inequality"
    )
    expect(
      DocumentPart.text(precomposed) != DocumentPart.text(decomposed),
      "text exact UTF-16 inequality"
    )

    // 7. plainText joins text and token labels.
    expect(
      TokenDocument.plainText([
        .text("Hi "),
        .token(id: "t1", label: "Customer Name", data: "customer.name"),
        .text("!"),
      ]) == "Hi Customer Name!",
      "plainText joins text and labels"
    )

    // 8. renameConflictingTokens: clashes with existing IDs, keeps IDs not in existingKeys (replaced range), renames repeats within one paste, and uses exact UTF-16 equality.
    var nextGen = 1
    let gen: () -> String = {
      defer { nextGen += 1 }
      return "gen-\(nextGen)"
    }
    let existing: Set<TokenDocument.ExactKey> = [
      TokenDocument.ExactKey("keep-clash"),
      TokenDocument.ExactKey(precomposed),
    ]
    let renamed = TokenDocument.renameConflictingTokens(
      [
        .token(id: "keep-clash", label: "Clash", data: "d1"),
        .token(id: "replaced-id", label: "Replaced", data: "d2"),
        .token(id: "dup-in-paste", label: "FirstDup", data: "d3"),
        .token(id: "dup-in-paste", label: "SecondDup", data: "d4"),
        .token(id: decomposed, label: "Decomposed", data: "d5"),
      ],
      existingKeys: existing,
      generateId: gen
    )
    expect(
      renamed == [
        .token(id: "gen-1", label: "Clash", data: "d1"),
        .token(id: "replaced-id", label: "Replaced", data: "d2"),
        .token(id: "dup-in-paste", label: "FirstDup", data: "d3"),
        .token(id: "gen-2", label: "SecondDup", data: "d4"),
        .token(id: decomposed, label: "Decomposed", data: "d5"),
      ],
      "renameConflictingTokens handles clashes, replaced range, repeats, and exact UTF-16"
    )

    print("TokenDocument Swift tests passed")
  }
}
