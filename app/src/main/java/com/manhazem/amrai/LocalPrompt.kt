package com.manhazem.amrai

/**
 * The on-device model has no separate system-prompt slot, so the persona, his rules and the
 * recent turns are folded into one plain prompt.
 */
object LocalPrompt {

    private const val TAIL = "\nAMR Ai (رد قصير جدًا، سطر أو سطرين، بالمصري):\n"

    fun build(system: String, history: List<Msg>, maxTurns: Int = 6): String {
        val sb = StringBuilder()
        sb.append(system.trim()).append("\n\n")
        sb.append("اتكلم بالمصري، ونفّذ اللي اتطلب منك في سطر أو سطرين بس.\n\n")
        val recent = history.filter { !it.blocked }.takeLast(maxTurns)
        if (recent.isNotEmpty()) {
            sb.append("المحادثة:\n")
            for (m in recent) {
                if (m.fromUser) sb.append("المستخدم: ").append(m.text.trim()).append("\n")
                else sb.append("AMR Ai: ").append(m.text.trim()).append("\n")
            }
        }
        sb.append(TAIL)
        return sb.toString()
    }
}
