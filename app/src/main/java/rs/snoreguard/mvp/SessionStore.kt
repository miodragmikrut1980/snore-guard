package rs.snoreguard.mvp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Private app storage. No raw microphone data, recordings, or network uploads. */
class SessionStore(context: Context) {
    companion object {
        private val lock = Any()
        const val MAX_HISTORY = 365
        const val MAX_BACKUP_BYTES = SessionIntegrity.MAX_BACKUP_BYTES
        const val PAUSES = "pausesV1"
        const val PAUSE_COUNT = "pauseCountV1"
        const val MAX_PAUSES = 300
    }
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("snoreguard_sessions", Context.MODE_PRIVATE)
    /**
     * The live session and last error live in their own small file. SharedPreferences rewrites
     * a whole file on every apply(), so keeping them next to up to 365 nights of history meant
     * rewriting the full history every few seconds all night.
     */
    private val live = context.getSharedPreferences("snoreguard_active", Context.MODE_PRIVATE)

    init {
        synchronized(lock) {
            if (prefs.contains("active") || prefs.contains("error")) {
                val editor = live.edit()
                prefs.getString("active", null)?.let { if (!live.contains("active")) editor.putString("active", it) }
                prefs.getString("error", null)?.let { if (!live.contains("error")) editor.putString("error", it) }
                if (editor.commit()) prefs.edit().remove("active").remove("error").commit()
            }
        }
    }

    fun begin(
        sensitivity: Sensitivity = Sensitivity.HIGH,
        mode: AlertMode = AlertMode.STRONG,
        windowStart: Int = 22 * 60,
        windowEnd: Int = 8 * 60,
        isTest: Boolean = false,
        plan: AlarmPlan = AlarmPlan(mode.steps)
    ) = synchronized(lock) {
        val active = JSONObject()
            .put("start", System.currentTimeMillis())
            .put("end", 0L)
            .put("snoreFrames", 0)
            // New sessions sample overlapping 975 ms windows every 250 ms.
            // Old history without hopMs still uses its original 975 ms unit.
            .put("hopMs", 250)
            .put("detectorVersion", "breaths_v1")
            .put("sensitivity", sensitivity.name)
            .put("threshold", sensitivity.modelThreshold.toDouble())
            .put("alertMode", mode.name)
            .put("alarmPlanV1", encodeAlarmPlan(plan))
            .put("plannedSeriesV1", JSONObject().apply { for (s in 1..AlarmPlan.MAX_STEPS) put(s.toString(), 0) })
            .put("analysedFrames", 0)
            .put("maxInferenceGapMs", 0)
            .put("inferenceGaps5s", 0)
            .put("lastUpdate", System.currentTimeMillis())
            .put("stopReason", "")
            .put("timelineVersion", 1)
            .put("hourly", JSONObject())
            .put("hourlyNotifications", JSONObject())
            .put("eventOffsetsV1", "").put("notificationOffsetsV1", "")
            .put(PAUSE_COUNT, 0)
            .put("windowStart", windowStart)
            .put("windowEnd", windowEnd)
            .put("isTest", isTest)
            .put("episodes", 0)
            .put("cooldownEpisodesV1", 0)
            .put("alerts", 0)
            .put("notifications", 0)
            .put("reliabilityV1", JSONObject()
                .put("blocked", 0).put("sendErrors", 0).put("failedFirst", 0)
                .put("startupStalls", 0).put("microphoneStalls", 0).put("aiStalls", 0)
                .put("storageStalls", 0).put("workerErrors", 0).put("maxObservedStallMs", 0L)
                .put("batteryExemptAtStart", appContext.getSystemService(android.os.PowerManager::class.java)
                    .isIgnoringBatteryOptimizations(appContext.packageName))
                .put("powerSaveAtStart", appContext.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode))
            .put("lastScore", 0.0)
            .put("modelActive", false)
            .put("alertResponse", AlertResponseRecord.encode(AlertResponseTracker.Snapshot()))
            .put("smartFollowups", Settings(appContext).smartFollowups && !isTest)
        live.edit().putString("active", active.toString()).putString("error", "").apply()
    }

