package com.manhazem.amrai

import android.graphics.Color
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan

/**
 * Turns a model reply into something readable in a chat bubble: the fenced code blocks lose their
 * ``` markers, switch to a monospace font, sit on their own darker background, and are forced
 * left-to-right so Arabic text around them cannot scramble the code.
 */
object ChatMarkdown {

    private const val LTR_START = "\u202A"
    private const val LTR_END = "\u202C"

    fun render(text: String): CharSequence {
        if (!text.contains("```")) return text
        val out = SpannableStringBuilder()
        var last = 0
        for (m in Regex("```([A-Za-z0-9_+.#-]*)\\n([\\s\\S]*?)```").findAll(text)) {
            if (m.range.first > last) out.append(text.substring(last, m.range.first))
            val code = m.groupValues[2].trimEnd()
            val start = out.length
            out.append(LTR_START).append(code).append(LTR_END)
            val end = out.length
            out.setSpan(TypefaceSpan("monospace"), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(ForegroundColorSpan(Color.parseColor("#BFE9D6")), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(BackgroundColorSpan(Color.parseColor("#10151C")), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.append("\n")
            last = m.range.last + 1
        }
        if (last < text.length) out.append(text.substring(last))
        return out
    }
}
