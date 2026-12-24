package rs.snoreguard.mvp

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("snoreguard_settings", Context.MODE_PRIVATE)

    var phoneVibration: Boolean
        get() = prefs.getBoolean("phone_vibration", false)
        set(value) { prefs.edit().putBoolean("phone_vibration", value).apply() }

    /** Experimental reduction of later alerts; off for all existing installs. */
    var smartFollowups: Boolean
        get() = prefs.getBoolean("smart_followups", false)
        set(value) { prefs.edit().putBoolean("smart_followups", value).apply() }

    /** Uses only manually reviewed local WAV clips; can be disabled at any time. */
    var adaptiveDetection: Boolean
        get() = prefs.getBoolean("adaptive_detection", true)
        set(value) { prefs.edit().putBoolean("adaptive_detection", value).apply() }

    /** Shows diagnostics and detailed analytics; off by default so the app stays simple. */
    var advancedMode: Boolean
        get() = prefs.getBoolean("advanced_mode", false)
        set(value) { prefs.edit().putBoolean("advanced_mode", value).apply() }

    var sensitivity: Sensitivity
        get() = Sensitivity.fromStored(prefs.getString("sensitivity", null))
        set(value) { prefs.edit().putString("sensitivity", value.name).apply() }

    var alertMode: AlertMode
        get() = AlertMode.fromStored(prefs.getString("alert_mode", null))
        set(value) { prefs.edit().putString("alert_mode", value.name).apply() }

    var alarmPlan: AlarmPlan
        get() = AlarmPlan.fitted(alertMode.steps,
            prefs.getInt("alarm_interval", 16).takeIf { it in AlarmPlan.INTERVALS } ?: 16,
            prefs.getInt("alarm_cooldown", 60).takeIf { it in AlarmPlan.COOLDOWNS } ?: 60,
            prefs.getBoolean("alarm_progressive", false))
        set(value) {
            val mode = AlertMode.values().first { it.steps == value.steps }
            prefs.edit().putString("alert_mode", mode.name)
                .putInt("alarm_interval", value.intervalSeconds)
                .putInt("alarm_cooldown", value.cooldownSeconds)
                .putBoolean("alarm_progressive", value.progressive).apply()
        }

    var watchConfirmationAt: Long
        get() = prefs.getLong("watch_confirmation_at",0L)
        private set(value) { prefs.edit().putLong("watch_confirmation_at",value).apply() }
    fun clearWatchConfirmation() {
        prefs.edit().remove("watch_confirmation_at").remove("watch_confirmation_plan").apply()
    }
    fun confirmWatch(at: Long, fingerprint: String) {
        require(at > 0)
        prefs.edit().putLong("watch_confirmation_at",at)
            .putString("watch_confirmation_plan",fingerprint).apply()
    }
    fun watchConfirmed(now: Long = System.currentTimeMillis()): Boolean =
        ProductionReadiness.confirmationValid(now,watchConfirmationAt,
            prefs.getString("watch_confirmation_plan",null),
            ProductionReadiness.alarmFingerprint(alarmPlan,phoneVibration))

    /** Null until the user picks a watch; installs that already have nights migrate to Huawei. */
    var watchProfile: WatchProfile?
        get() = WatchProfile.fromStored(prefs.getString("watch_profile", null))
        set(value) { prefs.edit().apply { if (value == null) remove("watch_profile") else putString("watch_profile", value.name) }.apply() }

    /** Profile used for guidance texts; a generic watch until one is chosen. */
    val watch: WatchProfile get() = watchProfile ?: WatchProfile.OTHER

    var appearance: String
        get() = prefs.getString("appearance", "dark")?.takeIf { it in listOf("dark","light","system") } ?: "dark"
        set(value) { require(value in listOf("dark","light","system")); prefs.edit().putString("appearance",value).apply() }

    /** Local time, minute of day. Editing the window affects the next start. */
    var windowStartMinutes: Int
        get() = prefs.getInt("window_start", 22 * 60).coerceIn(0, 1439)
        set(value) {
            require(value in 0..1439)
            prefs.edit().putInt("window_start", value).apply()
        }

    var windowEndMinutes: Int
        get() = prefs.getInt("window_end", 8 * 60).coerceIn(0, 1439)
        set(value) {
            require(value in 0..1439)
            prefs.edit().putInt("window_end", value).apply()
        }

    /** OFF by default. Enables short WAV evidence clips, not continuous recording. */
    var saveSnoreClips: Boolean
        get() = prefs.getBoolean("save_snore_clips", false)
        set(value) { prefs.edit().putBoolean("save_snore_clips", value).apply() }

    fun windowStart(): java.time.LocalTime =
        java.time.LocalTime.of(windowStartMinutes / 60, windowStartMinutes % 60)

    fun windowEnd(): java.time.LocalTime =
        java.time.LocalTime.of(windowEndMinutes / 60, windowEndMinutes % 60)

    companion object {
        fun timeLabel(minutes: Int): String =
            String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

        const val MIN_RMS = 0.0025f // Suppress near-silence only.
    }
}
