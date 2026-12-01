package ir.alita.assistant

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep

/** Compact, dependency-free text encoding of steps (used for learning suggestions). */
object StepCodec {
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("=", "\\e").replace(";", "\\s")
    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                sb.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; 'e' -> '='; 's' -> ';'; else -> s[i + 1] }); i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    fun encode(steps: List<PlannedStep>): String = steps.joinToString("\n") { s ->
        listOf(s.action.name, esc(s.target ?: ""), esc(s.value ?: ""), s.params.entries.joinToString(";") { esc(it.key) + "=" + esc(it.value) }).joinToString("\t")
    }

    fun decode(text: String): List<PlannedStep> = text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        val parts = line.split("\t")
        val action = ActionType.fromName(parts[0]) ?: return@mapNotNull null
        val params = parts.getOrNull(3)?.takeIf { it.isNotEmpty() }?.split(";")?.associate { kv ->
            val i = kv.indexOf('=')
            unesc(kv.substring(0, i)) to unesc(kv.substring(i + 1))
        } ?: emptyMap()
        PlannedStep(action, parts.getOrNull(1)?.let(::unesc)?.ifEmpty { null }, parts.getOrNull(2)?.let(::unesc)?.ifEmpty { null }, params)
    }
}
