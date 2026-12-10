package com.margelo.nitro.tokenfield

/** In-process clipboard cache tied to a primary clip write by a per-copy nonce. Main thread only. */
internal object TokenClipboard {
  const val NONCE_KEY = "com.grego5.tokenfield.nonce"

  class Entry(
    val nonce: String,
    val parts: List<DocumentPart>,
  )

  var entry: Entry? = null
}
