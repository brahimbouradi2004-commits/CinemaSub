package com.cinemasub.livetranslate.translate

object SubtitleFormatter {

    fun cleanText(raw: String): String {
        return raw
            .replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("^[•\\-–—]+\\s*"), "")
            .trim()
    }

    /**
     * Formats Arabic subtitles into at most [maxLines] balanced cinematic lines.
     * For streaming partial text longer than a screenful, keeps the trailing words
     * so the viewer always sees what is currently being spoken.
     */
    fun formatForOverlay(raw: String, maxLines: Int, isPartial: Boolean): String {
        val cleaned = cleanText(raw)
        if (cleaned.isEmpty()) return ""

        val maxCharsPerLine = if (maxLines <= 1) 48 else 44
        val maxTotalChars = if (maxLines <= 1) 48 else 88

        val clipped = if (cleaned.length <= maxTotalChars) {
            cleaned
        } else if (isPartial) {
            // Keep latest spoken words cleanly on word boundary
            val tail = cleaned.takeLast(maxTotalChars)
            val spaceIdx = tail.indexOf(' ')
            if (spaceIdx in 1..14) tail.substring(spaceIdx + 1).trim() else tail.trim()
        } else {
            val head = cleaned.take(maxTotalChars)
            val lastSpace = head.lastIndexOf(' ')
            if (lastSpace > maxTotalChars / 2) head.substring(0, lastSpace).trim() else head.trim()
        }

        if (maxLines <= 1 || clipped.length <= maxCharsPerLine) {
            return clipped
        }

        // Split near midpoint on a word boundary for balanced cinematic 2-line look
        val mid = clipped.length / 2
        val leftSpace = clipped.lastIndexOf(' ', mid)
        val rightSpace = clipped.indexOf(' ', mid)

        val splitIndex = when {
            leftSpace == -1 && rightSpace == -1 -> return clipped
            leftSpace == -1 -> rightSpace
            rightSpace == -1 -> leftSpace
            (mid - leftSpace) <= (rightSpace - mid) -> leftSpace
            else -> rightSpace
        }

        val line1 = clipped.substring(0, splitIndex).trim()
        val line2 = clipped.substring(splitIndex + 1).trim()
        return if (line2.isEmpty()) line1 else "$line1\n$line2"
    }
}
