import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# parse: strip the note line from the corrected body when it is safe to do so
sub('app/src/main/java/com/manhazem/amrai/CodeReviewer.kt',
    '''    fun parse(reply: String): Pair<String, String>? {
        val blocks = CodeBlocks.extract(reply)
        if (blocks.isEmpty()) return null
        val note = reply.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("```") && !it.startsWith("#") }
            ?.take(160)
            ?: "راجعت الكود."
        return note to reply.trim()
    }''',
    '''    fun parse(reply: String): Pair<String, String>? {
        val blocks = CodeBlocks.extract(reply)
        if (blocks.isEmpty()) return null
        val lines = reply.trim().lines()
        val noteIndex = lines.indexOfFirst { it.isNotBlank() }
        val rawNote = if (noteIndex >= 0) lines[noteIndex].trim() else ""
        val note = if (rawNote.isEmpty() || rawNote.startsWith("```")) "راجعت الكود." else rawNote.take(160)
        var body = reply.trim()
        if (noteIndex >= 0 && !rawNote.startsWith("```")) {
            val rest = lines.drop(noteIndex + 1).joinToString("\\n").trim()
            // only drop the line when what remains still carries the code
            if (CodeBlocks.extract(rest).isNotEmpty()) body = rest
        }
        return note to body
    }''')

# MainActivity: run the review pass for code answers
sub('app/src/main/java/com/manhazem/amrai/MainActivity.kt',
    '''            responder.respond(PromptBuilder.build(base, text, sections, local), history)
        }''',
    '''            val first = responder.respond(PromptBuilder.build(base, text, sections, local), history)
            first.mapCatching { answer ->
                val (finalText, note) = CodeReviewer.review(responder, answer, local)
                if (note != null) finalText + "\\n\\n— " + note else finalText
            }
        }''')

print("review pass wired")
