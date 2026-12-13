package rs.snoreguard.mvp

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.time.LocalTime
import kotlin.math.max

/** One user-initiated, microphone foreground service. No scheduled background microphone starts. */
class MonitorService : Service() {
    @Volatile private var recording = false
    @Volatile private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    @Volatile private var wakeLock: PowerManager.WakeLock? = null
    private var lastLeaseRenewal = 0L
    private var stallShown = false
    private var shownWarning: String? = null
    @Volatile private var micSilencedSince = -1L
    @Volatile private var micSilencedTotalMs = 0L
    @Volatile private var micSilencedEpisodes = 0
    private var recordingCallback: Any? = null
    private lateinit var store: SessionStore
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var lastPositiveRealtime = -1L
    // Short quiet gaps are normal between inhalations. Do not cancel after a
    // single exhale; stop later burst steps after prolonged silence instead.
    private val burstQuietTimeoutMillis = 20_000L
    private lateinit var alertBurst: AlarmBurst
    private var activeSensitivity = Sensitivity.HIGH
    private var activeMode = AlertMode.STRONG
    private var activePlan = AlarmPlan(3)
    @Volatile private var stoppedByUser = false
    private lateinit var clipStore: SnoreClipStore
    private var sessionTesting = false
    private var testStartedElapsed = 0L
    private var activeWindowStart = LocalTime.of(22, 0)
    private var activeWindowEnd = LocalTime.of(8, 0)
    private var saveClips = false
    private var smartFollowups = false
    private var adaptiveEnabled = false
    @Volatile private var serviceDestroyed = false
    private var watchdog = NightWatchdog { SystemClock.elapsedRealtime() }
    private val watchTask = object : Runnable {
        override fun run() {
            if (!recording) return
            watchdog.check()?.let { incident ->
                store.recordWatchdog(incident)
                Log.w("SnoreGuard", "Worker stall: ${incident.phase} ${incident.elapsedMs} ms")
            }
            val stalled = watchdog.currentStall() != null
            stallShown = stalled
            val silenced = micSilencedSince >= 0L
            val warning = when {
                stalled -> "Praćenje zastalo — otvori SnoreGuard i proveri status."
                silenced -> "Mikrofon je zauzet (poziv ili druga aplikacija) — hrkanje se sada ne čuje."
                else -> null
            }
            if (warning != shownWarning) {
                shownWarning = warning
                try {
                    getSystemService(android.app.NotificationManager::class.java).notify(
                        AlertNotifier.ONGOING_NOTIFICATION,
                        AlertNotifier.monitorNotification(this@MonitorService,sessionTesting, warning))
                } catch (e: Exception) { Log.w("SnoreGuard","Cannot update monitor status",e) }
            }
            val now = SystemClock.elapsedRealtime()
            if (!stalled && recording && now-lastLeaseRenewal >= LEASE_RENEW_MS) {
                try {
                    wakeLock?.let { if (recording) { it.acquire(LEASE_MS); lastLeaseRenewal = now } }
                } catch (e: Exception) { Log.w("SnoreGuard","Wake lease renewal failed",e) }
            }
            if (recording) mainHandler.postDelayed(this, 5_000L)
        }
    }
    private var response = AlertResponseTracker { SystemClock.elapsedRealtime() }

