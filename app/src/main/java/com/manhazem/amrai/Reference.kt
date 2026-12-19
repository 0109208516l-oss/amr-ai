package com.manhazem.amrai

/** One chunk of the programming reference: a topic, or a piece of a big topic. */
data class RefSection(val title: String, val body: String) {
    val text: String get() = "## $title\n$body"
}

/**
 * The reference is Markdown. Chunks are H3 (`### `) inside their H2 (`## `), because the big
 * topics split cleanly that way; an H2 with no H3 inside it becomes one chunk on its own.
 * Titles read «JavaScript › الدوال» so a chunk always says where it came from.
 */
object ReferenceParser {

    fun parse(raw: String): List<RefSection> {
        val out = ArrayList<RefSection>()
        var h2 = ""
        var h3: String? = null
        val body = StringBuilder()

        fun flush() {
            val text = body.toString().trim()
            if (text.isEmpty()) return
            val title = when {
                h3 != null && h2.isNotEmpty() -> "$h2 › $h3"
                h3 != null -> h3!!
                h2.isNotEmpty() -> h2
                else -> return
            }
            out.add(RefSection(title, text))
            body.setLength(0)
        }

        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("## ") -> {
                    flush()
                    h2 = trimmed.removePrefix("## ").trim()
                    h3 = null
                }
                trimmed.startsWith("### ") -> {
                    flush()
                    h3 = trimmed.removePrefix("### ").trim()
                }
                trimmed.startsWith("# ") -> {
                    // document title, not a section
                }
                else -> if (h2.isNotEmpty()) body.append(line).append('\n')
            }
        }
        flush()
        return out
    }
}

/**
 * Picks the few chunks that actually belong to the question, inside a hard character budget.
 * Deliberately simple: word overlap, title matches weigh more. No embeddings, no network.
 */
object ReferenceRetriever {

    /** Chunks and characters each engine is allowed to carry. */
    object Budget {
        const val GEMINI_SECTIONS = 4
        const val GEMINI_CHARS = 4000
        const val LOCAL_SECTIONS = 2
        const val LOCAL_CHARS = 900
    }

    private val PROGRAMMING_WORDS = setOf(
        "html", "css", "javascript", "js", "json", "api", "http", "https", "git", "github",
        "سيرفر", "كود", "كودينج", "برمجه", "برمجة", "متصفح", "موقع", "مواقع", "صفحه",
        "دالة", "داله", "دوال", "متغير", "مكتبه", "خطا", "اخطاء", "غلط", "ايرور", "error",
        "debug", "ديبلج", "استضافه", "استضافة", "دومين", "لينك", "رابط", "اندرويد",
        "تطبيق", "برنامج", "باك اند", "فرونت", "داتا", "داتابيز", "قاعده بيانات",
        "database", "sql", "php", "python", "kotlin", "java", "react", "node", "npm",
        "terminal", "تيرمنال", "ارفاعي", "رفع", "deploy", "دبلوي", "fetch", "array",
        "object", "كائن", "مصفوفه", "لوب", "for", "while", "function", "class", "css"
    )

    private val STOP = setOf(
        "من", "في", "على", "عن", "الى", "او", "و", "ثم", "ده", "دي", "دا", "ايه", "ازاي",
        "كيف", "هو", "هي", "انا", "انت", "مع", "كل", "بس", "عشان", "ليه", "امتى", "the",
        "a", "an", "to", "of", "and", "or", "is", "it", "how", "what", "why", "in", "on",
        "ممكن", "عايز", "اعمل", "اشرح", "قولي", "ليه"
    )

    fun tokens(text: String): List<String> {
        val norm = ArabicText.normalize(text)
        return norm.split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP }
    }

    fun looksLikeProgramming(question: String): Boolean {
        val norm = ArabicText.normalize(question)
        if (norm.isEmpty()) return false
        for (w in PROGRAMMING_WORDS) {
            if (norm.contains(ArabicText.normalize(w))) return true
        }
        return false
    }

    /** Chosen chunks, best score first, never over [maxSections] or [maxChars]. */
    fun pick(sections: List<RefSection>, question: String, maxSections: Int, maxChars: Int): List<RefSection> {
        val q = tokens(question).toSet()
        if (q.isEmpty()) return emptyList()
        val scored = sections.map { s ->
            val titleTokens = tokens(s.title).toSet()
            val bodyTokens = tokens(s.body).toSet()
            var score = 0
            for (t in q) {
                if (t in titleTokens) score += 3
                if (t in bodyTokens) score += 1
            }
            s to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }

        val chosen = ArrayList<RefSection>()
        var chars = 0
        for ((section, _) in scored) {
            if (chosen.size >= maxSections) break
            val add = section.text.length + 2
            if (chars + add > maxChars) continue
            chosen.add(section)
            chars += add
        }
        return chosen
    }

    fun render(chosen: List<RefSection>): String {
        if (chosen.isEmpty()) return ""
        val sb = StringBuilder()
        for (s in chosen) sb.append(s.text).append("\n\n")
        return sb.toString().trim()
    }
}
