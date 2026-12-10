package com.margelo.nitro.tokenfield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TokenDocumentTest {
  @Test
  fun mergesAdjacentTextAndDropsEmpty() {
    val result = TokenDocument.normalize(
      listOf(
        DocumentPart.Text("a"),
        DocumentPart.Text(""),
        DocumentPart.Text("b"),
      ),
    )
    assertEquals(listOf(DocumentPart.Text("ab")), result)
  }

  @Test
  fun stripsObjectReplacementFromText() {
    val result = TokenDocument.normalize(listOf(DocumentPart.Text("x\uFFFCy")))
    assertEquals(listOf(DocumentPart.Text("xy")), result)
  }

  @Test
  fun duplicateTokenIdKeepsFirst() {
    val result = TokenDocument.normalize(
      listOf(
        DocumentPart.Token("t1", "First", "a"),
        DocumentPart.Token("t1", "Second", "b"),
      ),
    )
    assertEquals(listOf(DocumentPart.Token("t1", "First", "a")), result)
  }

  @Test
  fun dropsEmptyTextBetweenAdjacentTokens() {
    val result = TokenDocument.normalize(
      listOf(
        DocumentPart.Token("t1", "One", null),
        DocumentPart.Text(""),
        DocumentPart.Token("t2", "Two", null),
      ),
    )
    assertEquals(
      listOf(
        DocumentPart.Token("t1", "One", null),
        DocumentPart.Token("t2", "Two", null),
      ),
      result,
    )
  }

  @Test
  fun preservesComposedAndDecomposedIdsAsDistinct() {
    val precomposed = "\u00E9"
    val decomposed = "e\u0301"
    val result = TokenDocument.normalize(
      listOf(
        DocumentPart.Token(precomposed, "Pre", null),
        DocumentPart.Token(decomposed, "Dec", null),
      ),
    )
    assertEquals(
      listOf(
        DocumentPart.Token(precomposed, "Pre", null),
        DocumentPart.Token(decomposed, "Dec", null),
      ),
      result,
    )
    assertNotEquals(
      DocumentPart.Token("a", "L", "x"),
      DocumentPart.Token("a", "L", "y"),
    )
    assertNotEquals(
      DocumentPart.Text(precomposed),
      DocumentPart.Text(decomposed),
    )
  }

  @Test
  fun plainTextJoinsTextAndTokenLabels() {
    val plain = TokenDocument.plainText(
      listOf(
        DocumentPart.Text("Hi "),
        DocumentPart.Token("t1", "Customer Name", "customer.name"),
        DocumentPart.Text("!"),
      ),
    )
    assertEquals("Hi Customer Name!", plain)
  }

  @Test
  fun renameConflictingTokensHandlesClashesReplacedRangeAndRepeats() {
    var nextGen = 1
    val existing = setOf("keep-clash", "\u00E9")
    val renamed = TokenDocument.renameConflictingTokens(
      parts = listOf(
        DocumentPart.Token("keep-clash", "Clash", "d1"),
        DocumentPart.Token("replaced-id", "Replaced", "d2"),
        DocumentPart.Token("dup-in-paste", "FirstDup", "d3"),
        DocumentPart.Token("dup-in-paste", "SecondDup", "d4"),
        DocumentPart.Token("e\u0301", "Decomposed", "d5"),
      ),
      existingIds = existing,
      generateId = { "gen-${nextGen++}" },
    )
    assertEquals(
      listOf(
        DocumentPart.Token("gen-1", "Clash", "d1"),
        DocumentPart.Token("replaced-id", "Replaced", "d2"),
        DocumentPart.Token("dup-in-paste", "FirstDup", "d3"),
        DocumentPart.Token("gen-2", "SecondDup", "d4"),
        DocumentPart.Token("e\u0301", "Decomposed", "d5"),
      ),
      renamed,
    )
  }
}