    fun update(
        engine: SnoreEngine,
        lastScore: Float,
        modelActive: Boolean,
        maxInferenceGapMs: Long = 0L,
        inferenceGaps5s: Int = 0,
        responseSnapshot: AlertResponseTracker.Snapshot? = null,
        adaptiveSnapshot: AdaptiveDecisionStats.Snapshot? = null
    ) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        active.put("maxInferenceGapMs", maxInferenceGapMs.coerceAtLeast(0L))
            .put("inferenceGaps5s", inferenceGaps5s.coerceAtLeast(0))
            .put("analysedFrames", engine.analysedFrames)
            .put("lastUpdate", System.currentTimeMillis())
            .put("snoreFrames", engine.snoreFrames)
            .put("episodes", engine.episodes)
            .put("cooldownEpisodesV1", engine.cooldownEpisodes)
            .put("alerts", engine.alerts)
            .put("lastScore", lastScore.toDouble())
            .put("modelActive", modelActive)
        responseSnapshot?.let { active.put("alertResponse", AlertResponseRecord.encode(it)) }
        adaptiveSnapshot?.let { active.put("adaptiveStats", AdaptiveDecisionStats.encode(it)) }
        live.edit().putString("active", active.toString()).apply()
    }

    /**
     * Only DISTINCT snore events are counted (not overlapping AI windows).
     * Local clock hour labels are from 22:00 to 07:59. No raw audio is saved.
     */
    fun recordSnoreAt(timestampMillis: Long) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        val hour = Calendar.getInstance().apply { timeInMillis = timestampMillis }
            .get(Calendar.HOUR_OF_DAY)
        val histogram = active.optJSONObject("hourly") ?: JSONObject()
        val key = String.format(Locale.ROOT, "%02d", hour)
        histogram.put(key, histogram.optInt(key, 0) + 1)
        active.put("hourly", histogram)
        recordOffset(active, "eventOffsetsV1", timestampMillis, SleepTimeline.SNORE_LIMIT)
        live.edit().putString("active", active.toString()).apply()
    }

    /** Actual posted notifications (up to three per confirmed alert series). */
    fun incrementNotifications() = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        active.put("notifications", active.optInt("notifications") + 1)
        val histogram = active.optJSONObject("hourlyNotifications") ?: JSONObject()
        val key = String.format(Locale.ROOT, "%02d", Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        histogram.put(key, histogram.optInt(key, 0) + 1)
        active.put("hourlyNotifications", histogram)
        recordOffset(active, "notificationOffsetsV1", System.currentTimeMillis(), SleepTimeline.ALERT_LIMIT)
        live.edit().putString("active", active.toString()).apply()
    }

    fun recordPlannedSeries(steps: Int) = synchronized(lock) {
        if (steps !in 1..AlarmPlan.MAX_STEPS) return@synchronized
        val active = activeOrNull() ?: return@synchronized
        val counts = active.optJSONObject("plannedSeriesV1") ?: return@synchronized
        val key = steps.toString()
        counts.put(key, counts.optInt(key)+1)
        live.edit().putString("active",active.toString()).apply()
    }

    private fun encodeAlarmPlan(plan: AlarmPlan): JSONObject = JSONObject()
        .put("steps",plan.steps).put("intervalSeconds",plan.intervalSeconds)
        .put("cooldownSeconds",plan.cooldownSeconds).put("progressive",plan.progressive)

    private fun decodeAlarmPlan(raw: JSONObject): AlarmPlan {
        fun integer(key: String): Int {
            val n = (raw.opt(key) as? Number)?.toDouble()
                ?: throw IllegalArgumentException("Neispravan plan alarma.")
            require(n.isFinite() && n in 0.0..1000.0 && n % 1.0 == 0.0)
            return n.toInt()
        }
        val progressive = raw.opt("progressive") as? Boolean
            ?: throw IllegalArgumentException("Neispravan plan alarma.")
        return AlarmPlan(integer("steps"),integer("intervalSeconds"),integer("cooldownSeconds"),progressive)
    }

    private fun updateReliability(change: (JSONObject) -> Unit) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        val r = active.optJSONObject("reliabilityV1") ?: return@synchronized
        change(r)
        active.put("reliabilityV1", r)
        live.edit().putString("active", active.toString()).apply()
    }

    /** Time Android delivered silence because a call or another app took the microphone (API 29+). */
    fun recordMicSilenced(totalMs: Long, episodes: Int) = updateReliability { r ->
        r.put("micSilencedMs", totalMs.coerceAtLeast(0L))
        r.put("micSilencedEpisodes", episodes.coerceAtLeast(0))
    }

    fun recordNotificationFailure(blocked: Boolean, step: Int) = updateReliability { r ->
        val key = if (blocked) "blocked" else "sendErrors"
        r.put(key, r.optInt(key) + 1)
        if (step == 1) r.put("failedFirst", r.optInt("failedFirst") + 1)
    }

    fun recordWorkerFailure() = updateReliability { r ->
        r.put("workerErrors", r.optInt("workerErrors") + 1)
    }

    fun recordWatchdog(incident: NightWatchdog.Incident) = updateReliability { r ->
        val key = when (incident.phase) {
            NightWatchdog.Phase.STARTUP -> "startupStalls"
            NightWatchdog.Phase.MICROPHONE -> "microphoneStalls"
            NightWatchdog.Phase.AI -> "aiStalls"
            NightWatchdog.Phase.STORAGE -> "storageStalls"
        }
        r.put(key, r.optInt(key) + 1)
        r.put("maxObservedStallMs", maxOf(r.optLong("maxObservedStallMs"), incident.elapsedMs))
    }

    /** One quiet pause after snoring (wellness heuristic, see [PauseDetector]); stored as [offset s, duration s, ending]. */
    fun recordPause(startMillis: Long, durationMs: Long, ending: Int) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        val start = active.optLong("start")
        if (start <= 0 || startMillis < start) return@synchronized
        active.put(PAUSE_COUNT, active.optInt(PAUSE_COUNT) + 1)
        val list = active.optJSONArray(PAUSES) ?: JSONArray()
        if (list.length() < MAX_PAUSES) {
            list.put(JSONArray().put((startMillis - start) / 1000L).put((durationMs / 1000L).coerceIn(10L, 120L)).put(ending))
            active.put(PAUSES, list)
        }
        live.edit().putString("active", active.toString()).apply()
    }

    private fun validatePauses(obj: JSONObject) {
        if (!obj.has(PAUSES) && !obj.has(PAUSE_COUNT)) return
        val count = (obj.opt(PAUSE_COUNT) as? Number)?.toDouble() ?: 0.0
        require(count.isFinite() && count % 1.0 == 0.0 && count in 0.0..100_000.0) { "Neispravan broj pauza." }
        val list = obj.optJSONArray(PAUSES) ?: return
        require(list.length() <= MAX_PAUSES && list.length() <= count) { "Neispravne pauze." }
        val duration = (obj.optLong("end") - obj.optLong("start")) / 1000L
        for (i in 0 until list.length()) {
            val row = list.optJSONArray(i) ?: error("Neispravne pauze.")
            require(row.length() == 3) { "Neispravne pauze." }
            val offset = (row.opt(0) as? Number)?.toLong() ?: error("Neispravne pauze.")
            val seconds = (row.opt(1) as? Number)?.toLong() ?: error("Neispravne pauze.")
            val ending = (row.opt(2) as? Number)?.toInt() ?: error("Neispravne pauze.")
            require(offset in 0..maxOf(0L, duration) && seconds in 10L..120L && ending in 1..3) { "Neispravne pauze." }
        }
    }

    private fun recordOffset(active: JSONObject, key: String, timestamp: Long, limit: Int) {
        val start = active.optLong("start")
        if (start <= 0 || timestamp < start) return
        active.put(key, SleepTimeline.append(active.optString(key), (timestamp-start)/1000L, limit))
    }
    private fun validateOffsets(obj: JSONObject) {
        validatePauses(obj)
        if (obj.has("cooldownEpisodesV1")) {
            val count = (obj.opt("cooldownEpisodesV1") as? Number)?.toDouble()
                ?: throw IllegalArgumentException("Neispravan broj hrkaja tokom pauze.")
            require(count.isFinite() && count % 1.0 == 0.0 && count in 0.0..obj.optInt("episodes").toDouble()) {
                "Neispravan broj hrkaja tokom pauze."
            }
        }
        val duration = (obj.optLong("end") - obj.optLong("start")) / 1000L
        listOf("eventOffsetsV1" to SleepTimeline.SNORE_LIMIT,
            "notificationOffsetsV1" to SleepTimeline.ALERT_LIMIT).forEach { (key, limit) ->
            if (obj.has(key)) {
                val raw = obj.opt(key) as? String ?: throw IllegalArgumentException("Neispravne vremenske oznake.")
                val values = SleepTimeline.parse(raw, limit) ?: throw IllegalArgumentException("Neispravne vremenske oznake.")
                require(values.all { it.toLong() <= duration }) { "Vremenska oznaka van sesije." }
            }
        }
    }

    fun saveFinalResponse(snapshot: AlertResponseTracker.Snapshot) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        active.put("alertResponse", AlertResponseRecord.encode(snapshot))
        live.edit().putString("active", active.toString()).apply()
    }

    fun fail(message: String) = synchronized(lock) {
        live.edit().putString("error", message.take(220)).apply()
    }

    fun finish(reason: String = "Završeno", recovered: Boolean = false) = synchronized(lock) {
        val active = activeOrNull() ?: return@synchronized
        val start=active.optLong("start")
        val marker = listOf("eventOffsetsV1" to SleepTimeline.SNORE_LIMIT,
            "notificationOffsetsV1" to SleepTimeline.ALERT_LIMIT).mapNotNull { (key,limit) ->
            SleepTimeline.parse(active.optString(key),limit)?.lastOrNull()?.let { start+it*1000L }
        }.maxOrNull() ?: start
        val seriesMarker=AlertResponseRecord.read(active)?.series?.lastOrNull()?.postedAt ?: start
        val lastEvidence=maxOf(marker,seriesMarker)
        val end=SessionIntegrity.recoveredEnd(start,
            if(recovered) active.optLong("lastUpdate",start) else System.currentTimeMillis(),lastEvidence)
        active.put("end",end).put("stopReason",reason)
        if(recovered) active.put("endEstimated",true)
        if (active.optBoolean("isTest", false)) {
            check(live.edit().remove("active").commit()) { "Ne mogu da završim test." }
            return@synchronized
        }
        AlertResponseRecord.finishInterrupted(active)
        val history = safeArray(prefs.getString("history", "[]"))
        val merged = JSONArray()
        merged.put(active)
        val startKey = active.optLong("start")
        var kept = 0
        // A crash between the two commits below leaves the night in history and in "active";
        // finishing it again must replace that copy, not duplicate it.
        for (i in 0 until history.length()) {
            val row = history.optJSONObject(i) ?: continue
            if (row.optLong("start") == startKey) continue
            if (kept++ >= MAX_HISTORY - 1) break
            merged.put(row)
        }
        check(prefs.edit().putString("history", merged.toString()).commit()) {
            "Završni upis istorije nije uspeo."
        }
        check(live.edit().remove("active").commit()) { "Završni upis istorije nije uspeo." }
    }

    fun recoverInterrupted() = synchronized(lock) {
        // Called only when the service is not alive. An interrupted process must not
        // be presented as an ongoing microphone recording.
        if (activeOrNull() != null) {
            live.edit().putString("error", "Prethodno praćenje je prekinuo sistem ili je telefon restartovan.").apply()
            finish("Sistem je prekinuo praćenje; kraj je poslednji poznati podatak",recovered=true)
        }
    }

    /** Saves the user's own tags for a finished night; returns false when the night is gone. */
    fun setFactors(start: Long, end: Long, keys: Set<String>): Boolean = synchronized(lock) {
        require(NightFactors.isValid(keys)) { "Nepoznata oznaka noći." }
        val all = history()
        for (i in 0 until all.length()) {
            val row = all.optJSONObject(i) ?: continue
            if (row.optLong("start") == start && row.optLong("end") == end) {
                if (keys.isEmpty()) row.remove(NightFactors.FIELD)
                else row.put(NightFactors.FIELD, JSONArray(NightFactors.ordered(keys)))
                check(prefs.edit().putString("history", all.toString()).commit()) { "Ne mogu da sačuvam oznake noći." }
                return@synchronized true
            }
        }
        false
    }

    fun active(): JSONObject? = synchronized(lock) { activeOrNull()?.let { JSONObject(it.toString()) } }
    fun history(): JSONArray = synchronized(lock) { safeArray(prefs.getString("history", "[]")) }
    fun historySnapshot(): String = synchronized(lock) { prefs.getString("history", "[]") ?: "[]" }
    fun error(): String = synchronized(lock) { live.getString("error", "") ?: "" }

    /**
     * Export only finished sessions plus user preferences. The active microphone
     * session is not backed up, and no audio or private files leave the device.
     */
    fun exportBackup(): String = synchronized(lock) {
        val settings = Settings(appContext)
        JSONObject()
            .put("app", "SnoreGuard")
            .put("schema", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("history", history())
            .put("settings", JSONObject()
                .put("sensitivity", settings.sensitivity.name)
                .put("alertMode", settings.alertMode.name)
                .put("alarmPlanV1", encodeAlarmPlan(settings.alarmPlan))
                .put("phoneVibration", settings.phoneVibration)
                .put("smartFollowups", settings.smartFollowups)
                .put("adaptiveDetection", settings.adaptiveDetection)
                .put("appearance",settings.appearance)
                .put("windowStart", settings.windowStartMinutes)
                .put("windowEnd", settings.windowEndMinutes))
            .toString()
            .also { require(it.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) { "Rezervna kopija je prevelika." } }
    }

    /**
     * Merge imported completed sessions with local ones. Never delete valid
     * local sessions to make space for older imported entries. Up to 365 newest
     * unique records are retained, matching the existing history limit.
     * Validation completes before any persistent settings are changed.
     */
    /**
     * Structural validation without changing settings or history. Called before
     * a full ZIP restore copies any WAV files into the private app directory.
     */
    fun validateImportBackup(raw: String) = synchronized(lock) {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Rezervna kopija je prevelika."
        }
        val root = JSONObject(raw)
        require(root.optString("app") == "SnoreGuard" && root.optInt("schema") == 1) {
            "Nepodržan format rezervne kopije."
        }
        val incoming = root.optJSONArray("history")
            ?: throw IllegalArgumentException("Nedostaje istorija.")
        require(incoming.length() <= MAX_HISTORY) { "Previše sesija u rezervnoj kopiji." }
        val received = mutableListOf<JSONObject>()
        for (i in 0 until incoming.length()) {
            val obj = incoming.optJSONObject(i)
                ?: throw IllegalArgumentException("Neispravna sesija na poziciji ${i + 1}.")
            val start = obj.optLong("start")
            val end = obj.optLong("end")
            require(start > 0 && end >= start && end <= 253402300799999L && end - start <= SessionIntegrity.MAX_SESSION_MS) {
                "Neispravno vreme sesije ${i + 1}."
            }
            require(obj.optInt("episodes") >= 0 && obj.optInt("alerts") >= 0) {
                "Neispravni brojači sesije ${i + 1}."
            }
            val histogram = obj.optJSONObject("hourly")
            if (histogram != null) {
                for (hour in NightHours.allLabels()) {
                    require(histogram.optInt(hour, 0) in 0..1_000_000) {
                        "Neispravan satni podatak."
                    }
                }
            }
            if (obj.has(NightFactors.FIELD)) {
                val tags = obj.optJSONArray(NightFactors.FIELD) ?: error("Neispravne oznake noći.")
                val keys = (0 until tags.length()).map { tags.opt(it) as? String ?: error("Neispravne oznake noći.") }
                require(keys.size == keys.toSet().size && NightFactors.isValid(keys)) { "Neispravne oznake noći." }
            }
            if (obj.has("hourlyNotifications")) {
                val alerts = obj.optJSONObject("hourlyNotifications") ?: error("Neispravna satna obaveštenja.")
                require(NightHours.allLabels().all { alerts.optInt(it, 0) in 0..1_000_000 })
            }
            if (obj.has("alertResponse")) {
                val response=AlertResponseRecord.read(obj) ?: error("Neispravna analiza alarma.")
                require(response.series.orEmpty().all { it.postedAt in start..end }) { "Oznaka reakcije van sesije." }
            }
            if (obj.has("adaptiveStats")) require(AdaptiveDecisionStats.read(obj) != null) { "Neispravna adaptivna statistika." }
            if (obj.has("alarmPlanV1")) {
                val plan = decodeAlarmPlan(obj.getJSONObject("alarmPlanV1"))
                require(AlertMode.values().any { it.name == obj.optString("alertMode") && it.steps == plan.steps })
            }
            if (obj.has("plannedSeriesV1")) {
                val counts = obj.getJSONObject("plannedSeriesV1")
                require((1..3).all { counts.optInt(it.toString(),-1) in 0..100_000 })
            }
            validateOffsets(obj)
            received.add(JSONObject(obj.toString()).also { AlertResponseRecord.finishInterrupted(it) })
        }
        val preferences = root.optJSONObject("settings")
        val importedPlan = preferences?.let {
            if (it.has("alarmPlanV1")) decodeAlarmPlan(it.getJSONObject("alarmPlanV1")) else null
        }
        if (importedPlan != null && preferences != null && preferences.has("alertMode")) {
            require(AlertMode.values().any { it.name == preferences.optString("alertMode") && it.steps == importedPlan.steps })
        }
        if (preferences?.has("appearance")==true)
            require(preferences.optString("appearance") in listOf("dark","light","system")) { "Neispravna tema." }
        val sensitivityName = preferences?.optString("sensitivity")
        val modeName = preferences?.optString("alertMode")
        val startMinutes = preferences?.optInt("windowStart", 22 * 60) ?: 22 * 60
        val endMinutes = preferences?.optInt("windowEnd", 8 * 60) ?: 8 * 60
        require(startMinutes in 0..1439 && endMinutes in 0..1439) {
            "Neispravno vreme u rezervnoj kopiji."
        }
        require(sensitivityName == null || Sensitivity.values().any { it.name == sensitivityName }) {
            "Nepoznata osetljivost u kopiji."
        }
        require(modeName == null || AlertMode.values().any { it.name == modeName }) {
            "Nepoznat režim alarma u kopiji."
        }

    }

    fun importBackup(raw: String): Int = synchronized(lock) {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Rezervna kopija je prevelika."
        }
        val root = JSONObject(raw)
        require(root.optString("app") == "SnoreGuard" && root.optInt("schema") == 1) {
            "Nepodržan format rezervne kopije."
        }
        val incoming = root.optJSONArray("history")
            ?: throw IllegalArgumentException("Nedostaje istorija.")
        require(incoming.length() <= MAX_HISTORY) { "Previše sesija u rezervnoj kopiji." }
        val received = mutableListOf<JSONObject>()
        for (i in 0 until incoming.length()) {
            val obj = incoming.optJSONObject(i)
                ?: throw IllegalArgumentException("Neispravna sesija na poziciji ${i + 1}.")
            val start = obj.optLong("start")
            val end = obj.optLong("end")
            require(start > 0 && end >= start && end <= 253402300799999L && end - start <= SessionIntegrity.MAX_SESSION_MS) {
                "Neispravno vreme sesije ${i + 1}."
            }
            require(obj.optInt("episodes") >= 0 && obj.optInt("alerts") >= 0) {
                "Neispravni brojači sesije ${i + 1}."
            }
            val histogram = obj.optJSONObject("hourly")
            if (histogram != null) {
                for (hour in NightHours.allLabels()) {
                    require(histogram.optInt(hour, 0) in 0..1_000_000) {
                        "Neispravan satni podatak."
                    }
                }
            }
            if (obj.has(NightFactors.FIELD)) {
                val tags = obj.optJSONArray(NightFactors.FIELD) ?: error("Neispravne oznake noći.")
                val keys = (0 until tags.length()).map { tags.opt(it) as? String ?: error("Neispravne oznake noći.") }
                require(keys.size == keys.toSet().size && NightFactors.isValid(keys)) { "Neispravne oznake noći." }
            }
            if (obj.has("hourlyNotifications")) {
                val alerts = obj.optJSONObject("hourlyNotifications") ?: error("Neispravna satna obaveštenja.")
                require(NightHours.allLabels().all { alerts.optInt(it, 0) in 0..1_000_000 })
            }
            if (obj.has("alertResponse")) {
                val response=AlertResponseRecord.read(obj) ?: error("Neispravna analiza alarma.")
                require(response.series.orEmpty().all { it.postedAt in start..end }) { "Oznaka reakcije van sesije." }
            }
            if (obj.has("adaptiveStats")) require(AdaptiveDecisionStats.read(obj) != null) { "Neispravna adaptivna statistika." }
            if (obj.has("alarmPlanV1")) {
                val plan = decodeAlarmPlan(obj.getJSONObject("alarmPlanV1"))
                require(AlertMode.values().any { it.name == obj.optString("alertMode") && it.steps == plan.steps })
            }
            if (obj.has("plannedSeriesV1")) {
                val counts = obj.getJSONObject("plannedSeriesV1")
                require((1..3).all { counts.optInt(it.toString(),-1) in 0..100_000 })
            }
            validateOffsets(obj)
            received.add(JSONObject(obj.toString()).also { AlertResponseRecord.finishInterrupted(it) })
        }
        val preferences = root.optJSONObject("settings")
        val importedPlan = preferences?.let {
            if (it.has("alarmPlanV1")) decodeAlarmPlan(it.getJSONObject("alarmPlanV1")) else null
        }
        if (importedPlan != null && preferences != null && preferences.has("alertMode")) {
            require(AlertMode.values().any { it.name == preferences.optString("alertMode") && it.steps == importedPlan.steps })
        }
        if (preferences?.has("appearance")==true)
            require(preferences.optString("appearance") in listOf("dark","light","system")) { "Neispravna tema." }
        val sensitivityName = preferences?.optString("sensitivity")
        val modeName = preferences?.optString("alertMode")
        val startMinutes = preferences?.optInt("windowStart", 22 * 60) ?: 22 * 60
        val endMinutes = preferences?.optInt("windowEnd", 8 * 60) ?: 8 * 60
        require(startMinutes in 0..1439 && endMinutes in 0..1439) {
            "Neispravno vreme u rezervnoj kopiji."
        }
        require(sensitivityName == null || Sensitivity.values().any { it.name == sensitivityName }) {
            "Nepoznata osetljivost u kopiji."
        }
        require(modeName == null || AlertMode.values().any { it.name == modeName }) {
            "Nepoznat režim alarma u kopiji."
        }

        val merged = mutableListOf<JSONObject>()
        val seen = HashSet<String>()
        val local = history()
        // Local history takes precedence when a session is present in both sets.
        for (i in 0 until local.length()) {
            val entry = local.optJSONObject(i) ?: continue
            val key = "${entry.optLong("start")}:${entry.optLong("end")}"
            if (seen.add(key)) merged.add(entry)
        }
        val addedKeys = HashSet<String>()
        for (entry in received) {
            val key = "${entry.optLong("start")}:${entry.optLong("end")}"
            if (seen.add(key)) {
                merged.add(entry)
                addedKeys.add(key)
            }
        }
        merged.sortByDescending { it.optLong("start") }
        val retained = merged.take(MAX_HISTORY)
        val imported = retained.count {
            "${it.optLong("start")}:${it.optLong("end")}" in addedKeys
        }
        val compact = JSONArray()
        retained.forEach { compact.put(it) }
        check(prefs.edit().putString("history", compact.toString()).commit()) {
            "Čuvanje rezervne kopije nije uspelo."
        }
        if (preferences != null) {
            val settings = Settings(appContext)
            settings.clearWatchConfirmation()
            if (preferences.has("appearance")) settings.appearance=preferences.getString("appearance")
            if (sensitivityName != null) settings.sensitivity = Sensitivity.fromStored(sensitivityName)
            if (modeName != null) settings.alertMode = AlertMode.fromStored(modeName)
            if (importedPlan != null) settings.alarmPlan = importedPlan
            if (preferences.has("windowStart")) settings.windowStartMinutes = startMinutes
            if (preferences.has("windowEnd")) settings.windowEndMinutes = endMinutes
            if (preferences.has("smartFollowups")) settings.smartFollowups = preferences.optBoolean("smartFollowups", false)
            if (preferences.has("adaptiveDetection")) settings.adaptiveDetection = preferences.optBoolean("adaptiveDetection", true)
            if (preferences.has("phoneVibration")) {
                settings.phoneVibration = preferences.optBoolean("phoneVibration")
            }
        }
        imported
    }

    fun exportCsv(): String = synchronized(lock) {
        val columns = listOf(
            "start_local", "end_local", "detector_version", "sensitivity",
            "recognized_events", "alarm_series", "posted_notifications",
            "estimated_snoring_seconds", "stop_reason",
            "max_ai_gap_ms", "ai_gaps_over_5s"
        ) + AlertResponseRecord.columns.map { "response_" + it } + AlertResponseRecord.timingColumns.map { "response_timing_" + it } + NightHours.allLabels().map { "hour_${it}_events" } + NightHours.allLabels().map { "hour_${it}_notifications" }
        val text = StringBuilder().append(CsvCell.row(columns)).append("\r\n")
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
        val records = history()
        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            val start = item.optLong("start")
            val end = item.optLong("end")
            val hist = item.optJSONObject("hourly")
            val seconds = item.optLong("snoreFrames") * item.optLong("hopMs", 975) / 1000
            val values = listOf(
                format.format(Date(start)),
                if (end > 0) format.format(Date(end)) else "",
                item.optString("detectorVersion"),
                item.optString("sensitivity"),
                item.optInt("episodes").toString(),
                item.optInt("alerts").toString(),
                item.optInt("notifications").toString(),
                seconds.toString(),
                item.optString("stopReason"),
                if (item.has("maxInferenceGapMs")) item.optLong("maxInferenceGapMs").toString() else "",
                if (item.has("inferenceGaps5s")) item.optInt("inferenceGaps5s").toString() else ""
            ) + AlertResponseRecord.columns.map { key ->
                val response = AlertResponseRecord.read(item)
                if (response == null) "" else AlertResponseRecord.encode(response).optInt(key).toString()
            } + AlertResponseRecord.timingColumns.map { key ->
                item.optJSONObject("alertResponse")?.optJSONObject("timing")?.let {
                    if (AlertResponseRecord.read(item)?.timing != null) it.optLong(key).toString() else ""
                } ?: ""
            } + NightHours.allLabels().map { hour ->
                if (hist == null) "" else hist.optInt(hour, 0).toString()
            }
            val alertsByHour = item.optJSONObject("hourlyNotifications")
            val completeValues = values + NightHours.allLabels().map { if (alertsByHour == null) "" else alertsByHour.optInt(it, 0).toString() }
            text.append(CsvCell.row(completeValues)).append("\r\n")
        }
        text.toString()
    }

    private fun activeOrNull(): JSONObject? = try {
        live.getString("active", null)?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    private fun safeArray(raw: String?): JSONArray = try {
        JSONArray(raw ?: "[]")
    } catch (_: Exception) { JSONArray() }
}