    /** Android 10+ keeps feeding silence when another app captures audio; watch for it. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun registerSilenceWatch(sessionId: Int) {
        val manager = getSystemService(android.media.AudioManager::class.java) ?: return
        val callback = object : android.media.AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<android.media.AudioRecordingConfiguration>?) {
                val mine = configs?.firstOrNull { it.clientAudioSessionId == sessionId } ?: return
                val now = SystemClock.elapsedRealtime()
                if (mine.isClientSilenced) {
                    if (micSilencedSince < 0L) { micSilencedSince = now; micSilencedEpisodes++ }
                } else if (micSilencedSince >= 0L) {
                    micSilencedTotalMs += now - micSilencedSince
                    micSilencedSince = -1L
                }
            }
        }
        runCatching {
            manager.registerAudioRecordingCallback(callback, mainHandler)
            recordingCallback = callback
        }.onFailure { Log.w("SnoreGuard", "Cannot watch microphone sharing", it) }
    }

    private fun unregisterSilenceWatch() {
        val callback = recordingCallback ?: return
        recordingCallback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                getSystemService(android.media.AudioManager::class.java)
                    ?.unregisterAudioRecordingCallback(callback as android.media.AudioManager.AudioRecordingCallback)
            }
        }
    }

    private fun allowedNow(): Boolean =
        if (sessionTesting) SystemClock.elapsedRealtime() - testStartedElapsed < TEST_DURATION_MS
        else NightWindow.isNight(LocalTime.now(), activeWindowStart, activeWindowEnd)

    private fun newBurst(plan: AlarmPlan, steps: Int = plan.steps) = AlarmBurst(
        scheduler = BurstScheduler { delay, action -> mainHandler.postDelayed({ action() }, delay) },
        canContinue = {
            recording && allowedNow() &&
                lastPositiveRealtime >= 0L &&
                SystemClock.elapsedRealtime() - lastPositiveRealtime <= burstQuietTimeoutMillis
        },
        canDeliverStep = { step -> step == 1 || !smartFollowups || sessionTesting || !response.suppressFollowup() },
        emit = { step ->
            var blocked = false
            try {
                blocked = !AlertNotifier.canPostWatchAlert(this)
                check(!blocked) { "Android obaveštenja nisu dozvoljena." }
                AlertNotifier.sendWatchAlert(this, test = sessionTesting, step = step, totalSteps = steps)
            } catch (e: Exception) {
                store.recordNotificationFailure(blocked, step)
                store.fail("Upozorenje nije poslato: ${e.message}")
                throw e // AlarmBurst will cancel the rest of this series.
            }
            store.incrementNotifications()
            if (step == 1 && !sessionTesting) response.firstPosted(System.currentTimeMillis())
        },
        totalAlerts = steps,
        intervalMillis = plan.intervalMillis
    )

    override fun onCreate() {
        super.onCreate()
        store = SessionStore(this)
        clipStore = SnoreClipStore(this)
        alertBurst = newBurst(AlarmPlan(3))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> requestStop()
            ACTION_START -> startMonitor(false)
            ACTION_TEST -> startMonitor(true)
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    /**
     * The activity starts this service with startForegroundService(), so even a refused start
     * must enter the foreground briefly; stopping first crashes with
     * ForegroundServiceDidNotStartInTimeException on Android 8+.
     */
    private fun failBeforeStart(message: String) {
        runCatching { store.fail(message) }
        runCatching {
            AlertNotifier.ensureChannels(this)
            val notification = AlertNotifier.monitorNotification(this, testing = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 14+ refuses the microphone type without the permission; the UI checks it first.
                if (Build.VERSION.SDK_INT < 34 ||
                    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startForeground(AlertNotifier.ONGOING_NOTIFICATION, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                }
            } else {
                startForeground(AlertNotifier.ONGOING_NOTIFICATION, notification)
            }
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun startMonitor(test: Boolean) {
        if (recording || isActive) return
        val preferences = Settings(this)
        val start = preferences.windowStart()
        val end = preferences.windowEnd()
        if (!test && !NightWindow.isNight(LocalTime.now(), start, end)) {
            failBeforeStart("Praćenje je dozvoljeno samo u izabranom intervalu " +
                Settings.timeLabel(preferences.windowStartMinutes) + "–" +
                Settings.timeLabel(preferences.windowEndMinutes) + ".")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            failBeforeStart("Nedostaje dozvola za mikrofon.")
            return
        }
        if (!test && !AlertNotifier.canPostWatchAlert(this)) {
            failBeforeStart("Android obaveštenja ili kanal alarma nisu dozvoljeni.")
            return
        }
        sessionTesting = test
        activeWindowStart = start
        activeWindowEnd = end
        testStartedElapsed = SystemClock.elapsedRealtime()
        try {
            AlertNotifier.ensureChannels(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(AlertNotifier.ONGOING_NOTIFICATION,
                    AlertNotifier.monitorNotification(this, testing = sessionTesting),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(AlertNotifier.ONGOING_NOTIFICATION, AlertNotifier.monitorNotification(this, testing = sessionTesting))
            }
        } catch (e: Exception) {
            store.fail("Nije moguće započeti praćenje: ${e.message}")
            stopSelf()
            return
        }
        activeSensitivity = preferences.sensitivity
        activeMode = preferences.alertMode
        activePlan = preferences.alarmPlan
        saveClips = preferences.saveSnoreClips && !test
        smartFollowups = preferences.smartFollowups && !test
        adaptiveEnabled = preferences.adaptiveDetection
        response = AlertResponseTracker { SystemClock.elapsedRealtime() }
        stoppedByUser = false
        serviceDestroyed = false
        alertBurst = newBurst(activePlan)
        try {
            store.recoverInterrupted()
            store.begin(activeSensitivity, activeMode,
                preferences.windowStartMinutes, preferences.windowEndMinutes, isTest = sessionTesting, plan = activePlan)
        } catch (e: Exception) {
            runCatching { store.fail("Ne mogu da pripremim istoriju: " + (e.message ?: "greška")) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        lastPositiveRealtime = -1L
        recording = true
        isActive = true
        isTestSession = sessionTesting
        watchdog = NightWatchdog { SystemClock.elapsedRealtime() }
        stallShown = false
        shownWarning = null
        micSilencedSince = -1L
        micSilencedTotalMs = 0L
        micSilencedEpisodes = 0
        lastLeaseRenewal = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(watchTask)
        mainHandler.postDelayed(watchTask, 5_000L)
        worker = Thread({ recordLoop() }, "SnoreGuardAudio").apply { start() }
    }

    private fun recordLoop() {
        val engine = SnoreEngine(cooldownMillis = activePlan.cooldownMillis)
        val progressive = ProgressiveAlarm(activePlan)
        val pauses = PauseDetector()
        var classifier: YamnetSnoreDetector? = null
        var clipCapture: SnoreClipCapture? = null
        var lastScore = 0f
        val adaptiveStats = AdaptiveDecisionStats()
        var profileSamples = 0
        val analysisGaps = AnalysisHeartbeat()
        var finishReason = if (sessionTesting) "Test je završen" else "Izabrani interval je završen"
        try {
            // Keep the worker awake even while replaying reviewed clips during startup.
            val manager = getSystemService(PowerManager::class.java)
            wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnoreGuard:NightAudio").apply {
                setReferenceCounted(false)
                acquire(LEASE_MS)
            }
            val detector = YamnetSnoreDetector(this)
            classifier = detector
            val profile = if (adaptiveEnabled) {
                ReviewedClipProfile.load(clipStore, { samples ->
                    watchdog.progress(NightWatchdog.Phase.STARTUP)
                    detector.classifyScores(samples)
                }) { recording && allowedNow() }
            } else AdaptiveSnoreProfile(emptyList())
            profileSamples = profile.sampleCount
            if (!recording || !allowedNow()) return
            clipCapture = SnoreClipCapture(clipStore, saveClips) { message -> store.fail(message) }
            val minBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(minBytes > 0) { "Telefon ne podržava mikrofon na 16 kHz" }
            val bytes = max(minBytes, YamnetSnoreDetector.SAMPLES * 2 * 2)
            val audio = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build())
                .setBufferSizeInBytes(bytes)
                .build()
            recorder = audio
            check(audio.state == AudioRecord.STATE_INITIALIZED) { "Mikrofon nije inicijalizovan" }
            if (!recording || !allowedNow()) return

            watchdog.progress(NightWatchdog.Phase.MICROPHONE)
            audio.startRecording()
            check(audio.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Mikrofon ne snima" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val sessionId = audio.audioSessionId
                mainHandler.post { if (recording) registerSilenceWatch(sessionId) }
            }
            store.update(engine, lastScore, modelActive = true,
                maxInferenceGapMs = analysisGaps.maxGapMillis,
                inferenceGaps5s = analysisGaps.stalls, responseSnapshot = response.snapshot(),
                adaptiveSnapshot = adaptiveStats.snapshot(adaptiveEnabled, profileSamples))

            // YAMNet requires 15,600 samples (~975 ms). Re-analyse every
            // 4,000 NEW samples (250 ms), retaining the previous 11,600.
            // This catches short inhalations at a finer resolution without
            // treating overlapped positive classifications as new breaths.
            val rolling = SlidingAudioWindow(
                frameSamples = YamnetSnoreDetector.SAMPLES,
                hopSamples = HOP_SAMPLES
            )
            val audioStartElapsed = SystemClock.elapsedRealtime()
            var sampleTimeMs = 975L
            var firstFrame = true
            while (recording && allowedNow()) {
                val offset: Int
                val count: Int
                if (firstFrame) {
                    offset = 0
                    count = rolling.frameSamples
                } else {
                    rolling.shiftForNextHop()
                    offset = rolling.tailOffset
                    count = rolling.hopSamples
                    sampleTimeMs += WINDOW_HOP_MS
                }
                watchdog.progress(NightWatchdog.Phase.MICROPHONE)
                var filled = 0
                while (filled < count && recording) {
                    val received = audio.read(
                        rolling.samples, offset + filled, count - filled, AudioRecord.READ_BLOCKING
                    )
                    if (received <= 0) {
                        if (recording) throw IllegalStateException("AudioRecord greška: $received")
                        break
                    }
                    filled += received
                    watchdog.progress(NightWatchdog.Phase.MICROPHONE)
                }
                if (!recording || filled < count) break
                firstFrame = false
                // Only NEW audio samples enter the recording buffer; overlapping
                // 975 ms analysis frames must never duplicate the WAV waveform.
                watchdog.progress(NightWatchdog.Phase.STORAGE)
                clipCapture.accept(rolling.samples, offset, count)

                watchdog.progress(NightWatchdog.Phase.AI)
                val scores = detector.classifyScores(rolling.samples)
                lastScore = scores[YamnetSnoreDetector.SNORE_INDEX]
                val completedAt = SystemClock.elapsedRealtime()
                analysisGaps.record(completedAt)
                val baseline = activeSensitivity.modelThreshold
                val adjusted = profile.threshold(scores, baseline)
                adaptiveStats.observe(lastScore, baseline, adjusted)
                val snore = lastScore >= adjusted
                if (!sessionTesting) response.frame(snore,
                    kotlin.math.abs(completedAt - (audioStartElapsed + sampleTimeMs)) <= AlertResponseTracker.MAX_GAP_MS)
                if (snore) lastPositiveRealtime = SystemClock.elapsedRealtime()

                watchdog.progress(NightWatchdog.Phase.STORAGE)
                // Detector uses AUDIO sample time, preventing slow inference
                // from turning one long positive breath into two separate ones.
                val elapsed = audioStartElapsed + sampleTimeMs
                progressive.observe(snore, elapsed)
                if (!sessionTesting && micSilencedSince < 0L) {
                    var sumSq = 0.0
                    for (pcm in rolling.samples) { val v = pcm / 32768.0; sumSq += v * v }
                    pauses.process(elapsed, snore, kotlin.math.sqrt(sumSq / rolling.samples.size),
                        scores[PauseDetector.BREATHING_INDEX], scores[PauseDetector.GASP_INDEX],
                        scores[PauseDetector.SNORT_INDEX])?.let { pause ->
                        val startedAt = System.currentTimeMillis() - (elapsed - pause.startElapsed)
                        runCatching { store.recordPause(startedAt, pause.durationMs, pause.ending.code) }
                    }
                }
                val beforeEvents = engine.episodes
                val alert = engine.process(
                    isSnore = snore,
                    mayAlert = allowedNow(),
                    elapsedMillis = elapsed
                )
                if (engine.episodes > beforeEvents) {
                    // Distinct-event timestamp, never the overlapping window count.
                    val detectedAt = System.currentTimeMillis()
                    store.recordSnoreAt(detectedAt)
                    clipCapture.trigger(detectedAt)
                }
                if (alert) {
                    store.update(engine, lastScore, modelActive = true,
                maxInferenceGapMs = analysisGaps.maxGapMillis,
                inferenceGaps5s = analysisGaps.stalls, responseSnapshot = response.snapshot(),
                adaptiveSnapshot = adaptiveStats.snapshot(adaptiveEnabled, profileSamples))
                    val steps = progressive.nextSeries(elapsed)
                    mainHandler.post {
                        if (recording && !alertBurst.isRunning) {
                            alertBurst = newBurst(activePlan, steps)
                            store.recordPlannedSeries(steps)
                            alertBurst.start()
                        }
                    }
                }
                // Persist immediately on a distinct snore, even when no alarm is due.
                if (engine.episodes > beforeEvents || engine.analysedFrames % 20 == 0) {
                    store.update(engine, lastScore, modelActive = true,
                maxInferenceGapMs = analysisGaps.maxGapMillis,
                inferenceGaps5s = analysisGaps.stalls, responseSnapshot = response.snapshot(),
                adaptiveSnapshot = adaptiveStats.snapshot(adaptiveEnabled, profileSamples))
                }
            }
        } catch (e: Exception) {
            finishReason = "Prekinuto zbog greške"
            Log.e("SnoreGuard", "Monitoring failed", e)
            runCatching { store.recordWorkerFailure() }
            runCatching { store.fail("Praćenje prekinuto: ${e.message ?: e.javaClass.simpleName}") }
        } finally {
            recording = false
            mainHandler.post { mainHandler.removeCallbacks(watchTask); alertBurst.cancel(); unregisterSilenceWatch() }
            val silencedNow = micSilencedSince
            if (silencedNow >= 0L) micSilencedTotalMs += SystemClock.elapsedRealtime() - silencedNow
            micSilencedSince = -1L
            if (micSilencedEpisodes > 0) runCatching { store.recordMicSilenced(micSilencedTotalMs, micSilencedEpisodes) }
            try { clipCapture?.close() } catch (e: Exception) {
                runCatching { store.fail("Snimanje isečka je prekinuto: " + (e.message ?: "greška")) }
            }
            try { recorder?.stop() } catch (_: Exception) { }
            try { recorder?.release() } catch (_: Exception) { }
            recorder = null
            try { classifier?.close() } catch (_: Exception) { }
            // Lease renewal and final release are serialized on the main thread.
            mainHandler.post {
                try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) { }
                wakeLock = null
            }
            try {
            store.update(engine, lastScore, modelActive = classifier != null,
                maxInferenceGapMs = analysisGaps.maxGapMillis,
                inferenceGaps5s = analysisGaps.stalls, responseSnapshot = response.snapshot(),
                adaptiveSnapshot = adaptiveStats.snapshot(adaptiveEnabled, profileSamples))
            store.saveFinalResponse(response.finish())
            store.finish(when {
                stoppedByUser -> "Ručno zaustavljeno"
                serviceDestroyed -> "Servis je neočekivano zaustavljen"
                else -> finishReason
            })
            } catch (e: Exception) {
                Log.e("SnoreGuard","Cannot finalize session",e)
                runCatching { store.fail("Završni upis sesije nije uspeo. Proveri istoriju.") }
            } finally {
                mainHandler.post {
                    isActive = false
                    isTestSession = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun requestStop() {
        stoppedByUser = true
        recording = false
        mainHandler.post { alertBurst.cancel() }
        try { recorder?.stop() } catch (_: Exception) { }
        if (!isActive) stopSelf()
    }

    override fun onDestroy() {
        if (recording && !stoppedByUser) serviceDestroyed = true
        mainHandler.removeCallbacks(watchTask)
        recording = false
        mainHandler.post { alertBurst.cancel() }
        try { recorder?.stop() } catch (_: Exception) { }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "rs.snoreguard.mvp.START"
        const val ACTION_STOP = "rs.snoreguard.mvp.STOP"
        const val ACTION_TEST = "rs.snoreguard.mvp.TEST"
        const val TEST_DURATION_MS = 90_000L
        private const val LEASE_MS = 20L*60*1000
        private const val LEASE_RENEW_MS = 5L*60*1000
        private const val SAMPLE_RATE = 16000
        private const val HOP_SAMPLES = 4_000
        private const val WINDOW_HOP_MS = 250L
        @Volatile var isActive: Boolean = false
            private set
        @Volatile var isTestSession: Boolean = false
            private set
    }
}
