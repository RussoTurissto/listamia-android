package com.listamia.app.ui.text

/**
 * Keeps the first letter of human-readable text uppercase, without changing the rest.
 * A leading web address or email is left alone (these are not ordinary prose).
 */
object TextInputRules {
    fun capitalizeFirstLetter(input: String): String {
        val trimmed = input.trimStart()
        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("www.", ignoreCase = true) ||
            trimmed.startsWith("mailto:", ignoreCase = true)
        ) return input

        val firstToken = trimmed.takeWhile { !it.isWhitespace() }
        if ('@' in firstToken && '.' in firstToken) return input

        val firstLetter = input.indexOfFirst { it.isLetter() }
        if (firstLetter < 0) return input
        val upper = input[firstLetter].uppercaseChar()
        if (upper == input[firstLetter]) return input
        return input.replaceRange(firstLetter, firstLetter + 1, upper.toString())
    }
}
