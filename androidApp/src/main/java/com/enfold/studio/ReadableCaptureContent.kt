package com.enfold.studio

/** Recognize supported text attachments without rewriting metadata or changing Room queries. */
internal fun Capture.isReadableTextDocument(): Boolean = kind == "file" &&
    (mime == "text/plain" || mime == "text/markdown")
