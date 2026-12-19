package com.manhazem.amrai

/** Gives a code block a real file name, from what the code actually is. */
object FileNames {

    fun forBlock(block: CodeBlock, index: Int = 0): String {
        val code = block.code
        return when (block.lang.lowercase().trim()) {
            "html", "htm" -> "index.html"
            "css" -> "style.css"
            "js", "javascript", "mjs" -> "main.js"
            "json" -> "data.json"
            "md", "markdown" -> "README.md"
            "sql" -> "query.sql"
            "xml" -> "layout.xml"
            "yml", "yaml" -> "config.yml"
            "sh", "bash", "shell", "zsh" -> "run.sh"
            "python", "python3", "py" -> "main.py"
            "kotlin", "kt" -> kotlinName(code) ?: "Main.kt"
            "java" -> javaName(code) ?: "Main.java"
            "php" -> "index.php"
            "txt", "" -> guessFromBody(code, index)
            else -> "code.${
                block.lang.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "txt" }
            }"
        }
    }

    private fun javaName(code: String): String? =
        Regex("(?:public\\s+)?(?:final\\s+)?class\\s+([A-Za-z_][A-Za-z0-9_]*)")
            .find(code)?.groupValues?.get(1)?.let { "$it.java" }

    private fun kotlinName(code: String): String? =
        Regex("(?:class|object)\\s+([A-Za-z_][A-Za-z0-9_]*)")
            .find(code)?.groupValues?.get(1)?.let { "$it.kt" }

    private fun guessFromBody(code: String, index: Int): String = when {
        code.contains("<html", ignoreCase = true) -> "index.html"
        code.contains("<style") || code.contains("body {") -> "style.css"
        code.contains("document.") || code.contains("console.log") -> "main.js"
        code.contains("<?php") -> "index.php"
        code.trimStart().startsWith("{") || code.trimStart().startsWith("[") -> "data.json"
        else -> if (index > 0) "file$index.txt" else "code.txt"
    }

    /** Names for every block in one answer, kept unique so a zip cannot collide. */
    fun forAnswer(blocks: List<CodeBlock>): List<String> {
        val used = HashMap<String, Int>()
        return blocks.mapIndexed { i, b ->
            val base = forBlock(b, i)
            val n = used.getOrDefault(base, 0) + 1
            used[base] = n
            if (n == 1) base else base.replaceFirst(".", "_$n.")
        }
    }
}
