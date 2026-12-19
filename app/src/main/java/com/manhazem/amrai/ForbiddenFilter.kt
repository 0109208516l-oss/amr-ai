package com.manhazem.amrai

object ForbiddenFilter {

    /** Little words that carry no topic on their own. */
    private val STOP = setOf(
        "عن", "في", "من", "علي", "الى", "او", "و", "ثم", "اي", "ايه",
        "ازاي", "كيف", "اللي", "ده", "دي", "ع", "مع", "كل", "اي"
    )

    /** «المواقع» -> «مواقع», «والقذف» -> «قذف». */
    private fun stem(word: String): String {
        var w = word
        while (true) {
            val next = when {
                w.startsWith("و") -> w.substring(1)
                w.startsWith("ال") -> w.substring(2)
                else -> w
            }
            if (next == w || next.isEmpty()) break
            w = next
        }
        return w
    }

    /**
     * Returns the forbidden item that matched, or null when the text is clean.
     *
     * Two ways an item bites:
     *  1. the whole item appears in the text («الإباحية» inside «عايز أشوف الإباحية»), or
     *  2. a distinctive word of the item (5+ letters once «ال»/«و» are stripped) appears,
     *     so a label like «الكلام عن السياسة» still stops a question about «السياسة».
     */
    fun match(text: String, items: List<String>): String? {
        val hay = ArabicText.normalize(text)
        if (hay.isEmpty()) return null
        for (item in items) {
            val needle = ArabicText.normalize(item)
            if (needle.isEmpty()) continue
            if (hay.contains(needle)) return item
            for (word in needle.split(' ')) {
                if (word.isEmpty() || word in STOP) continue
                val s = stem(word)
                if (s.length >= 5 && hay.contains(s)) return item
            }
        }
        return null
    }
}
