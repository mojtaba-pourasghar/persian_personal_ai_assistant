package ir.alita.assistant

import ir.alita.core.domain.action.PlannedStep

/**
 * Learning from behaviour: finds actions the user repeats and proposes a voice shortcut.
 * Only suggestions are produced; nothing is created without the user's confirmation, and
 * sensitive steps keep their confirmation requirements when run from a shortcut.
 */
object BehaviorMiner {
    data class Run(val utterance: String, val steps: List<PlannedStep>, val at: Long, val success: Boolean, val fromCommand: Boolean)

    data class Suggestion(val signature: String, val title: String, val steps: List<PlannedStep>, val occurrences: Int)

    private fun sig(steps: List<PlannedStep>) = steps.joinToString("|") { "${it.action}:${it.target ?: ""}:${it.value ?: ""}" }

    fun mine(
        runs: List<Run>,
        existingSignatures: Set<String>,
        now: Long,
        windowMillis: Long = 14L * 24 * 3600 * 1000,
        minOccurrences: Int = 3,
        chainGapMillis: Long = 120_000,
    ): List<Suggestion> {
        val recent = runs.filter { it.success && !it.fromCommand && now - it.at <= windowMillis }.sortedBy { it.at }
        val out = mutableMapOf<String, Suggestion>()

        // 1) The same multi-intent request repeated.
        recent.groupBy { sig(it.steps) }.forEach { (s, group) ->
            if (group.size >= minOccurrences && s !in existingSignatures && group[0].steps.isNotEmpty()) {
                out[s] = Suggestion(s, "«${group.last().utterance}» را ${group.size} بار گفتی. میانبر صوتی بسازم؟", group[0].steps, group.size)
            }
        }
        // 2) Two requests that repeatedly follow each other within a short gap.
        val pairs = mutableMapOf<String, MutableList<Pair<Run, Run>>>()
        for (i in 0 until recent.size - 1) {
            val a = recent[i]; val b = recent[i + 1]
            if (b.at - a.at <= chainGapMillis && sig(a.steps) != sig(b.steps)) {
                pairs.getOrPut(sig(a.steps + b.steps)) { mutableListOf() } += a to b
            }
        }
        pairs.forEach { (s, list) ->
            if (list.size >= minOccurrences && s !in existingSignatures && s !in out) {
                val (a, b) = list.last()
                out[s] = Suggestion(s, "معمولاً بعد از «${a.utterance}» می‌گویی «${b.utterance}». یک فرمان برای هر دو بسازم؟", a.steps + b.steps, list.size)
            }
        }
        return out.values.sortedByDescending { it.occurrences }
    }
}
