package com.margelo.nitro.tokenfield

import java.util.UUID

sealed interface DocumentPart {
  data class Text(val text: String) : DocumentPart
  data class Token(val id: String, val label: String, val data: String?) : DocumentPart
}

object TokenDocument {
  const val OBJECT_CHAR: Char = '\uFFFC'

  fun stripObjectReplacement(text: String): String {
    if (!text.contains(OBJECT_CHAR)) return text
    return buildString(text.length) {
      for (ch in text) {
        if (ch != OBJECT_CHAR) append(ch)
      }
    }
  }

  /** Drops empty text, merges adjacent text, removes U+FFFC from text, and keeps the first token per ID. */
  fun normalize(parts: List<DocumentPart>): List<DocumentPart> {
    val seenIds = HashSet<String>()
    val out = ArrayList<DocumentPart>(parts.size)

    for (part in parts) {
      when (part) {
        is DocumentPart.Text -> {
          val cleaned = stripObjectReplacement(part.text)
          if (cleaned.isEmpty()) continue
          val prev = out.lastOrNull()
          if (prev is DocumentPart.Text) {
            out[out.lastIndex] = DocumentPart.Text(prev.text + cleaned)
          } else {
            out.add(DocumentPart.Text(cleaned))
          }
        }
        is DocumentPart.Token -> {
          if (seenIds.add(part.id)) {
            out.add(part)
          }
        }
      }
    }

    return out
  }

  /** Joins text segments with token labels for plain-text clipboard export. */
  fun plainText(parts: List<DocumentPart>): String = buildString {
    for (part in parts) {
      when (part) {
        is DocumentPart.Text -> append(part.text)
        is DocumentPart.Token -> append(part.label)
      }
    }
  }

  /** Renames pasted tokens whose ID clashes with [existingIds] or repeats within [parts]. */
  fun renameConflictingTokens(
    parts: List<DocumentPart>,
    existingIds: Set<String>,
    generateId: () -> String = { UUID.randomUUID().toString() },
  ): List<DocumentPart> {
    val usedIds = HashSet<String>(existingIds)
    val out = ArrayList<DocumentPart>(parts.size)
    for (part in parts) {
      when (part) {
        is DocumentPart.Text -> out.add(part)
        is DocumentPart.Token -> {
          var finalId = part.id
          while (!usedIds.add(finalId)) {
            finalId = generateId()
          }
          out.add(DocumentPart.Token(finalId, part.label, part.data))
        }
      }
    }
    return out
  }
}
