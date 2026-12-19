package com.manhazem.amrai

/** A fenced code block pulled out of a model reply. */
data class CodeBlock(val lang: String, val code: String) {
    /** What Termux will actually run, or null when this app cannot run that language. */
    val runner: String?
        get() = when (lang.lowercase().trim()) {
            "sh", "bash", "shell", "zsh", "" -> "bash"
            "python", "python3", "py" -> "python3"
            else -> null
        }
}

object CodeBlocks {

    private val FENCE = Regex("```([A-Za-z0-9_+.#-]*)\\n([\\s\\S]*?)```")

    fun extract(text: String): List<CodeBlock> =
        FENCE.findAll(text).map { m ->
            CodeBlock(m.groupValues[1].trim(), m.groupValues[2].trimEnd())
        }.filter { it.code.isNotBlank() }.toList()

    fun first(text: String): CodeBlock? = extract(text).firstOrNull()
}
