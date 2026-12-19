package com.manhazem.amrai

object ArabicText {
    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val PUNCT = Regex("[\\p{Punct}\\u060C\\u061B\\u061F\\u00AB\\u00BB\\u2018\\u2019\\u201C\\u201D\\u2013\\u2014\\u2026]")
    private val SPACES = Regex("\\s+")

    fun normalize(input: String): String {
        var t = input.lowercase()
        t = DIACRITICS.replace(t, "")
        t = t.replace('\u0623', '\u0627')
        t = t.replace('\u0625', '\u0627')
        t = t.replace('\u0622', '\u0627')
        t = t.replace('\u0649', '\u064A')
        t = t.replace('\u0629', '\u0647')
        t = t.replace('\u0624', '\u0648')
        t = t.replace('\u0626', '\u064A')
        t = PUNCT.replace(t, " ")
        t = SPACES.replace(t, " ").trim()
        return t
    }
}
