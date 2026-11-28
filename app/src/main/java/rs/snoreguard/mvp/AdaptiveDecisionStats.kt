package rs.snoreguard.mvp

import org.json.JSONObject

/** Counts changed overlapping AI windows, not prevented alerts or verified errors. */
class AdaptiveDecisionStats {
    data class Snapshot(val enabled: Boolean, val examples: Int,
        val evaluated: Int = 0, val rejected: Int = 0, val added: Int = 0)
    private var evaluated = 0
    private var rejected = 0
    private var added = 0
    fun observe(score: Float, baseline: Float, adjusted: Float) {
        evaluated++
        if (score >= baseline && score < adjusted) rejected++
        if (score < baseline && score >= adjusted) added++
    }
    fun snapshot(enabled: Boolean, examples: Int) =
        Snapshot(enabled, examples, evaluated, rejected, added)

    companion object {
        fun encode(s: Snapshot): JSONObject = JSONObject().put("enabled", s.enabled)
            .put("examples", s.examples).put("evaluated", s.evaluated)
            .put("rejected", s.rejected).put("added", s.added)
        fun read(row: JSONObject?): Snapshot? {
            val obj = row?.optJSONObject("adaptiveStats") ?: return null
            val enabled = obj.opt("enabled") as? Boolean ?: return null
            val values = listOf("examples","evaluated","rejected","added").map { key ->
                val n = (obj.opt(key) as? Number)?.toDouble() ?: return null
                if (!n.isFinite() || n !in 0.0..1_000_000.0 || n % 1.0 != 0.0) return null
                n.toInt()
            }
            val (examples,evaluated,rejected,added) = values
            if (examples > 24 || rejected + added > evaluated ||
                (!enabled && (examples != 0 || rejected != 0 || added != 0)) ||
                (examples < 2 && (rejected != 0 || added != 0))) return null
            return Snapshot(enabled,examples,evaluated,rejected,added)
        }
    }
}
