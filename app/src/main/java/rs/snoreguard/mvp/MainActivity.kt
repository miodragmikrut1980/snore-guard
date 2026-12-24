package rs.snoreguard.mvp

import kotlin.math.roundToInt

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.widget.LinearLayout
import androidx.core.content.FileProvider
import android.app.NotificationManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.SeekBar
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.text.InputFilter
import android.text.InputType
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.text.format.DateFormat
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.LocalTime
import java.util.Date
import java.util.Locale

private const val PRIVACY_POLICY_URL = "https://devlab.rs/snoreguard/privatnost/"

class MainActivity : Activity() {
    private lateinit var store: SessionStore
    private lateinit var settings: Settings
    private lateinit var startStop: Button
    private lateinit var test: Button
    private lateinit var testBurst: Button
    private lateinit var testBurstStatus: TextView
    private lateinit var sensitivitySpinner: Spinner
    private lateinit var alertModeSpinner: Spinner
    private lateinit var readinessStatus: TextView
    private lateinit var diagnostics: TextView
    private lateinit var manualBurst: AlarmBurst
    private lateinit var status: TextView
    private lateinit var description: TextView
    private lateinit var confidence: TextView
    private lateinit var sessionTime: TextView
    private lateinit var episodeStats: TextView
    private lateinit var snoreStats: TextView
    private lateinit var alertStats: TextView
    private lateinit var history: TextView
    private lateinit var errors: TextView
    private lateinit var hourlyChart: AnalyticsRowsView
    private lateinit var comparisonChart: AnalyticsRowsView
    private lateinit var hourlyDetails: TextView
    private lateinit var comparisonDetails: TextView
    private lateinit var exportStatus: TextView
    private lateinit var fullBackupStatus: TextView
    @Volatile private var fullBackupBusy = false
    private lateinit var clipStore: SnoreClipStore
    private lateinit var clipList: LinearLayout
    private lateinit var clipCountText: TextView
    private lateinit var recordingDescription: TextView
    private lateinit var snoreTestButton: Button
    private lateinit var snoreTestStatus: TextView
    private var testStopRequested = false
    private var clipPlayer: ClipPlayer? = null
    private var sleepGeneration = 0
    private var sleepSelection = ""
    private var sleepChoiceDialog: AlertDialog? = null
    private var currentTab = 0
    private var selectedNightStart: Long? = null
    private var selectedNightEnd: Long? = null
    private var lastHistorySignature = ""
    private var trendDays = 7
    private var lastClipSignature = ""
    private var clipFilter = "all"
    private var cachedHistoryRaw: String? = null
    private var cachedHistoryRows: List<JSONObject> = emptyList()
    private val tabScroll = IntArray(AppNavigation.PAGE_COUNT)
    private var navigationReady = false
    private var scrollGeneration = 0
    private var audioAnalysisBusy = false
    private var watchTestCompletedFingerprint: String? = null
    private var watchTestCompletedAt = 0L
    private val sectionStates = mutableMapOf<Int,Boolean>()
    @Volatile private var audioAnalysisGeneration = 0
    private var audioAnalysisDialog: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pendingAction: String? = null
    private val dateFormat = SimpleDateFormat("dd.MM. HH:mm", Locale.forLanguageTag("sr-RS"))
    private val updater = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1_500L)
        }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        val preference = Settings(newBase).appearance
        if (preference == "system") { super.attachBaseContext(newBase); return }
        val configuration = android.content.res.Configuration(newBase.resources.configuration)
        val night = if (preference == "dark") android.content.res.Configuration.UI_MODE_NIGHT_YES
            else android.content.res.Configuration.UI_MODE_NIGHT_NO
        configuration.uiMode = (configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        currentTab = savedInstanceState?.getInt("tab", 0)?.coerceIn(0, AppNavigation.PAGE_COUNT - 1) ?: 0
        clipFilter = savedInstanceState?.getString("clipFilter") ?: "all"
        savedInstanceState?.getIntArray("tabScroll")?.takeIf { it.size == AppNavigation.PAGE_COUNT }?.copyInto(tabScroll)
        selectedNightStart = savedInstanceState?.getLong("selectedStart", 0)?.takeIf { it > 0 }
        selectedNightEnd = savedInstanceState?.getLong("selectedEnd", 0)?.takeIf { it > 0 }
        val root = findViewById<android.view.View>(R.id.appRoot)
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        root.requestApplyInsets()
        // Quiet night-sky backdrop, drawn behind native controls in dark mode only.
        if ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES) {
            root.background = object : android.graphics.drawable.Drawable() {
                private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                override fun draw(canvas: android.graphics.Canvas) {
                    val w = bounds.width().toFloat()
                    val h = bounds.height().toFloat()
                    if (w <= 0f || h <= 0f) return
                    paint.shader = android.graphics.LinearGradient(0f, 0f, w, h,
                        intArrayOf(0xFF100D2D.toInt(), 0xFF151238.toInt(), 0xFF17294A.toInt()),
                        null, android.graphics.Shader.TileMode.CLAMP)
                    canvas.drawRect(bounds, paint)
                    paint.shader = null
                    for (i in 0 until 32) {
                        val x = ((i * 137 + 19) % 997) / 997f * w
                        val y = ((i * 211 + 43) % 991) / 991f * h
                        paint.color = if (i % 5 == 0) 0x45C9C2FF else 0x20C9C2FF
                        canvas.drawCircle(x, y, if (i % 5 == 0) 2f else 1f, paint)
                    }
                }
                override fun setAlpha(alpha: Int) { paint.alpha = alpha }
                override fun setColorFilter(filter: android.graphics.ColorFilter?) { paint.colorFilter = filter }
                @Suppress("DEPRECATION")
                override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
            }
        }

        // Show the version installed on THIS phone, never a manually hard-coded label.
        val installedPackage = packageManager.getPackageInfo(packageName, 0)
        val installedVersion = installedPackage.versionName ?: "?"
        val installedBuild = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedPackage.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            installedPackage.versionCode.toLong()
        }
        findViewById<TextView>(R.id.versionText).text = "v$installedVersion · build $installedBuild"
        store = SessionStore(this)
        settings = Settings(this)
        // Installs from before the watch choice were built and tested only with Huawei GT 2.
        if (settings.watchProfile == null && store.historySnapshot().isNotEmpty()) settings.watchProfile = WatchProfile.HUAWEI
        clipStore = SnoreClipStore(this)
        if (!MonitorService.isActive) store.recoverInterrupted()
        AlertNotifier.ensureChannels(this)

        startStop = findViewById(R.id.startStopButton)
        test = findViewById(R.id.testButton)
        testBurst = findViewById(R.id.testBurstButton)
        testBurstStatus = findViewById(R.id.testBurstStatus)
        configureTestBurst()
        status = findViewById(R.id.statusLabel)
        description = findViewById(R.id.liveDescription)
        confidence = findViewById(R.id.liveConfidence)
        sessionTime = findViewById(R.id.sessionTime)
        episodeStats = findViewById(R.id.episodeStats)
        snoreStats = findViewById(R.id.snoreStats)
        alertStats = findViewById(R.id.alertStats)
        history = findViewById(R.id.historyText)
        errors = findViewById(R.id.errorText)
        hourlyChart = findViewById(R.id.hourlyChart)
        comparisonChart = findViewById(R.id.comparisonChart)
        trendDays = savedInstanceState?.getInt("trendDays", 7)?.takeIf { it == 30 } ?: 7
        findViewById<Button>(R.id.trend7).setOnClickListener { trendDays = 7; refresh() }
        findViewById<Button>(R.id.trend30).setOnClickListener { trendDays = 30; refresh() }
        hourlyDetails = findViewById(R.id.hourlyDetails)
        comparisonDetails = findViewById(R.id.comparisonDetails)
        exportStatus = findViewById(R.id.exportStatus)
        fullBackupStatus = findViewById(R.id.fullBackupStatus)
        findViewById<Button>(R.id.fullExportButton).setOnClickListener {
            if (MonitorService.isActive || fullBackupBusy) {
                toast("Zaustavi praćenje pre potpune rezervne kopije.")
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Izvezi privatne snimke i statistiku?")
                    .setMessage("ZIP sadrži stvarne WAV snimke, ocene, beleške i istoriju. " +
                        "Nije šifrovan; čuvaj ga na privatnoj lokaciji i ne deli javno. " +
                        "Izvoz radi samo kada praćenje nije aktivno.")
                    .setNegativeButton("Otkaži", null)
                    .setPositiveButton("Nastavi") { _, _ ->
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                        createDocument("application/zip", "SnoreGuard-kompletna-kopija-" +
                            date + ".zip", REQUEST_FULL_EXPORT)
                    }.show()
            }
        }
        findViewById<Button>(R.id.fullImportButton).setOnClickListener {
            if (MonitorService.isActive || fullBackupBusy) {
                toast("Zaustavi praćenje pre importa podataka.")
            } else {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                        "application/zip", "application/x-zip-compressed",
                        "application/octet-stream"))
                }
                startActivityForResult(intent, REQUEST_FULL_IMPORT)
            }
        }
        clipList = findViewById(R.id.clipList)
        clipCountText = findViewById(R.id.clipCountText)
        recordingDescription = findViewById(R.id.recordingDescription)
        snoreTestButton = findViewById(R.id.snoreTestButton)
        snoreTestStatus = findViewById(R.id.snoreTestStatus)
        setupRecordingAndTimeControls()
        findViewById<Button>(R.id.doctorPdfButton).setOnClickListener {
            if (MonitorService.isActive || fullBackupBusy || store.history().length() == 0) {
                toast("Za PDF je potrebna završena sesija i zaustavljeno praćenje.")
            } else {
                AlertDialog.Builder(this).setTitle("Izveštaj za lekara")
                    .setMessage("PDF ima pregled do sedam noći na prvoj strani, pa po jednu stranu za svaku noć. Ne sadrži WAV snimke ni beleške. Sačuvaj ga privatno.")
                    .setNegativeButton("Otkaži", null)
                    .setPositiveButton("Izvezi PDF") { _, _ ->
                        createDocument("application/pdf", "SnoreGuard-izvestaj.pdf", REQUEST_DOCTOR_PDF)
                    }.show()
            }
        }
        snoreTestButton.setOnClickListener {
            when {
                MonitorService.isActive && MonitorService.isTestSession -> {
                    if (!testStopRequested) {
                        testStopRequested = true
                        snoreTestButton.isEnabled = false
                        snoreTestButton.text = "Zaustavljam test…"
                        snoreTestStatus.text = "Zaustavljanje testa je zatraženo."
                        startService(Intent(this, MonitorService::class.java)
                            .setAction(MonitorService.ACTION_STOP))
                    }
                }
                MonitorService.isActive -> toast(
                    "Noćno praćenje je aktivno. Zaustavi ga na dugme 'Zaustavi praćenje'.")
                else -> requirePermissionsThen("snore_test")
            }
        }
        findViewById<Button>(R.id.exportClipReviewsButton).setOnClickListener {
            if (clipStore.list().isEmpty()) {
                toast("Nema snimaka za ocenjivanje.")
            } else {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                createDocument("text/csv", "SnoreGuard-ocene-snimaka-$date.csv",
                    REQUEST_EXPORT_CLIP_REVIEWS)
            }
        }
        findViewById<Button>(R.id.deleteAllClipsButton).setOnClickListener {
            if (MonitorService.isActive) {
                toast("Zaustavi praćenje pre brisanja snimaka.")
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Obriši sve zvučne snimke?")
                    .setMessage("Ova radnja trajno briše sve WAV snimke iz aplikacije.")
                    .setNegativeButton("Otkaži", null)
                    .setPositiveButton("Obriši") { _, _ ->
                        stopPlayback()
                        if (clipStore.deleteAll()) {
                            lastClipSignature = ""
                            showSavedClips()
                        } else toast("Brisanje nije uspelo.")
                    }.show()
            }
        }
        findViewById<Button>(R.id.exportCsvButton).setOnClickListener {
            createDocument("text/csv", "SnoreGuard-statistika.csv", REQUEST_EXPORT_CSV)
        }
        findViewById<Button>(R.id.backupButton).setOnClickListener {
            if (MonitorService.isActive) {
                toast("Zaustavi praćenje da bi i trenutna noć ušla u export.")
            } else {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                createDocument("application/json", "SnoreGuard-statistika-$date.json", REQUEST_BACKUP)
            }
        }
        findViewById<Button>(R.id.restoreButton).setOnClickListener {
            if (MonitorService.isActive) {
                toast("Zaustavi praćenje pre importa statistike.")
            } else {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }
                startActivityForResult(intent, REQUEST_RESTORE)
            }
        }
        readinessStatus = findViewById(R.id.readinessStatus)
        diagnostics = findViewById(R.id.diagnosticsText)
        setupProfileControls()
        findViewById<Button>(R.id.customAlarmButton).setOnClickListener { editAlarmPlan() }
        findViewById<Button>(R.id.readinessButton).setOnClickListener { refreshReadiness() }
        findViewById<Button>(R.id.setupGuideOpenButton).setOnClickListener { showSetupGuide() }
        findViewById<android.view.View>(R.id.readyRow).setOnClickListener { selectTab(AppNavigation.SETUP) }
        findViewById<Button>(R.id.setupBackButton).setOnClickListener { selectTab(AppNavigation.NIGHT) }
        listOf(R.id.selectedNightClipsButton, R.id.clipsBackButton).forEach { id ->
            findViewById<android.view.View>(id).setOnClickListener { selectTab(if (id == R.id.clipsBackButton) 1 else 2) }
        }
        findViewById<Button>(R.id.confirmWatchButton).setOnClickListener { confirmWatchTest() }
        findViewById<Button>(R.id.appSettingsButton).setOnClickListener {
            startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")))
        }
        findViewById<Button>(R.id.batterySettingsButton).setOnClickListener {
            try {
                startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            }
        }

        val smart = findViewById<Switch>(R.id.smartFollowupsSwitch)
        smart.isChecked = settings.smartFollowups
        smart.setOnCheckedChangeListener { _, checked -> settings.smartFollowups = checked }

        findViewById<Button>(R.id.watchChoiceButton).setOnClickListener { chooseWatch() }
        updateWatchChoice()
        val vibration = findViewById<Switch>(R.id.phoneVibrationSwitch)
        vibration.isChecked = settings.phoneVibration
        vibration.setOnCheckedChangeListener { _, checked ->
            settings.phoneVibration = checked
        }
        val advancedSwitch = findViewById<Switch>(R.id.advancedModeSwitch)
        advancedSwitch.isChecked = settings.advancedMode
        advancedSwitch.setOnCheckedChangeListener { _, checked ->
            settings.advancedMode = checked
            lastHistorySignature = ""
            refresh()
        }

        startStop.setOnClickListener {
            if (MonitorService.isActive) {
                startService(Intent(this, MonitorService::class.java).setAction(MonitorService.ACTION_STOP))
                toast("Praćenje se zaustavlja…")
            } else {
                requirePermissionsThen("start")
            }
            refresh()
        }
        test.setOnClickListener { requirePermissionsThen("test") }
        testBurst.setOnClickListener { requirePermissionsThen("test_burst") }
        listOf(R.id.tabMonitor, R.id.tabStats, R.id.tabClips, R.id.tabSettings).forEachIndexed { i, id ->
            findViewById<Button>(id).setOnClickListener { selectTab(i) }
        }
        findViewById<Button>(R.id.openLastNightButton).setOnClickListener {
            selectedNightStart = null; selectedNightEnd = null; tabScroll[1] = 0; selectTab(1)
        }
        findViewById<android.view.View>(R.id.nightTitleBox).setOnClickListener { pickNight() }
        findViewById<Button>(R.id.scoreHelpButton).setOnClickListener { showScoreHelp() }
        findViewById<Button>(R.id.privacyPolicyButton).setOnClickListener {
            // Opens the browser; the app itself has no internet permission.
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_POLICY_URL))) }
                .onFailure { toast("Politika privatnosti: $PRIVACY_POLICY_URL") }
        }
        findViewById<NightFlowChartView>(R.id.selectedNightFlow).onSlotTap = { from, to -> playClipNear(from, to) }
        reportSegment = savedInstanceState?.getInt("reportSegment", 0)?.coerceIn(0, 1) ?: 0
        findViewById<Button>(R.id.reportNightTab).setOnClickListener { showReportSegment(0) }
        findViewById<Button>(R.id.reportTrendsTab).setOnClickListener { showReportSegment(1) }
        showReportSegment(reportSegment, refreshAfter = false)
        findViewById<android.view.View>(R.id.prevNightButton).setOnClickListener { stepNight(1) }
        findViewById<android.view.View>(R.id.nextNightButton).setOnClickListener { stepNight(-1) }
        findViewById<Button>(R.id.readSleepButton).setOnClickListener { readSleep() }
        findViewById<Button>(R.id.manageSleepButton).setOnClickListener {
            if (Build.VERSION.SDK_INT < 34) toast("Integracija zahteva Android 14 ili noviji.")
            else try {
                startActivity(Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"))
            } catch (_: Exception) { toast("Otvori Health Connect u sistemskim podešavanjima.") }
        }
        setupPremiumControls(savedInstanceState)
        selectTab(currentTab)
        if (savedInstanceState == null && !MonitorService.isActive && missingCorePermissions().isNotEmpty()) showSetupGuide()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tab", currentTab)
        outState.putString("clipFilter",clipFilter)
        tabScroll[currentTab] = findViewById<android.widget.ScrollView>(R.id.pageScroll).scrollY
        outState.putIntArray("tabScroll",tabScroll.copyOf())
        outState.putInt("reportSegment", reportSegment)
        sectionStates.forEach { (id, value) -> outState.putBoolean("section$id",value) }
        outState.putInt("trendDays", trendDays)
        selectedNightStart?.let { outState.putLong("selectedStart", it) }
        selectedNightEnd?.let { outState.putLong("selectedEnd", it) }
        super.onSaveInstanceState(outState)
    }

    private fun setupPremiumControls(saved: Bundle?) {
        val sections = listOf(
            Triple(R.id.diagnosticsToggle,R.id.diagnosticsPanel,"Tehnička dijagnostika"),
            Triple(R.id.nightDetailsToggle,R.id.nightDetailsPanel,"Detalji noći"),
            Triple(R.id.historyToggle,R.id.historyPanel,"Istorija sesija"),
            Triple(R.id.clipToolsToggle,R.id.clipToolsPanel,"Izvoz i brisanje snimaka")
        )
        sections.forEach { (button,panel,title) ->
            sectionStates[panel] = saved?.getBoolean("section$panel",false) ?: false
            fun update() {
                val expanded = sectionStates[panel] == true
                findViewById<android.view.View>(panel).visibility =
                    if (expanded) android.view.View.VISIBLE else android.view.View.GONE
                findViewById<Button>(button).apply {
                    text = title + if (expanded) "   −" else "   +"
                    contentDescription = title + if(expanded) ", prošireno" else ", skupljeno"
                    gravity=android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                    setPadding((16*resources.displayMetrics.density).toInt(),paddingTop,
                        (16*resources.displayMetrics.density).toInt(),paddingBottom)
                }
            }
            findViewById<Button>(button).setOnClickListener {
                sectionStates[panel] = sectionStates[panel] != true
                update()
                if (sectionStates[panel] == true) refresh()
            }
            update()
        }
        val appearanceButton = findViewById<Button>(R.id.appearanceButton)
        val themes = listOf("dark","light","system")
        val titles = arrayOf("Tamna","Svetla","Prati sistem")
        appearanceButton.text = "Tema · " + titles[themes.indexOf(settings.appearance).coerceAtLeast(0)]
        appearanceButton.setOnClickListener {
            if (fullBackupBusy || audioAnalysisBusy || MonitorService.isActive || (::manualBurst.isInitialized && manualBurst.isRunning)) {
                toast("Zaustavi praćenje, test ili backup pre promene teme."); return@setOnClickListener
            }
            AlertDialog.Builder(this).setTitle("Izgled aplikacije")
                .setSingleChoiceItems(titles,themes.indexOf(settings.appearance)) { dialog, which ->
                    dialog.dismiss()
                    if (settings.appearance != themes[which]) {
                        settings.appearance = themes[which]
                        recreate()
                    }
                }.setNegativeButton("Otkaži",null).show()
        }
        val filter = findViewById<Spinner>(R.id.clipFilter)
        val values = listOf("all","unreviewed","snore","false","uncertain")
        filter.adapter = ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf("Svi snimci","Neocenjeni","Hrkanje","Lažni alarmi","Nejasni"))
        filter.setSelection(values.indexOf(clipFilter).coerceAtLeast(0))
        filter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                clipFilter = values[position]
                lastClipSignature = ""
                if (currentTab == 2) showSavedClips()
            }
        }
    }

    // Below Android 13 the back key still arrives here.
    @Deprecated("Activity back handling; subpages return to their parent first")
    override fun onBackPressed() {
        AppNavigation.backTarget(currentTab)?.let { selectTab(it) } ?: @Suppress("DEPRECATION") super.onBackPressed()
    }

    // Android 13+ (and always on 16 with targetSdk 36): claim back only while a subpage is open,
    // so the system back gesture still leaves the app from the main tabs.
    private var subpageBackCallback: android.window.OnBackInvokedCallback? = null

    private fun updateSubpageBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val dispatcher = onBackInvokedDispatcher
        val onSubpage = AppNavigation.backTarget(currentTab) != null
        if (onSubpage && subpageBackCallback == null) {
            subpageBackCallback = android.window.OnBackInvokedCallback {
                AppNavigation.backTarget(currentTab)?.let { selectTab(it) }
            }.also {
                dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, it)
            }
        } else if (!onSubpage) {
            subpageBackCallback?.let { dispatcher.unregisterOnBackInvokedCallback(it) }
            subpageBackCallback = null
        }
    }

    private fun updateWatchChoice() {
        val profile = settings.watchProfile
        findViewById<Button>(R.id.watchChoiceButton).text = "Sat: ${profile?.label ?: "izaberi"}"
        findViewById<TextView>(R.id.watchChoiceNote).text = if (profile == null)
            "Izaberi sat ili narukvicu da dobiješ pravo uputstvo. SnoreGuard šalje obaveštenje, a aplikacija sata odlučuje da li sat vibrira."
            else {
                val status = when {
                    settings.watchConfirmed(System.currentTimeMillis()) -> "proba na tvom satu je potvrđena"
                    profile.confirmed -> "proveren na pravim noćima"
                    else -> "još nije proveren — isprobaj vibraciju ispod"
                }
                "${profile.companionApp.replaceFirstChar { it.uppercase() }} · $status. ${profile.tip}"
            }
    }

    private fun chooseWatch() {
        val profiles = WatchProfile.values()
        val current = profiles.indexOf(settings.watchProfile)
        AlertDialog.Builder(this)
            .setTitle("Koji sat ili narukvicu koristiš?")
            .setSingleChoiceItems(profiles.map { it.label }.toTypedArray(), current) { dialog, which ->
                val picked = profiles[which]
                if (picked != settings.watchProfile) {
                    settings.watchProfile = picked
                    // Vibration was confirmed for the old watch, not the new one.
                    settings.clearWatchConfirmation()
                }
                dialog.dismiss()
                updateWatchChoice()
                refresh()
            }
            .setNegativeButton("Otkaži", null)
            .show()
    }

    /** Plays the recording closest to the tapped part of the night, so the chart can be checked by ear. */
    private fun playClipNear(from: Long, to: Long) {
        val margin = 5 * 60_000L
        val middle = (from + to) / 2
        val clip = clipStore.list().filter { it.recordedAt in (from - margin)..(to + margin) }
            .minByOrNull { kotlin.math.abs(it.recordedAt - middle) }
        if (clip == null) {
            toast(if (settings.saveSnoreClips) "Nema snimka iz tog dela noći." else "Snimanje zvuka je isključeno u Podešavanjima.")
            return
        }
        playClip(clip)
    }

    private fun showScoreHelp() {
        AlertDialog.Builder(this)
            .setTitle("Šta znači skor hrkanja?")
            .setMessage("Skor pokazuje koliki deo noći je SnoreGuard čuo hrkanje. 0 znači da hrkanja skoro nije bilo, " +
                "a 100 da je hrkanje trajalo četvrtinu noći ili duže. Skor ne meri jačinu zvuka. Manje je bolje.\n\n" +
                "0–5 skoro bez hrkanja · 6–25 malo · 26–60 umereno · 61–100 mnogo\n\n" +
                "Noći se razlikuju (alkohol, prehlada, položaj). Prati prosek poslednjih 7 noći.\n\n" +
                "SnoreGuard nije medicinski uređaj i ne postavlja dijagnozu. Ako se često budiš umoran ili te hrkanje brine, razgovaraj sa lekarom.")
            .setPositiveButton("Razumem", null)
            .show()
    }

    /** Izveštaji: 0 = one night, 1 = trends across nights. */
    private var reportSegment = 0

    private fun showReportSegment(segment: Int, refreshAfter: Boolean = true) {
        reportSegment = segment
        findViewById<android.view.View>(R.id.reportNightSection).visibility = if (segment == 0) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(R.id.reportTrendsSection).visibility = if (segment == 1) android.view.View.VISIBLE else android.view.View.GONE
        listOf(R.id.reportNightTab to 0, R.id.reportTrendsTab to 1).forEach { (id, value) ->
            findViewById<Button>(id).apply {
                val on = value == segment
                setBackgroundResource(if (on) R.drawable.bg_primary else R.drawable.bg_secondary)
                setTextColor(getColor(if (on) R.color.button_text else R.color.text_primary))
                isSelected = on
                contentDescription = text.toString() + if (on) ", izabrano" else ""
            }
        }
        if (refreshAfter) refresh()
    }

    private fun selectTab(index: Int) {
        val scroll = findViewById<android.widget.ScrollView>(R.id.pageScroll)
        if (navigationReady && index != currentTab) tabScroll[currentTab] = scroll.scrollY
        if (index != currentTab) { cancelAudioAnalysis(); stopPlayback() }
        if (index != 1) clearSleep()
        currentTab = index
        navigationReady = true
        updateSubpageBackCallback()
        val pages = listOf(R.id.pageMonitor, R.id.pageStats, R.id.pageClips, R.id.pageSettings, R.id.pageSetup)
        val tabs = listOf(R.id.tabMonitor, R.id.tabStats, R.id.tabClips, R.id.tabSettings)
        pages.forEachIndexed { i, id -> findViewById<android.view.View>(id).visibility =
            if (i == index) android.view.View.VISIBLE else android.view.View.GONE }
        tabs.forEachIndexed { i, id ->
            findViewById<Button>(id).apply {
                // Subpages keep their parent tab highlighted.
                val on = i == AppNavigation.highlightedTab(index)
                isSelected = on
                setBackgroundResource(if (on) R.drawable.bg_nav_selected else R.drawable.bg_nav_unselected)
                val tint=getColor(if (on) R.color.primary else R.color.nav_unselected)
                setTextColor(tint)
                compoundDrawableTintList=android.content.res.ColorStateList.valueOf(tint)
                setTypeface(Fonts.bold(this@MainActivity))
                contentDescription = text.toString() + if (on) ", izabrano" else ""
            }
        }
        val generation = ++scrollGeneration
        refresh()
        scroll.post { if (generation == scrollGeneration) scroll.scrollTo(0,tabScroll[index]) }
    }

    private fun records(): List<JSONObject> {
        val raw = store.historySnapshot()
        if (raw != cachedHistoryRaw) {
            val parsed = runCatching { org.json.JSONArray(raw) }.getOrElse { org.json.JSONArray() }
            cachedHistoryRows = (0 until parsed.length()).mapNotNull { parsed.optJSONObject(it) }
            cachedHistoryRaw = raw
        }
        return cachedHistoryRows
    }

    private fun pickNight() {
        val rows = records()
        if (rows.isEmpty()) { toast("Nema sačuvanih sesija."); return }
        val zone = java.time.ZoneId.systemDefault()
        fun day(item: JSONObject) = java.time.Instant.ofEpochMilli(item.optLong("start")).atZone(zone).toLocalDate()
        val chosen = rows.firstOrNull { it.optLong("start") == selectedNightStart && it.optLong("end") == selectedNightEnd } ?: rows.first()
        val initial = day(chosen)
        val dialog = android.app.DatePickerDialog(this, { _, year, month, dayOfMonth ->
            val date = java.time.LocalDate.of(year, month + 1, dayOfMonth)
            val matches = rows.filter { day(it) == date }
            if (matches.isEmpty()) toast("Nema sesije započete tog datuma.")
            else {
                fun choose(item: JSONObject) {
                    selectedNightStart = item.optLong("start"); selectedNightEnd = item.optLong("end"); refresh()
                }
                if (matches.size == 1) choose(matches.first())
                else AlertDialog.Builder(this).setTitle("Izaberi sesiju")
                    .setItems(matches.map { dateFormat.format(Date(it.optLong("start"))) + " • " + it.optInt("episodes") + " događaja" }.toTypedArray()) { _, which -> choose(matches[which]) }.show()
            }
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
        dialog.datePicker.minDate = rows.minOf { day(it) }.atStartOfDay(zone).toInstant().toEpochMilli()
        dialog.datePicker.maxDate = rows.maxOf { day(it) }.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        dialog.show()
    }

    private fun sessionSummary(item: JSONObject?): String {
        if (item == null) return "Još nema završene sesije."
        val start = item.optLong("start")
        val end = item.optLong("end")
        val result = NightReport.metrics(item)
        return dateFormat.format(Date(start)) + " – " + dateFormat.format(Date(end)) +
            "\nPraćenje: " + NightReport.decimal((end - start).coerceAtLeast(0) / 3600000.0) + " h" +
            "\nPrepoznati hrkaji: " + item.optInt("episodes") +
            "\n" + (result?.let { "Hrkanja po analiziranom satu: " + NightReport.decimal(it.eventsPerHour) } ?: "Stopa hrkanja nije dostupna") +
            "\nVibracije poslate na sat: " + item.optInt("alerts") + " • obaveštenja: " +
            (if (item.has("notifications")) item.optInt("notifications").toString() else "nepoznato") +
            "\n" + alarmPlanLabel(item) + "\n\n" + reliabilitySummary(item)
    }

    private fun alarmPlanLabel(item: JSONObject): String {
        val raw = item.optJSONObject("alarmPlanV1")
        if (raw == null) {
            val mode = AlertMode.values().firstOrNull { it.name == item.optString("alertMode") }
            return mode?.let { AlarmPlan(it.steps).description() + " (raniji režim)" } ?: "Nepoznat plan alarma"
        }
        return runCatching {
            AlarmPlan(raw.optInt("steps"),raw.optInt("intervalSeconds"),
                raw.optInt("cooldownSeconds"),raw.optBoolean("progressive")).description()
        }.getOrDefault("Nepoznat plan alarma")
    }

    private fun reliabilitySummary(item: JSONObject): String {
        val r = item.optJSONObject("reliabilityV1")
            ?: return "Pouzdanost: detaljni podaci dostupni od v0.10.5."
        val posted = item.optInt("notifications")
        val blocked = r.optInt("blocked")
        val errors = r.optInt("sendErrors")
        val startup = r.optInt("startupStalls")
        val mic = r.optInt("microphoneStalls")
        val ai = r.optInt("aiStalls")
        val storage = r.optInt("storageStalls")
        val workerErrors = r.optInt("workerErrors")
        val stop = item.optString("stopReason")
        val coverage = NightReport.metrics(item)?.coverage?.let {
            NightReport.decimal(100 * it) + "%"
        } ?: "—"
        val state = if (workerErrors > 0 || startup+mic+ai+storage+blocked+errors > 0 ||
            stop.contains("prekinuo", ignoreCase = true) || stop.contains("neočekivano", ignoreCase = true))
            "Zabeleženi problemi" else "Nema zabeleženih problema (nije garancija isporuke)"
        return "POUZDANOST · $state\n" +
            "Obaveštenja predata Androidu: $posted · blokirana: $blocked · greške slanja: $errors\n" +
            "Neuspešan prvi korak serije: ${r.optInt("failedFirst")}\n" +
            "Zastoji: pokretanje $startup · mikrofon $mic · AI $ai · obrada/čuvanje $storage\n" +
            "Greške radne niti: $workerErrors · najduži primećeni zastoj: ${r.optLong("maxObservedStallMs")/1000} s\n" +
            "Pokrivenost analize: $coverage\n" +
            (if (r.has("micSilencedMs")) "Mikrofon zauzet drugom aplikacijom ili pozivom: " +
                (r.optLong("micSilencedMs") / 60_000L) + " min (" + r.optInt("micSilencedEpisodes") + "×)\n" else "") +
            "Izuzetak od Android optimizacije baterije na početku: " +
            (if (r.optBoolean("batteryExemptAtStart")) "da" else "ne") + " · štednja baterije: " +
            (if (r.optBoolean("powerSaveAtStart")) "uključena" else "isključena") + "\n" +
            "Završetak: " + stop.ifBlank { "sesija u toku" } +
            "\nVibracija sata nije potvrđena."
    }

    private fun showArchive(rows: List<JSONObject>, item: JSONObject?) {
        val latest = rows.firstOrNull()
        val metrics = latest?.let { NightReport.metrics(it) }
        val response = latest?.let { AlertResponseRecord.read(it) }
        findViewById<TextView>(R.id.selectedReliability).text = item?.let { sessionSummary(it) } ?: "Nema podataka."
        renderNightNav(rows, item)
        // Noć shows only last night's score; the full report is in Izveštaji.
        renderNightCard(R.id.lastNightCard, 0, 0, 0, latest, rows)
        renderNightCard(R.id.selectedNightCard, R.id.selectedNightScore, R.id.selectedNightFlow, R.id.selectedNightFactors, item, rows)
        // Without a selected night there is nothing to unfold; never show an older night's details.
        val details = findViewById<android.view.View>(R.id.nightDetailsPanel)
        findViewById<android.view.View>(R.id.nightDetailsToggle).visibility = if (item == null) android.view.View.GONE else android.view.View.VISIBLE
        details.visibility = if (item != null && sectionStates[R.id.nightDetailsPanel] == true) android.view.View.VISIBLE else android.view.View.GONE
    }

    /** Older = +1, newer = -1; history is sorted newest first. */
    private fun stepNight(delta: Int) {
        val rows = records()
        if (rows.isEmpty()) return
        val current = rows.indexOfFirst { it.optLong("start") == selectedNightStart && it.optLong("end") == selectedNightEnd }
            .let { if (it < 0) 0 else it }
        val target = rows.getOrNull(current + delta) ?: return
        selectedNightStart = target.optLong("start")
        selectedNightEnd = target.optLong("end")
        refresh()
    }

    private fun renderNightNav(rows: List<JSONObject>, item: JSONObject?) {
        val title = findViewById<TextView>(R.id.nightTitle)
        val subtitle = findViewById<TextView>(R.id.nightSubtitle)
        val index = if (item == null) -1 else rows.indexOf(item)
        if (item == null) {
            title.text = "Nema završene noći"
            subtitle.text = ""
        } else {
            val locale = Locale.forLanguageTag("sr-Latn-RS")
            val zone = java.time.ZoneId.systemDefault()
            val from = java.time.Instant.ofEpochMilli(item.optLong("start")).atZone(zone)
            val to = java.time.Instant.ofEpochMilli(item.optLong("end")).atZone(zone)
            val day = java.time.format.DateTimeFormatter.ofPattern("d. MMM", locale)
            val time = java.time.format.DateTimeFormatter.ofPattern("HH:mm", locale)
            title.text = if (from.toLocalDate() == to.toLocalDate()) "Noć " + from.format(day)
                else "Noć " + from.dayOfMonth + ". na " + to.format(day)
            subtitle.text = from.format(time) + " – " + to.format(time) + if (index == 0) " · poslednja" else ""
        }
        val older = index >= 0 && index < rows.size - 1
        val newer = index > 0
        findViewById<android.view.View>(R.id.prevNightButton).apply { isEnabled = older; alpha = if (older) 1f else 0.35f }
        findViewById<android.view.View>(R.id.nextNightButton).apply { isEnabled = newer; alpha = if (newer) 1f else 0.35f }
    }

    private fun nightScore(row: JSONObject): Int? =
        NightReport.metrics(row)?.let { NightCharts.score(it.positivePercent, it.score) }

    /** Morning report card: banded night score plus the 10-minute flow chart. */
    private fun factorsOf(row: JSONObject): Set<String> {
        val tags = row.optJSONArray(NightFactors.FIELD) ?: return emptySet()
        return (0 until tags.length()).mapNotNull { tags.opt(it) as? String }
            .filter { it in NightFactors.allKeys }.toSet()
    }

    /** Toggle chips for what was different that night; saved on the finished session. */
    private fun renderFactorChips(containerId: Int, item: JSONObject) {
        val container = findViewById<LinearLayout>(containerId)
        val selected = factorsOf(item)
        val key = "${item.optLong("start")}:${item.optLong("end")}:" + NightFactors.ordered(selected).joinToString(",")
        if (container.tag == key) return
        container.tag = key
        container.removeAllViews()
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        val options = NightFactors.Factor.values().map { it.key to it.label } + (NightFactors.NONE to "Ništa posebno")
        options.chunked(3).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            container.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            chunk.forEachIndexed { index, (factorKey, label) ->
                val on = factorKey in selected
                row.addView(Button(this).apply {
                    text = label
                    isAllCaps = false
                    textSize = 13f
                    minHeight = dp(44)
                    minimumHeight = dp(44)
                    setPadding(dp(6), 0, dp(6), 0)
                    setBackgroundResource(if (on) R.drawable.bg_primary else R.drawable.bg_secondary)
                    setTextColor(getColor(if (on) R.color.button_text else R.color.text_primary))
                    isSelected = on
                    contentDescription = label + if (on) ", označeno" else ""
                    setOnClickListener {
                        val next = NightFactors.toggle(selected, factorKey)
                        val saved = runCatching {
                            store.setFactors(item.optLong("start"), item.optLong("end"), next)
                        }.getOrDefault(false)
                        if (!saved) Toast.makeText(this@MainActivity, "Oznaka nije sačuvana.", Toast.LENGTH_SHORT).show()
                        refresh()
                    }
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (index > 0) marginStart = dp(6) })
            }
            repeat(3 - chunk.size) {
                row.addView(android.view.View(this), LinearLayout.LayoutParams(0, 0, 1f).apply { marginStart = dp(6) })
            }
        }
    }

    private fun renderNightCard(cardId: Int, scoreId: Int, flowId: Int, factorsId: Int, item: JSONObject?, history: List<JSONObject>) {
        val card = findViewById<android.view.View>(cardId)
        if (item == null) { card.visibility = android.view.View.GONE; return }
        card.visibility = android.view.View.VISIBLE
        val start = item.optLong("start")
        val end = item.optLong("end")
        val metrics = NightReport.metrics(item)
        val score = nightScore(item)
        val previous = history.filter { !it.optBoolean("isTest") && it.optLong("start") < start &&
                it.optString("sensitivity") == item.optString("sensitivity") }
            .sortedByDescending { it.optLong("start") }.take(7).mapNotNull { nightScore(it) }
        val average = if (previous.size >= 3) kotlin.math.round(previous.average()).toInt() else null
        val response = AlertResponseRecord.read(item)
        // One estimate everywhere: snoring frames × window step, as in the live counters.
        val snoreSeconds = item.optInt("snoreFrames").toLong() * item.optInt("hopMs", 975) / 1_000L
        val tagged = factorsOf(item).mapNotNull { key -> NightFactors.Factor.values().firstOrNull { it.key == key }?.label }
        val sentences = NightSummary.sentences(snoreSeconds, (end - start).coerceAtLeast(0L) / 1_000L,
            item.optInt("alerts"), response?.settled ?: 0, response?.assessed ?: 0, score, average,
            settings.watchConfirmed(System.currentTimeMillis())).let { lines ->
                (if (score == null) listOf(NightSummary.missingScore((end - start).coerceAtLeast(0L) / 1_000L, metrics?.coverage)) + lines else lines) +
                    listOfNotNull(NightSummary.trendNote(score, average, tagged))
            }.joinToString("\n")
        if (cardId == R.id.lastNightCard) {
            findViewById<TextView>(R.id.lastNightHeadline).text = NightSummary.headline(score)
            findViewById<TextView>(R.id.lastNightText).text = sentences
            val taggable = !item.optBoolean("isTest")
            findViewById<android.view.View>(R.id.lastNightFactorsTitle).visibility = if (taggable) android.view.View.VISIBLE else android.view.View.GONE
            if (taggable) renderFactorChips(R.id.lastNightFactors, item)
            return
        }
        findViewById<NightScoreView>(scoreId).show(score, "", NightSummary.scoreStats(snoreSeconds, metrics?.positivePercent,
            item.optInt("alerts"), response?.settled ?: 0, response?.assessed ?: 0))
        val vibration = NightSummary.vibrationCard(response?.settled ?: 0, response?.assessed ?: 0,
            response?.series.orEmpty().mapNotNull { it.quietAfterMs?.let { ms -> kotlin.math.round(ms / 1000.0).toInt() } })
        findViewById<android.view.View>(R.id.vibrationCard).visibility = if (vibration == null) android.view.View.GONE else android.view.View.VISIBLE
        vibration?.let {
            findViewById<TextView>(R.id.vibrationTitle).text = it.title
            findViewById<TextView>(R.id.vibrationDots).text = it.dots
            findViewById<TextView>(R.id.vibrationDetail).apply { text = it.detail; visibility = if (it.detail.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE }
        }
        findViewById<TextView>(R.id.selectedNightText).text = sentences
        val offsets = if (item.has("eventOffsetsV1"))
            SleepTimeline.parse(item.optString("eventOffsetsV1"), SleepTimeline.SNORE_LIMIT) else null
        val notifications = if (item.has("notificationOffsetsV1"))
            SleepTimeline.parse(item.optString("notificationOffsetsV1"), SleepTimeline.ALERT_LIMIT) else null
        findViewById<NightFlowChartView>(flowId).show(
            if (offsets == null) emptyList() else NightCharts.buckets(offsets, end - start),
            NightCharts.markers(response?.series, notifications, start, end), start, end)
        val episodeItems = if (offsets == null || end <= start) emptyList() else {
            val span = ((end - start) / 1000.0).coerceAtLeast(1.0)
            TrendCharts.episodes(offsets).sortedByDescending { it.durationSec }.take(5).sortedBy { it.startSec }.map { e ->
                val at = java.time.Instant.ofEpochMilli(start + e.startSec * 1000L).atZone(java.time.ZoneId.systemDefault())
                EpisodesView.Item(String.format(Locale.ROOT, "%02d:%02d", at.hour, at.minute),
                    (e.startSec / span).toFloat(), (e.durationSec / span).toFloat(),
                    maxOf(1, kotlin.math.round(e.durationSec / 60.0).toInt()),
                    TrendCharts.endedByAlarm(e, start, response?.series))
            }
        }
        findViewById<EpisodesView>(R.id.selectedNightEpisodes).show(episodeItems)
        val reactionSeries = response?.series.orEmpty()
        findViewById<ReactionStripView>(R.id.selectedNightReaction).show(
            reactionSeries.mapNotNull { it.quietAfterMs?.let { ms -> kotlin.math.round(ms / 1000.0).toInt() } },
            reactionSeries.count { it.outcome == AlertResponseTracker.Outcome.CONTINUED })
        val pauseSummary = findViewById<TextView>(R.id.selectedNightPausesSummary)
        val pauseStrip = findViewById<PauseStripView>(R.id.selectedNightPauses)
        if (!item.has(SessionStore.PAUSE_COUNT)) {
            pauseSummary.text = "Ova noć je snimljena pre nego što su tihi razmaci počeli da se prate."
            pauseStrip.show(emptyList(), start, end)
        } else {
            val list = item.optJSONArray(SessionStore.PAUSES)
            val marks = (0 until (list?.length() ?: 0)).mapNotNull { list?.optJSONArray(it) }.map {
                PauseStripView.Mark(((it.optLong(0) * 1000.0) / (end - start).coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f), it.optInt(1))
            }
            val count = item.optInt(SessionStore.PAUSE_COUNT)
            pauseSummary.text = NightSummary.quietGaps(count, marks.maxOfOrNull { it.seconds })
            pauseStrip.show(marks, start, end)
        }
        if (!item.optBoolean("isTest")) renderFactorChips(factorsId, item)
    }

    private fun requirePermissionsThen(action: String) {
        val missing = mutableListOf<String>()
        if ((action == "start" || action == "snore_test") &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        // Detection test must run even if the user has notifications disabled.
        if (action != "snore_test" && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            pendingAction = action
            requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
            return
        }
        executeAction(action)
    }

    private fun executeAction(action: String) {
        if (action == "test" || action == "test_burst") {
            if (fullBackupBusy || audioAnalysisBusy) { toast("Prvo završi obradu podataka."); return }
            if (MonitorService.isActive) { toast("Zaustavi praćenje pre testa alarma."); return }
            if (!AlertNotifier.canPostWatchAlert(this)) {
                toast("Uključi SnoreGuard obaveštenja u Android podešavanjima.")
                return
            }
            if (action == "test") {
                try {
                    AlertNotifier.sendWatchAlert(this, test = true, totalSteps = 1)
                    toast("Jedno test obaveštenje je poslato.")
                } catch (ex: Exception) {
                    toast("Test nije uspeo: ${ex.message}")
                }
            } else if (!manualBurst.isRunning) {
                settings.clearWatchConfirmation()
                configureTestBurst()
                testBurst.isEnabled = false
                testBurstStatus.text = "Počinje test: ${settings.alarmPlan.steps} obaveštenja"
                if (!manualBurst.start()) {
                    testBurst.isEnabled = true
                    testBurstStatus.text = "Test nije pokrenut: proveri dozvole i obaveštenja."
                }
            }
            return
        }
        if (action == "start" || action == "snore_test") {
            cancelAudioAnalysis()
            stopPlayback()
            if (fullBackupBusy || audioAnalysisBusy) { toast("Prvo završi obradu podataka."); return }
            if (manualBurst.isRunning) { toast("Prvo završi test alarma."); return }
            val isTest = action == "snore_test"
            if (!isTest && !NightWindow.isNight(
                    LocalTime.now(), settings.windowStart(), settings.windowEnd())) {
                toast("Praćenje je dostupno samo u izabranom intervalu " +
                    Settings.timeLabel(settings.windowStartMinutes) + "–" +
                    Settings.timeLabel(settings.windowEndMinutes) + ".")
                return
            }
            val manager = getSystemService(android.app.NotificationManager::class.java)
            if (!isTest && !AlertNotifier.canPostWatchAlert(this)) {
                toast("Obaveštenja i kanal alarma moraju biti uključeni da bi sat vibrirao.")
                return
            }
            try {
                startForegroundService(Intent(this, MonitorService::class.java).setAction(
                    if (isTest) MonitorService.ACTION_TEST else MonitorService.ACTION_START))
                toast(if (isTest) "Pokrećem 90-sekundni test prepoznavanja hrkanja."
                      else "Pokrećem lokalno praćenje hrkanja.")
            } catch (ex: Exception) {
                toast("Praćenje nije pokrenuto: ${ex.message}")
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_SETUP) { refreshReadiness(); showSetupGuide(); return }
        if (requestCode == REQUEST_SLEEP) {
            toast(if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED)
                "Dozvola data. Dodirni Učitaj san." else "Dozvola za san nije data.")
            return
        }
        if (requestCode == REQUEST_PERMISSIONS) {
            val action = pendingAction
            pendingAction = null
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED } && action != null) {
                executeAction(action)
            } else {
                toast("Dozvole nisu date. Mikrofon i obaveštenja su potrebni za praćenje.")
                showSetupGuide()
            }
        }
    }

    private fun notificationsEnabled(): Boolean =
        getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()

    private fun refresh() {
        val running = MonitorService.isActive
        val testing = running && MonitorService.isTestSession
        startStop.text = if (running) "Zaustavi praćenje" else "Počni spavanje"
        renderHomeHeader()
        startStop.isEnabled = !fullBackupBusy
        findViewById<Button>(R.id.fullExportButton).isEnabled =
            !fullBackupBusy && !running
        findViewById<Button>(R.id.fullImportButton).isEnabled =
            !fullBackupBusy && !running
        status.text = when {
            testing -> "● Test mikrofona"
            running -> "● Praćenje je aktivno"
            else -> "Spremno za praćenje"
        }
        findViewById<TextView>(R.id.monitorSchedule).text = when {
            testing -> "Test mikrofona · nezavisno od rasporeda"
            running -> "Sat vibrira kad čuje hrkanje · praćenje staje u " + Settings.timeLabel(settings.windowEndMinutes)
            else -> "Praćenje od " + Settings.timeLabel(settings.windowStartMinutes) + " do " +
                Settings.timeLabel(settings.windowEndMinutes) + " · sat vibrira kad čuje hrkanje"
        }
        status.setTextColor(getColor(if(running) R.color.primary else R.color.text_primary))
        if (!running) testStopRequested = false
        snoreTestButton.isEnabled = (!running || (testing && !testStopRequested)) &&
            !fullBackupBusy
        snoreTestButton.text = when {
            testing && testStopRequested -> "Zaustavljam test…"
            testing -> "Zaustavi test hrkanja"
            else -> "Testiraj prepoznavanje hrkanja (90 s)"
        }
        snoreTestStatus.text = when {
            testing && testStopRequested -> "Zaustavljam test…"
            testing -> "Test traje najviše 90 sekundi. Probaj da simuliraš hrkanje. " +
                "Dodirni isto dugme da ga prekineš. Snimci i noćna istorija se ne čuvaju."
            running -> "Noćno praćenje je aktivno. Test možeš pokrenuti nakon zaustavljanja."
            else -> "Test prepoznavanja radi kada god želiš, nezavisno od izabranog vremena."
        }
        description.text = if (testing) {
            "AI proverava mikrofon i prepoznavanje hrkanja u probnom režimu."
        } else if (running) {
            "Praćenje je u toku. Obrada zvuka je lokalna. Promene rasporeda važe pri sledećem pokretanju."
        } else "Pokreni noćno praćenje u izabranom intervalu. Test mikrofona je dostupan u bilo koje vreme."

        val active = store.active()
        val rows = records()
        val latest = active ?: rows.firstOrNull()
        val selected = rows.firstOrNull { it.optLong("start") == selectedNightStart && it.optLong("end") == selectedNightEnd }
            ?: rows.firstOrNull()
        findViewById<TextView>(R.id.globalStatus).apply {
            text = if(testing) "● Test u toku" else if(running) "● Aktivno praćenje" else "Lokalna obrada · privatno"
            setTextColor(getColor(if(running) R.color.primary else R.color.text_secondary))
        }
        if (active != null) {
            val age=System.currentTimeMillis()-active.optLong("lastUpdate",System.currentTimeMillis())
            confidence.text = if (age > 30_000L) {
                "⚠ Nema novih rezultata više od 30 s — proveri dijagnostiku."
            } else if (active.optBoolean("modelActive")) {
                "YAMNet lokalno • YAMNet verovatnoća: ${"%.2f".format(Locale.US, active.optDouble("lastScore"))} (prag ${"%.2f".format(Locale.US, active.optDouble("threshold", 0.07))})"
            } else "AI model se učitava…"
            confidence.typeface = if (age > 30_000L) Fonts.bold(this@MainActivity) else Fonts.regular(this@MainActivity)
        } else {
            confidence.typeface = Fonts.regular(this@MainActivity)
            confidence.text = "YAMNet • lokalna obrada; WAV snimci samo ako je opcija uključena"
        }
        showStats(latest, active != null)
        showDiagnostics(latest, active != null)
        if (currentTab == 1 && sectionStates[R.id.historyPanel] == true) showHistory(rows)
        if (currentTab == 0 || currentTab == 1) showArchive(rows, selected)
        if (currentTab == 1) {
            if (sectionStates[R.id.nightDetailsPanel] == true || reportSegment == 1) showCharts(selected, rows)
            showAdvancedAnalytics(selected, false)
            val key = selected?.let { it.optLong("start").toString() + ":" + it.optLong("end") }.orEmpty()
            if (key != sleepSelection || (Build.VERSION.SDK_INT >= 34 &&
                    checkSelfPermission("android.permission.health.READ_SLEEP") != PackageManager.PERMISSION_GRANTED)) {
                clearSleep()
                sleepSelection = key
            }
        }
        if (currentTab == 2) showSavedClips()
        if (currentTab == AppNavigation.NIGHT || currentTab == AppNavigation.SETUP) refreshReadiness()
        findViewById<Switch>(R.id.phoneVibrationSwitch).isEnabled = !manualBurst.isRunning
        test.isEnabled = !running && !fullBackupBusy && !audioAnalysisBusy && !manualBurst.isRunning
        testBurst.isEnabled = !running && !fullBackupBusy && !audioAnalysisBusy && !manualBurst.isRunning
        alertModeSpinner.isEnabled = !manualBurst.isRunning
        errors.text = store.error()
        errors.visibility = if (errors.text.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
        applyViewMode()
    }

    private fun renderHomeHeader() {
        val now = java.time.LocalDateTime.now()
        val locale = Locale.forLanguageTag("sr-Latn-RS")
        val date = now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM", locale))
        findViewById<TextView>(R.id.homeDate).text = date.replaceFirstChar { it.titlecase(locale) }
        findViewById<TextView>(R.id.homeGreeting).text = when (now.hour) {
            in 5..10 -> "Dobro jutro"
            in 11..17 -> "Dobar dan"
            in 18..20 -> "Dobro veče"
            else -> "Laku noć"
        }
    }

    /** Simple mode hides developer-level diagnostics and detailed analytics; nothing is deleted. */
    private fun applyViewMode() {
        val advanced = settings.advancedMode
        val running = MonitorService.isActive
        fun show(visible: Boolean) = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        // Live numbers exist only while monitoring; last night is summarised in the "Sinoć" card.
        findViewById<android.view.View>(R.id.liveCard).visibility = show(running)
        listOf(R.id.statusLabel, R.id.globalStatus).forEach {
            findViewById<android.view.View>(it).visibility = show(running || advanced)
        }
        listOf(R.id.liveDescription, R.id.liveConfidence, R.id.versionText,
            R.id.statsDashboard, R.id.reliabilityPanel, R.id.hourlyPanel, R.id.comparisonDetails,
            R.id.testButton, R.id.confirmWatchButton,
            R.id.weekdayCard, R.id.heatmapCard, R.id.historyToggle,
            R.id.sensitivityLabel, R.id.sensitivitySpinner, R.id.sensitivityNote, R.id.sensitivityTech1, R.id.sensitivityTech2,
            R.id.alarmModeLabel, R.id.alertModeSpinner, R.id.alarmModeNote, R.id.customAlarmButton, R.id.customAlarmSummary,
            R.id.alarmWindowNote, R.id.smartFollowupsSwitch, R.id.smartFollowupsNote,
            R.id.statsOnlyTitle, R.id.backupButton, R.id.restoreButton, R.id.exportCsvButton, R.id.exportStatus).forEach {
            findViewById<android.view.View>(it).visibility = show(advanced)
        }
        val shown = if (advanced) android.view.View.VISIBLE else android.view.View.GONE
        listOf(R.id.diagnosticsToggle,
            R.id.advancedTrendsCard, R.id.adaptiveTrendsCard).forEach { findViewById<android.view.View>(it).visibility = shown }
        if (advanced) return
        listOf(R.id.diagnosticsToggle to R.id.diagnosticsPanel, R.id.historyToggle to R.id.historyPanel).forEach { (toggleId, panelId) ->
            if (sectionStates[panelId] == true) {
                sectionStates[panelId] = false
                findViewById<Button>(toggleId).apply { text = text.toString().replace("−", "+") }
            }
            findViewById<android.view.View>(panelId).visibility = android.view.View.GONE
        }
    }

    private fun showStats(item: JSONObject?, active: Boolean) {
        if (item == null) {
            sessionTime.text = "Još nema praćenja"
            episodeStats.text = "Prepoznati hrkaji: 0"
            snoreStats.text = "Procenjeno hrkanje: 0 s"
            alertStats.text = "Vibracije: 0 · Predato Androidu: 0"
            return
        }
        val begin = item.optLong("start")
        val end = if (active) System.currentTimeMillis() else item.optLong("end", begin)
        val elapsed = (end - begin).coerceAtLeast(0L) / 1000L
        val elapsedLabel = String.format(Locale.ROOT, "%02d:%02d:%02d", elapsed / 3600, elapsed / 60 % 60, elapsed % 60)
        sessionTime.text = if (active) "$elapsedLabel\nPraćenje od: " + dateFormat.format(Date(begin))
            else "Poslednja sesija  •  $elapsedLabel\n" + dateFormat.format(Date(begin))
        val newDetector = item.optString("detectorVersion") == "breaths_v1"
        val episodeTitle = if (newDetector) "Prepoznati pojedinačni hrkaji" else "Epizode hrkanja (stara detekcija)"
        episodeStats.text = "$episodeTitle: ${item.optInt("episodes")}"
        val seconds = (item.optInt("snoreFrames").toLong() * item.optInt("hopMs", 975) / 1_000L).toInt()
        snoreStats.text = "Procenjeno hrkanje: ${seconds / 60} min ${seconds % 60} s"
        val postedLabel = if (item.has("notifications")) item.optInt("notifications").toString() else "nepoznato"
        val reliability = item.optJSONObject("reliabilityV1")
        val deliveryDetails = reliability?.let {
            "\nBlokirana: ${it.optInt("blocked")} · Greške slanja: ${it.optInt("sendErrors")}"
        } ?: "\nDetalji slanja nisu dostupni."
        val failed = reliability?.let { it.optInt("blocked") + it.optInt("sendErrors") } ?: 0
        alertStats.text = if (settings.advancedMode) "Vibracije poslate na sat: ${item.optInt("alerts")}\nPredato Androidu: $postedLabel" +
            deliveryDetails + "\nVibracija sata nije automatski potvrđena."
        else "Vibracije: ${item.optInt("alerts")}" +
            if (failed > 0) "\n⚠ $failed ${if (failed == 1) "vibracija nije poslata" else "vibracija nije poslato"}. Proveri obaveštenja u Pripremi." else ""
    }

    private fun showDiagnostics(item: JSONObject?, active: Boolean) {
        if (item == null) {
            diagnostics.text = "Dijagnostika: nema podataka."
            return
        }
        val frames = item.optInt("analysedFrames")
        val threshold = item.optDouble("threshold", 0.07)
        val age = System.currentTimeMillis() - item.optLong("lastUpdate", System.currentTimeMillis())
        val freshness = if (active && age > 30_000L) {
            "⚠ Nema novih rezultata duže od 30 s — proveri praćenje."
        } else if (active) {
            "AI analiza je aktivna."
        } else {
            "Završetak: ${item.optString("stopReason", "Nepoznato")}"
        }
        val aiGaps = if (item.has("inferenceGaps5s")) {
            "Zastoji AI analize duži od 5 s: ${item.optInt("inferenceGaps5s")} • " +
                "najduži razmak: ${item.optLong("maxInferenceGapMs") / 1000.0} s. " +
                "To nije potvrda da je sat vibrirao."
        } else "Dijagnostika zastoja nije dostupna za ovu stariju sesiju."
        diagnostics.text = "Obrađeno prozora: $frames • bazni prag: ${"%.2f".format(Locale.US, threshold)}\n$aiGaps\n$freshness\n\n" +
            reliabilitySummary(item)
    }

    private fun showCharts(latest: JSONObject?, history: List<JSONObject>) {
        val zone = java.time.ZoneId.systemDefault()
        if (sectionStates[R.id.nightDetailsPanel] == true) {
        val start = latest?.optLong("start") ?: 0L
        val end = latest?.optLong("end") ?: 0L
        val hourly = latest?.optJSONObject("hourly")
        val alarms = latest?.optJSONObject("hourlyNotifications")
        val clips = clipStore.list().filter { NightTimelineData.inSession(it.recordedAt, start, end) }
        val hours = NightTimelineData.hours(start, end, zone)
        val byHour = clips.groupBy { NightTimelineData.hourOf(it.recordedAt, zone) }
        val rows = hours.map { hour ->
            val count = hourly?.optInt(hour)
            val sent = alarms?.optInt(hour)
            val audio = byHour[hour].orEmpty()
            AnalyticsRowsView.Row("$hour:00 – ${(hour.toInt() + 1).rem(24).toString().padStart(2, '0')}:00",
                count?.toDouble(), count?.let { "Hrkanja: $it" } ?: "Hrkanja: nema podataka",
                sent?.toDouble(), sent?.let { "Poslata obaveštenja: $it" } ?: "Obaveštenja: nema podataka",
                if (audio.isEmpty()) "" else "Snimci · ${audio.size}")
        }
        // Use only persisted response outcomes; a returned outcome has no exact return timestamp.
        val responseSeries = AlertResponseRecord.read(latest)?.series
        val responseRows = responseSeries.orEmpty().filter { it.postedAt in start..end }
        val responseByHour = responseRows.groupBy { NightTimelineData.hourOf(it.postedAt, zone) }
        val timelineParent = hourlyChart.parent as LinearLayout
        val responseTag = "rc17_hourly_response"
        val responseChart = timelineParent.findViewWithTag<AnalyticsRowsView>(responseTag)
            ?: AnalyticsRowsView(this).apply {
                tag = responseTag
                timelineParent.addView(this, timelineParent.indexOfChild(hourlyChart) + 1)
            }
        responseChart.render(if (responseSeries == null) emptyList() else hours.mapNotNull { hour ->
            val recorded = responseByHour[hour].orEmpty()
            if (recorded.isEmpty()) return@mapNotNull null
            val returned = recorded.count { it.outcome == AlertResponseTracker.Outcome.RETURNED }
            val quiet = recorded.count { it.outcome == AlertResponseTracker.Outcome.QUIET }
            AnalyticsRowsView.Row("$hour:00 · reakcije na alarm", returned.toDouble(),
                "Povratak hrkanja: $returned", quiet.toDouble(), "Bez povratka do 60 s: $quiet")
        })
        responseChart.visibility = if (responseRows.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        // These are intervals between detector events, not respiratory pauses.
        val gapTag = "acoustic_event_intervals_v1"
        val gapView = timelineParent.findViewWithTag<TextView>(gapTag)
            ?: TextView(this).apply {
                tag = gapTag
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
                timelineParent.addView(this, timelineParent.indexOfChild(responseChart) + 1)
            }
        gapView.visibility = if (settings.advancedMode) android.view.View.VISIBLE else android.view.View.GONE
        val offsets = latest?.takeIf { it.has("eventOffsetsV1") }?.let {
            SleepTimeline.parse(it.optString("eventOffsetsV1"), SleepTimeline.SNORE_LIMIT)
        }
        val complete = latest != null && offsets != null && latest.has("episodes") &&
            offsets.size == latest.optInt("episodes", -1) &&
            latest.has("inferenceGaps5s") && latest.optInt("inferenceGaps5s", -1) == 0 &&
            latest.has("maxInferenceGapMs") && latest.optLong("maxInferenceGapMs", -1) in 0L..5000L &&
            end > start && offsets.all { it.toLong() * 1000 <= end - start }
        val gaps = if (complete) offsets.orEmpty().zipWithNext().filter { (a,b) -> b-a in 10..120 } else emptyList()
        gapView.text = "Akustički razmaci između hrkaja\n" +
            if (!complete) "Nedovoljno ili nepotpuno evidentirani podaci. Procena nije dostupna."
            else if (offsets.orEmpty().size < 2) "Nema dovoljno detektovanih događaja za poređenje."
            else "Razmaci od 10–120 s: ${gaps.size} · najduži: ${gaps.maxOfOrNull { it.second-it.first }?.let { "$it s" } ?: "—"}\n" +
                gaps.take(20).joinToString("\n") { (a,b) ->
                    val time = java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(java.util.Date(start + b * 1000L))
                    "$time · ${b-a} s do sledeće detekcije"
                } + (if (gaps.size > 20) "\nPrikazano prvih 20." else "") +
                "\nRazmak nije trajanje tišine niti prekida disanja. Mikrofon ne potvrđuje apneju; nagli nastavak disanja nije izmeren."
        hourlyChart.render(rows) { index ->
            val audio = hours.getOrNull(index)?.let { byHour[it] }.orEmpty()
            if (audio.isNotEmpty()) showHourlyClips(audio)
        }
        hourlyDetails.text = if (latest == null) "Izaberi završenu sesiju."
            else "Hrkanja i obaveštenja prikazani su odvojeno. Dodirni dugme Snimci za taj sat. " +
                "Nula znači da nema zabeleženog događaja, ne nužno da je ceo sat analiziran. " +
                "Snimci su dostupni samo za sačuvane isečke. Reakcije su grupisane po satu početka alarma, ne po tačnom trenutku povratka; prikazane su samo zabeležene reakcije."
        }

        if (reportSegment != 1) return
        val sensitivity = latest?.optString("sensitivity").orEmpty()
        val today = java.time.LocalDate.now(zone)
        val signature = history.joinToString("|") { "${it.optLong("start")}:${it.optLong("end")}:${it.optInt("episodes")}:${it.optInt("analysedFrames")}:${it.optString("sensitivity")}:${it.optString("alertMode")}:${it.opt("smartFollowups")}:${it.optJSONObject("alertResponse")}:${it.optJSONObject("adaptiveStats")}:${it.optJSONObject("alarmPlanV1")}:${it.optJSONArray(NightFactors.FIELD)}" } +
            "|$sensitivity|$today|$trendDays"
        if (signature == lastHistorySignature) return
        lastHistorySignature = signature
        val scorePoints = history.filter { !it.optBoolean("isTest") && it.optString("sensitivity") == sensitivity }
            .filter { row ->
                val day = java.time.Instant.ofEpochMilli(row.optLong("start")).atZone(zone).toLocalDate()
                !day.isBefore(today.minusDays(trendDays.toLong() - 1)) && !day.isAfter(today)
            }.mapNotNull { row -> nightScore(row)?.let { NightCharts.TrendPoint(row.optLong("start"), it) } }
        // All nights at this sensitivity, oldest first: baseline, rolling averages and months come from these.
        val allScored = history.filter { !it.optBoolean("isTest") && it.optString("sensitivity") == sensitivity }
            .mapNotNull { row -> nightScore(row)?.let { row.optLong("start") to it } }.sortedBy { it.first }
        val baselineNights = allScored.take(3)
        val baseline = if (baselineNights.size == 3) baselineNights.map { it.second }.average().roundToInt() else null
        findViewById<ScoreTrendView>(R.id.scoreTrend).show(scorePoints, baseline)
        val newestFirst = allScored.reversed().map { it.second }
        val weekStart = today.minusDays(6)
        val baselineStarts = baselineNights.map { it.first }.toSet()
        val thisWeek = allScored.filter { (start, _) -> start !in baselineStarts &&
            !java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDate().isBefore(weekStart) }.map { it.second }
        val monthName = java.time.format.DateTimeFormatter.ofPattern("LLLL", Locale.forLanguageTag("sr-Latn-RS"))
        fun monthAverage(month: java.time.YearMonth) = allScored.filter { (start, _) ->
            java.time.YearMonth.from(java.time.Instant.ofEpochMilli(start).atZone(zone)) == month }.map { it.second }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val month = java.time.YearMonth.from(today)
        findViewById<TextView>(R.id.scoreTrendSummary).text = listOfNotNull(
            TrendSummary.headline(newestFirst.take(7), newestFirst.drop(7).take(7)),
            TrendSummary.monthLine(month.format(monthName), monthAverage(month), month.minusMonths(1).format(monthName), monthAverage(month.minusMonths(1))),
            TrendSummary.baselineChange(baselineNights.map { it.second }, thisWeek),
            "Grafikon: poslednjih $trendDays dana. Manje je bolje.").joinToString("\n")
        val factorNights = history.filter { !it.optBoolean("isTest") && it.optString("sensitivity") == sensitivity }
            .mapNotNull { row -> nightScore(row)?.let { NightFactors.Night(factorsOf(row), it) } }
        findViewById<FactorComparisonView>(R.id.factorComparison).show(NightFactors.compare(factorNights))
        val pending = TrendSummary.pendingFactors(factorNights)
        findViewById<TextView>(R.id.factorPending).apply {
            text = pending.joinToString("\n")
            visibility = if (pending.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        }
        val nightDay = { row: JSONObject ->
            java.time.Instant.ofEpochMilli(row.optLong("start")).atZone(zone).minusHours(12).toLocalDate() }
        val dayScores = history.filter { !it.optBoolean("isTest") && it.optString("sensitivity") == sensitivity }
            .mapNotNull { row -> nightScore(row)?.let { TrendCharts.DayScore(nightDay(row), it) } }
        findViewById<CalendarHeatView>(R.id.calendarHeat).show(TrendCharts.calendar(dayScores, today), today)
        findViewById<WeekdayBarsView>(R.id.weekdayBars).show(TrendCharts.weekdayAverages(dayScores))
        val periodRows = history.filter { row ->
            val day = nightDay(row)
            !row.optBoolean("isTest") && !day.isBefore(today.minusDays(trendDays.toLong())) && !day.isAfter(today)
        }
        findViewById<WatchEffectView>(R.id.watchEffect).show(
            TrendCharts.watchSummary(periodRows.map { it.optInt("episodes") }, periodRows.mapNotNull { AlertResponseRecord.read(it) }),
            periodRows.size)
        val periodMedian = TrendCharts.median(periodRows.flatMap { row ->
            AlertResponseRecord.read(row)?.series.orEmpty().mapNotNull { it.quietAfterMs?.let { ms -> kotlin.math.round(ms / 1000.0).toInt() } } })
        val responses = periodRows.mapNotNull { AlertResponseRecord.read(it) }
        val settledTotal = responses.sumOf { it.settled }
        val assessedTotal = responses.sumOf { it.assessed }
        findViewById<TextView>(R.id.watchEffectPeriod).text =
            (if (assessedTotal > 0) "Vibracija je pomogla $settledTotal od $assessedTotal puta (${settledTotal * 100 / assessedTotal}%)" +
                (periodMedian?.let { " · obično za $it s" } ?: "") + ".\n" else "") +
            "Poslednjih $trendDays dana · ${periodRows.size} noći. Povezanost u vremenu, ne dokaz uzroka."
        val shortDay = java.time.format.DateTimeFormatter.ofPattern("EEE d.", Locale.forLanguageTag("sr-Latn-RS"))
        val heatRows = history.filter { !it.optBoolean("isTest") }.sortedByDescending { it.optLong("start") }.take(14).map { row ->
            val hourly = row.optJSONObject("hourly")
            val counts = (0..23).associateWith { h -> hourly?.optInt(String.format(Locale.ROOT, "%02d", h), 0) ?: 0 }
            NightHourHeatmapView.Row(nightDay(row).format(shortDay), TrendCharts.hourLevels(counts),
                AlertResponseRecord.read(row)?.started ?: 0)
        }
        findViewById<NightHourHeatmapView>(R.id.nightHourHeatmap).show(heatRows)
        val acousticTrendTag = "acoustic_interval_trend_v1"
        val trendAnchor = findViewById<TextView>(R.id.alarmInsightsSummary)
        val acousticParent = trendAnchor.parent as LinearLayout
        val acousticTrend = acousticParent.findViewWithTag<TextView>(acousticTrendTag)
            ?: TextView(this).apply {
                tag = acousticTrendTag
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
                acousticParent.addView(this)
            }
        val acousticRows = history.filter { !it.optBoolean("isTest") && it.optString("sensitivity") == sensitivity }
            .filter { row ->
                val day = java.time.Instant.ofEpochMilli(row.optLong("start")).atZone(zone).toLocalDate()
                !day.isBefore(today.minusDays(trendDays.toLong() - 1)) && !day.isAfter(today)
            }.sortedByDescending { it.optLong("start") }
        acousticTrend.text = "Razmaci između detekcija po sesijama\n" +
            acousticRows.take(30).joinToString("\n") { row ->
                val begin = row.optLong("start")
                val duration = row.optLong("end") - begin
                val events = if (row.has("eventOffsetsV1"))
                    SleepTimeline.parse(row.optString("eventOffsetsV1"), SleepTimeline.SNORE_LIMIT) else null
                val valid = events != null && events.size >= 2 &&
                    events.size == row.optInt("episodes", -1) &&
                    row.optInt("inferenceGaps5s", -1) == 0 &&
                    row.optLong("maxInferenceGapMs", -1) in 0L..5000L &&
                    duration > 0 && events.all { it.toLong() * 1000 <= duration }
                val label = dateFormat.format(Date(begin))
                if (!valid) "$label · nedovoljno podataka"
                else {
                    val intervals = events.orEmpty().zipWithNext().map { (a,b) -> b-a }.filter { it in 10..120 }
                    "$label · ${intervals.size} razmaka · najduži: ${intervals.maxOrNull()?.let { "$it s" } ?: "—"}"
                }
            }.ifEmpty { "Nema uporedivih sesija." } +
            "\nOvo nisu prekidi disanja. Broj zavisi od trajanja sesije i detekcije; nije medicinski pokazatelj."
        val nights = history.mapNotNull { row ->
            val metrics = NightReport.metrics(row) ?: return@mapNotNull null
            HistoryTrends.Night(row.optLong("start"), row.optString("sensitivity"),
                row.optInt("episodes"), metrics.analysedHours, metrics.coverage)
        }
        val days = HistoryTrends.daily(nights, today, trendDays, zone, sensitivity)
        val format = java.time.format.DateTimeFormatter.ofPattern("dd.MM. (EEE)", Locale.forLanguageTag("sr-Latn-RS"))
        comparisonChart.render(days.reversed().map { day ->
            val r = day.trend
            AnalyticsRowsView.Row(day.date.format(format), r.eventsPerHour,
                r.eventsPerHour?.let { NightReport.decimal(it) + " hrkaja na sat  •  " +
                    NightReport.decimal(r.hours) + " h analize" } ?: "Nema uporedivog merenja")
        })
        for ((id, period) in listOf(R.id.trend7 to 7, R.id.trend30 to 30)) {
            findViewById<Button>(id).apply {
                isSelected = trendDays == period
                setBackgroundResource(if (isSelected) R.drawable.bg_primary else R.drawable.bg_secondary)
                setTextColor(getColor(if (isSelected) R.color.button_text else R.color.text_primary))
            }
        }
        val from = today.minusDays((trendDays-1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val summary = HistoryTrends.summarize(nights, from, now, sensitivity)
        val previousFrom = today.minusDays((2 * trendDays - 1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val previous = HistoryTrends.summarize(nights, previousFrom, from - 1, sensitivity)
        val rate = summary.eventsPerHour
        val prior = previous.eventsPerHour
        val delta = if (rate != null && prior != null) NightReport.decimal(rate - prior) + " hrkaja na sat u odnosu na prethodni period"
            else "Nema dovoljnog poređenja sa prethodnim periodom."
        comparisonDetails.text = "$trendDays dana · " +
            (rate?.let { NightReport.decimal(it) + " hrkaja na sat" } ?: "nema podataka") +
            "\n${summary.sessions} sesija · ${NightReport.decimal(summary.hours)} h analize\n$delta\n" +
            "Ista podešena osetljivost; ≥30 min i ≥80% pokrivenosti po sesiji. " +
            "Adaptivna detekcija može menjati rezultate. Nije medicinsko merenje."
        showAlarmInsights(history, from, now, previousFrom, sensitivity)
    }

    private fun showAlarmInsights(history: List<JSONObject>, from: Long, now: Long,
                                  previousFrom: Long, sensitivity: String) {
        val sessions = history.filter { !it.optBoolean("isTest") }.mapNotNull { row ->
            val response = AlertResponseRecord.read(row) ?: return@mapNotNull null
            AlarmInsights.Session(row.optLong("start"), row.optString("sensitivity"),
                alarmPlanLabel(row), row.opt("smartFollowups") as? Boolean, response)
        }
        val selected = AlarmInsights.select(sessions, from, now, sensitivity)
        val s = AlarmInsights.summarize(selected)
        val previous = AlarmInsights.summarize(AlarmInsights.select(sessions, previousFrom, from - 1, sensitivity))
        fun pct(value: Double?) = value?.let { NightReport.decimal(it) + "%" } ?: "—"
        fun duration(value: Double?): String = value?.let {
            val sec = kotlin.math.round(it).toLong()
            "${sec / 60} min ${sec % 60} s"
        } ?: "—"
        val timings = selected.mapNotNull { it.response.timing }.filter { it.returns > 0 }
        val shortestQuiet = timings.minOfOrNull { it.minQuietMs }?.div(1000.0)
        val longestQuiet = timings.maxOfOrNull { it.maxQuietMs }?.div(1000.0)
        val completedTiming = s.measuredReturns + s.noReturn10m
        val noReturnRate = if (completedTiming > 0) 100.0 * s.noReturn10m / completedTiming else null
        val totalSeries = s.assessed.toLong() + s.inconclusive + s.pending
        val assessedRate = if (totalSeries > 0) 100.0 * s.assessed / totalSeries else null
        val notSettled = (s.assessed - s.settled).coerceAtLeast(0)
        val difference = if (s.settledPercent != null && previous.settledPercent != null)
            NightReport.decimal(s.settledPercent!! - previous.settledPercent!!) + " procentnih poena"
            else "Nema uporedivog prethodnog perioda"
        findViewById<TextView>(R.id.alarmInsightsSummary).text =
            "$trendDays dana · ${s.sessions} sesija sa podacima\n\n" +
            "Kratkoročna reakcija (30–60 s)\n" +
            "Smirivanje: ${s.settled}/${s.assessed} procenjenih serija · bez smirivanja: $notSettled\n" +
            "Promena: $difference\n\n" +
            "Dugotrajnija tišina (do 10 min)\n" +
            "Ponovo detektovano hrkanje: ${s.measuredReturns} · bez povratka tokom 10 min: ${s.noReturn10m}/$completedTiming završenih praćenja\n" +
            "Neprocenjene serije: ${s.inconclusive + s.pending}; nepotpuna praćenja: ${s.interrupted+s.timingPending}\n\n" +
            "Preporuka: ${AlarmInsights.recommendation(selected)}\n\n" +
            "Smirivanje znači ≥10 s bez detekcije u prvih 30 s. Prosek i raspon obuhvataju samo izmerene povratke; stopa od 10 min samo završena praćenja. Vibracija sata i uzročni efekat nisu potvrđeni."
        val summaryView = findViewById<TextView>(R.id.alarmInsightsSummary)
        val summaryParent = summaryView.parent as LinearLayout
        val overviewTag = "rc10_alarm_overview"
        val overview = summaryParent.findViewWithTag<MorningOverviewView>(overviewTag)
            ?: MorningOverviewView(this).apply {
                tag = overviewTag
                summaryParent.addView(this, summaryParent.indexOfChild(summaryView))
            }
        overview.render(if (selected.isEmpty()) emptyList() else listOf(
            pct(s.settledPercent) to "Smirivanje u prvih 30 s",
            pct(s.quietPercent) to "Bez povratka do 60 s",
            pct(noReturnRate) to "Bez povratka tokom 10 min",
            duration(s.meanQuietSeconds) to "Prosek do izmerenog povratka",
            pct(assessedRate) to "Obuhvat procene alarma",
            duration(shortestQuiet) to "Najkraća izmerena tišina",
            duration(longestQuiet) to "Najduža izmerena tišina",
            completedTiming.toString() to "Završena praćenja povratka"
        ))
        val nightly = selected.groupBy {
            java.time.Instant.ofEpochMilli(it.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
        }.toSortedMap().entries.toList().takeLast(trendDays)
        val comparison = findViewById<AnalyticsRowsView>(R.id.alarmModeComparison)
        val parent = comparison.parent as LinearLayout
        val trendTag = "rc8_nightly_alarm_trend"
        val trend = parent.findViewWithTag<AnalyticsRowsView>(trendTag) ?: AnalyticsRowsView(this).apply {
            tag = trendTag
            val heading = TextView(this@MainActivity).apply {
                text = "Smirivanje po noćima · izabrani period"
                textSize = 18f
                setTextColor(getColor(R.color.text_primary))
            }
            parent.addView(heading)
            parent.addView(this)
        }
        trend.render(nightly.map { (day, sessions) ->
            val result = AlarmInsights.summarize(sessions)
            AnalyticsRowsView.Row(day.substring(8,10) + "." + day.substring(5,7) + ".", result.settledPercent,
                "${pct(result.settledPercent)} · ${result.settled}/${result.assessed} procenjenih" +
                    if (result.assessed in 1..4) " · mali uzorak" else "",
                secondaryLabel = "Tišina do izmerenog povratka: ${duration(result.meanQuietSeconds)} · ${result.measuredReturns} povrataka")
        }, primaryMax = 100.0)
        val groups = selected.groupBy { it.mode to it.smart }.entries.sortedBy { it.key.first + it.key.second }
        findViewById<AnalyticsRowsView>(R.id.alarmModeComparison).render(groups.map { (key, rows) ->
            val r = AlarmInsights.summarize(rows)
            val mode = key.first
            val smart = when(key.second) { true -> "pametni nastavak uključen"; false -> "pametni nastavak isključen"; null -> "pametni nastavak nepoznat" }
            AnalyticsRowsView.Row("$mode · $smart", r.settledPercent,
                "Smirivanje: ${pct(r.settledPercent)} (${r.settled}/${r.assessed})",
                secondaryLabel = "Prosečna tišina: ${duration(r.meanQuietSeconds)} · ${r.measuredReturns} povrataka")
        }, primaryMax = 100.0)
        val rows = history.filter { !it.optBoolean("isTest") && it.optLong("start") in from..now &&
            it.optString("sensitivity") == sensitivity }
        // Compare only recorded plans, holding the other alarm settings constant.
        val cooldownGroups = rows.mapNotNull { row ->
            val raw = row.optJSONObject("alarmPlanV1") ?: return@mapNotNull null
            val smart = row.opt("smartFollowups") as? Boolean ?: return@mapNotNull null
            val plan = runCatching { AlarmPlan(raw.optInt("steps"), raw.optInt("intervalSeconds"),
                raw.optInt("cooldownSeconds"), raw.optBoolean("progressive")) }.getOrNull() ?: return@mapNotNull null
            val response = AlertResponseRecord.read(row) ?: return@mapNotNull null
            Triple(plan, smart, response)
        }.groupBy { (plan, smart, _) -> plan.copy(cooldownSeconds = 180) to smart }
        val cooldownComparisons = cooldownGroups.values.mapNotNull { group ->
            val eligible = group.groupBy { it.first.cooldownSeconds }.mapNotNull { (seconds, samples) ->
                val assessed = samples.sumOf { it.third.assessed.toLong() }
                val started = samples.sumOf { it.third.started.toLong() }
                val settled = samples.sumOf { it.third.settled.toLong() }
                if (samples.size < 3 || assessed < 20 || started == 0L || assessed.toDouble()/started < 0.8)
                    null else seconds to (100.0 * settled / assessed)
            }.sortedByDescending { it.second }
            if (eligible.size < 2) null else eligible
        }
        val cooldownAdvice = if (cooldownComparisons.isEmpty())
            "Nema dovoljno uporedivih podataka za preporuku pauze: najmanje 3 sesije i 20 procenjenih serija po razmaku, uz ista ostala podešavanja."
        else cooldownComparisons.joinToString("\n") { ranked ->
            val best = ranked.first()
            val next = ranked[1]
            if (best.second - next.second < 10.0) "Nema jasne prednosti razmaka između alarma."
            else "Razmotri poređenje pauze od ${best.first} s tokom narednih noći (zabeleženo smirivanje ${pct(best.second)})."
        }
        summaryView.append("\n\nRazmak između alarma\n" + cooldownAdvice +
            "\nPoređenje je posmatračko; podešavanja nisu promenjena.")
        fun rateSummary(enabled: Boolean): String {
            var hours = 0.0
            var events = 0L
            var alarms = 0L
            var count = 0
            for (row in rows) {
                val adaptive = AdaptiveDecisionStats.read(row) ?: continue
                if (adaptive.enabled != enabled || (enabled && adaptive.examples < 2)) continue
                if (row.optString("detectorVersion") != "breaths_v1" || !row.has("episodes") || !row.has("alerts")) continue
                val metrics = NightReport.metrics(row) ?: continue
                if (!metrics.analysedHours.isFinite() || metrics.analysedHours <= 0.0) continue
                val e = row.optInt("episodes", -1)
                val a = row.optInt("alerts", -1)
                if (e < 0 || a < 0) continue
                hours += metrics.analysedHours
                events += e
                alarms += a
                count++
            }
            return if (hours <= 0.0) "Nema uporedivih podataka" else
                String.format(Locale.ROOT, "%.1f hrkaja na sat · %.1f vibracija na sat (%d sesija, %.1f h analize)",
                    events / hours, alarms / hours, count, hours)
        }
        val stats = rows.mapNotNull { AdaptiveDecisionStats.read(it) }
        val on = stats.filter { it.enabled }
        val off = stats.size - on.size
        val offEvaluated = stats.filterNot { it.enabled }.sumOf { it.evaluated.toLong() }
        val readyEvaluated = on.filter { it.examples >= 2 }.sumOf { it.evaluated.toLong() }
        val evaluated = on.sumOf { it.evaluated.toLong() }
        val rejected = on.sumOf { it.rejected.toLong() }
        val added = on.sumOf { it.added.toLong() }
        val changed = rejected + added
        val changeRate = if (evaluated > 0) String.format(Locale.ROOT, "%.2f%%", changed * 100.0 / evaluated) else "—"
        val adaptiveSummary = findViewById<TextView>(R.id.adaptiveInsightsSummary)
        val adaptiveParent = adaptiveSummary.parent as? LinearLayout
        if (adaptiveParent != null) {
            val adaptiveTag = "rc13_adaptive_overview"
            val adaptiveOverview = adaptiveParent.findViewWithTag<MorningOverviewView>(adaptiveTag)
                ?: MorningOverviewView(this).apply {
                    tag = adaptiveTag
                    adaptiveParent.addView(this, adaptiveParent.indexOfChild(adaptiveSummary))
                }
            adaptiveOverview.render(if (stats.isEmpty()) emptyList() else listOf(
                changeRate to "Promenjene AI odluke",
                rejected.toString() to "Odbačene pozitivne odluke",
                added.toString() to "Dodatne pozitivne odluke",
                "${on.count { it.examples >= 2 }}/${on.size}" to "Sesije sa najmanje 2 primera"
            ))
        }
        adaptiveSummary.text =
            if (stats.isEmpty()) "Podaci o promenama odluka dostupni su od v0.10.4, nakon nove noćne sesije."
            else "Sesije: ${on.size} sa adaptacijom, $off bez adaptacije; ${rows.size - stats.size} bez merenja.\n" +
                "Analizirano AI prozora sa adaptacijom: $evaluated\n" +
                "Bez adaptacije: $offEvaluated AI prozora\n" +
                "Sa najmanje 2 primera: $readyEvaluated AI prozora\n" +
                "Promenjene odluke: $changed / $evaluated ($changeRate)\n" +
                "Bazne pozitivne odluke promenjene u negativne: $rejected\n" +
                "Bazne negativne odluke promenjene u pozitivne: $added\n" +
                "Sesije sa aktivnim profilom (najmanje 2 primera): ${on.count { it.examples >= 2 }} / ${on.size}\n" +
                "Najviše korišćenih ocenjenih primera: ${on.maxOfOrNull { it.examples } ?: 0}\n" +
                "Sa profilom: ${rateSummary(true)}\nBez adaptacije: ${rateSummary(false)}\n" +
                "Poređenje je opisno, ne dokazuje efekat personalizacije. Ovo su promene odluke AI prozora, ne potvrđene greške ili sprečeni alarmi."
    }

    private fun showHourlyClips(clips: List<SnoreClip>) {
        if (MonitorService.isActive || fullBackupBusy) {
            toast("Zaustavi praćenje ili backup pre preslušavanja."); return
        }
        val format = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
        AlertDialog.Builder(this).setTitle("Snimci iz izabranog sata")
            .setItems(clips.map { format.format(Date(it.recordedAt)) + " • " +
                (it.durationMs / 1000) + " s • " + it.label.display }.toTypedArray()) { _, index ->
                chooseClipAction(clips[index])
            }.setNegativeButton("Zatvori", null).show()
    }

    private fun clearSleep() {
        sleepGeneration++
        sleepChoiceDialog?.dismiss(); sleepChoiceDialog = null
        findViewById<SleepTimelineView>(R.id.sleepTimeline)?.show(null)
        findViewById<LinearLayout>(R.id.sleepInsightsPanel)?.visibility = android.view.View.GONE
        findViewById<AnalyticsRowsView>(R.id.sleepPhaseRows)?.render(emptyList())
        findViewById<AnalyticsRowsView>(R.id.sleepResponseRows)?.render(emptyList())
        findViewById<TextView>(R.id.sleepDetails)?.text =
            "Učitaj san za izabranu završenu noć. Faze zavise od izvora. Podaci se ne čuvaju."
    }

    private fun readSleep() {
        if (Build.VERSION.SDK_INT < 34) {
            toast("Integracija zahteva Android 14 ili noviji."); return
        }
        val rows = records()
        val item = rows.firstOrNull { it.optLong("start") == selectedNightStart && it.optLong("end") == selectedNightEnd }
            ?: rows.firstOrNull()
        if (item == null) { toast("Prvo je potrebna završena sesija."); return }
        if (checkSelfPermission("android.permission.health.READ_SLEEP") != PackageManager.PERMISSION_GRANTED) {
            AlertDialog.Builder(this).setTitle("Dozvola za čitanje sna")
                .setMessage("SnoreGuard će samo na zahtev čitati sesije i faze sna iz Health Connect. Podaci ostaju na telefonu i ne ulaze u backup. Dozvolu možeš opozvati.")
                .setNegativeButton("Otkaži", null)
                .setPositiveButton("Dozvoli") { _, _ ->
                    requestPermissions(arrayOf("android.permission.health.READ_SLEEP"), REQUEST_SLEEP)
                }.show()
            return
        }
        clearSleep()
        val generation = sleepGeneration
        val start = item.optLong("start")
        val end = item.optLong("end")
        if (start <= 0 || end <= start) { toast("Vreme sesije nije dostupno."); return }
        val details = findViewById<TextView>(R.id.sleepDetails)
        details.text = "Čitam Health Connect…"
        HuaweiSleepReader.read(this, start, end) { nights, error ->
            if (isDestroyed || isFinishing || generation != sleepGeneration || currentTab != 1 ||
                checkSelfPermission("android.permission.health.READ_SLEEP") != PackageManager.PERMISSION_GRANTED) return@read
            if (nights.isNullOrEmpty()) {
                details.text = error ?: "Nema preklapajućeg sna. Sinhronizuj sat u aplikaciji ${settings.watch.companionApp}, proveri deljenje sna i izvore u Health Connect. Stariji podaci mogu biti nedostupni."
                return@read
            }
            if (nights.size == 1) renderSleep(item, nights.first())
            else {
                val options = nights.take(30)
                sleepChoiceDialog = AlertDialog.Builder(this).setTitle("Izaberi zapis sna i izvor")
                    .setItems(options.map { it.source + " • " + dateFormat.format(Date(it.start)) +
                        "–" + dateFormat.format(Date(it.end)) }.toTypedArray()) { _, which ->
                        if (generation == sleepGeneration) renderSleep(item, options[which])
                    }.setNegativeButton("Otkaži") { _, _ -> details.text = "Nije izabran zapis sna." }.show()
            }
        }
    }

    private fun renderSleep(item: JSONObject, night: SleepTimeline.Night) {
        val start = item.optLong("start")
        val end = item.optLong("end")
        fun offsets(key: String, limit: Int): List<Long>? {
            if (!item.has(key)) return null
            return SleepTimeline.parse(item.optString(key),limit)?.map { start + it*1000L }
                ?.filter { it in start..end }
        }
        val events = offsets("eventOffsetsV1", SleepTimeline.SNORE_LIMIT)
        val notifications = offsets("notificationOffsetsV1", SleepTimeline.ALERT_LIMIT)
        val response = AlertResponseRecord.read(item)
        val eventsTotal = if (item.has("episodes")) item.optInt("episodes") else null
        val notificationsTotal = if (item.has("notifications")) item.optInt("notifications") else null
        val insights = SleepInsights.calculate(start,end,night,
            SleepInsights.Markers(events,eventsTotal),
            SleepInsights.Markers(notifications,notificationsTotal),response)
        val text = StringBuilder("Izvor: ").append(night.source)
            .append("\nZapis: ").append(dateFormat.format(Date(night.start))).append(" – ").append(dateFormat.format(Date(night.end)))
            .append("\nPreklapanje sa praćenjem: ").append(NightReport.decimal(insights.overlapMs/60000.0)).append(" min")
            .append("\nPoznata faza / stanje: ").append(NightReport.decimal(insights.knownPhaseMs/60000.0)).append(" min")
        if (night.stages.isEmpty()) text.append("\nIzvor nije prosledio faze sna.")
        if (insights.stageConflict) text.append("\nFaze izvora se preklapaju ili su neispravne; ne pripisujem događaje fazama.")
        text.append("\nFaze su procena izvora. Obaveštenje nije potvrda vibracije ili buđenja.")
        findViewById<TextView>(R.id.sleepDetails).text = text.toString()
        findViewById<SleepTimelineView>(R.id.sleepTimeline).show(night,start,end,events.orEmpty(),notifications.orEmpty())
        val panel = findViewById<LinearLayout>(R.id.sleepInsightsPanel)
        panel.visibility = android.view.View.VISIBLE
        fun markersLabel(count: Int?, complete: Boolean) = when {
            count == null -> "nema oznaka"
            complete -> count.toString()
            else -> "$count (nepotpuno)"
        }
        findViewById<TextView>(R.id.sleepInsightsSummary).text =
            "Hrkanje: ${events?.size ?: "—"}/${eventsTotal ?: "—"} oznaka · Obaveštenja: ${notifications?.size ?: "—"}/${notificationsTotal ?: "—"}\n" +
            "Van zajedničkog intervala ili na njegovoj granici: ${insights.outsideEvents ?: "—"} hrkanja / ${insights.outsideNotifications ?: "—"} obav.\n" +
            "Trajanje je preklapanje u satnom vremenu, ne stvarna pokrivenost mikrofona po fazi."
        findViewById<AnalyticsRowsView>(R.id.sleepPhaseRows).render(insights.phases.map { phase ->
            AnalyticsRowsView.Row(
                phase.kind.label + " · " + NightReport.decimal(phase.durationMs/60000.0) + " min",
                phase.snoreMarkers?.toDouble(),"Oznake hrkanja: " + markersLabel(phase.snoreMarkers,insights.eventsComplete),
                phase.notificationMarkers?.toDouble(),"Oznake obaveštenja: " + markersLabel(phase.notificationMarkers,insights.notificationsComplete))
        })
        findViewById<TextView>(R.id.sleepResponseSummary).text = if (response?.series == null)
            "Nema vremenskih oznaka reakcija. Dostupno za nove sesije od v0.12.0."
        else "Zabeležene reakcije: ${response.series.size}/${response.started} serija. Van intervala: ${insights.outsideSeries ?: "—"}." +
            (if (!insights.seriesComplete) " Nepotpuni podaci; procenti se odnose samo na zabeležene serije." else "") +
            "\nFaza pri prvom obaveštenju, ne nužno tokom svih 60 s procene."
        findViewById<AnalyticsRowsView>(R.id.sleepResponseRows).render(
            insights.phases.filter { it.responseSeries > 0 }.map { phase ->
                val percent = phase.settledPercent
                AnalyticsRowsView.Row(phase.kind.label,percent?.div(100),
                    (percent?.let { NightReport.decimal(it) + "% · " } ?: "Nema procene · ") +
                        "${phase.settled}/${phase.assessed} smirivanja; ${phase.inconclusive} neprocenjenih" +
                        if (phase.assessed in 1..4) " · mali uzorak" else "")
            })
    }

    private fun showAdvancedAnalytics(item: JSONObject?, active: Boolean) {
        val result = item?.let { NightReport.metrics(it, if (active) System.currentTimeMillis() else it.optLong("end")) }
        val reviews = NightAnalytics.reviews(clipStore.list().filter { clip -> item != null &&
            NightTimelineData.inSession(clip.recordedAt, item.optLong("start"), item.optLong("end")) }.map { it.label })
        findViewById<StatsDashboardView>(R.id.statsDashboard).render(
            item?.optInt("episodes"), result, AlertResponseRecord.read(item), reviews)
        findViewById<Button>(R.id.doctorPdfButton).isEnabled =
            !MonitorService.isActive && !fullBackupBusy && records().isNotEmpty()
    }

    private fun createDocument(mime: String, title: String, requestCode: Int) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_TITLE, title)
        }
        startActivityForResult(intent, requestCode)
    }

    /**
     * Runs ZIP archiving off the UI thread. Prevents starting recording while
     * files and history are being moved, and handles failure visibly.
     */
    private fun runFullBackupTask(statusMessage: String, work: () -> String) {
        if (fullBackupBusy || audioAnalysisBusy || manualBurst.isRunning || MonitorService.isActive) {
            toast("Zaustavi praćenje, test ili sačekaj završetak prethodne operacije.")
            return
        }
        stopPlayback()
        fullBackupBusy = true
        fullBackupStatus.text = statusMessage
        refresh()
        Thread({
            val result = try {
                if (MonitorService.isActive) {
                    "✗ Praćenje je aktivno. Prekini ga pre rezervne kopije."
                } else work()
            } catch (error: Exception) {
                "✗ Potpuna kopija nije uspela: " +
                    (error.message ?: error.javaClass.simpleName)
            }
            runOnUiThread {
                fullBackupBusy = false
                if (!isDestroyed && !isFinishing) {
                    fullBackupStatus.text = result
                    settings = Settings(this)
                    updateWindowButtons()
                    setupProfileControls()
                    findViewById<Switch>(R.id.phoneVibrationSwitch).isChecked =
                        settings.phoneVibration
                    findViewById<Switch>(R.id.smartFollowupsSwitch).isChecked = settings.smartFollowups
                    lastClipSignature = ""
                    refresh()
                }
            }
        }, "SnoreGuardFullBackup").start()
    }

    @Deprecated("Uses platform SAF callbacks to support Android 8 without AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            when (requestCode) {
                REQUEST_DOCTOR_PDF -> {
                    check(!MonitorService.isActive && !fullBackupBusy) { "Zaustavi praćenje." }
                    val saved = store.history()
                    val nights = (0 until minOf(7, saved.length())).mapNotNull { saved.optJSONObject(it) }
                    val target = contentResolver.openOutputStream(uri, "w")
                        ?: throw IllegalStateException("Ne mogu da otvorim PDF odredište.")
                    target.use { NightReport.write(it, nights, clipStore.list()) }
                    exportStatus.text = "✓ PDF izveštaj je sačuvan."
                    toast("PDF izveštaj je sačuvan.")
                }
                REQUEST_FULL_EXPORT -> {
                    val archive = FullBackupArchive(applicationContext)
                    runFullBackupTask("Pravim kompletnu ZIP rezervnu kopiju…") {
                        val (nights, audio) = archive.exportTo(uri)
                        "✓ ZIP sačuvan: $nights završenih noći i $audio WAV snimaka. " +
                            "Sačuvaj datoteku na bezbednom mestu."
                    }
                }
                REQUEST_FULL_IMPORT -> {
                    if (MonitorService.isActive || fullBackupBusy) {
                        toast("Zaustavi praćenje pre importa.")
                        return
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Import kompletne ZIP kopije?")
                        .setMessage("ZIP može da sadrži osetljive WAV snimke i beleške. " +
                            "Aplikacija će proveriti integritet i spojiti istoriju i " +
                            "snimke. Postojeći WAV snimci se ne prepisuju. " +
                            "Moguće je uvesti samo onoliko novih snimaka koliko ima " +
                            "slobodnih mesta do ograničenja od 40. " +
                            "Podešavanja iz kopije će biti vraćena.")
                        .setNegativeButton("Otkaži", null)
                        .setPositiveButton("Proveri i importuj") { _, _ ->
                            val archive = FullBackupArchive(applicationContext)
                            runFullBackupTask("Proveravam ZIP, SHA-256 i WAV snimke…") {
                                val r = archive.restoreFrom(uri)
                                "✓ Import završen: ${r.nightsImported} novih noći, " +
                                    "${r.clipsImported} WAV snimaka. " +
                                    "Postojećih snimaka: ${r.clipsAlreadyPresent}, " +
                                    "preskočeno zbog ograničenja: ${r.clipsSkippedAtCapacity}."
                            }
                        }.show()
                }
                REQUEST_EXPORT_CSV, REQUEST_BACKUP, REQUEST_EXPORT_CLIP_REVIEWS -> {
                    val content = when (requestCode) {
                        REQUEST_EXPORT_CSV -> store.exportCsv()
                        REQUEST_EXPORT_CLIP_REVIEWS -> clipStore.exportReviewsCsv()
                        else -> store.exportBackup()
                    }
                    val target = contentResolver.openOutputStream(uri, "w")
                        ?: throw IllegalStateException("Ne mogu da otvorim odredište.")
                    target.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    if (requestCode == REQUEST_EXPORT_CLIP_REVIEWS) {
                        findViewById<TextView>(R.id.clipReviewStatus).text =
                            "✓ Ocene snimaka i beleške su sačuvane kao CSV. WAV se izvozi posebno."
                    } else {
                        exportStatus.text = if (requestCode == REQUEST_EXPORT_CSV) {
                            "✓ CSV statistika je sačuvana u izabranom folderu."
                        } else {
                            "✓ Export završen: ${store.history().length()} završenih noći sa podešavanjima. Sačuvaj JSON fajl."
                        }
                    }
                }
                REQUEST_RESTORE -> {
                    if (MonitorService.isActive) {
                        toast("Zaustavi praćenje pre vraćanja podataka.")
                        return
                    }
                    val source = contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Ne mogu da pročitam fajl.")
                    val content = SessionIntegrity.readBackup(source)
                    AlertDialog.Builder(this)
                        .setTitle("Import statistike?")
                        .setMessage("JSON fajl će dodati nedostajuće završene noći u istoriju. " +
                            "Postojeće sesije se ne dupliraju; čuva se najnovijih 365. " +
                            "Vratiće se i podešavanja alarma i vremena praćenja. " +
                            "WAV zvučni snimci nisu deo ovog importa.")
                        .setNegativeButton("Otkaži", null)
                        .setPositiveButton("Importuj") { _, _ ->
                            try {
                                check(!MonitorService.isActive && !fullBackupBusy && !audioAnalysisBusy && !manualBurst.isRunning) { "Zaustavi praćenje i obradu pre importa." }
                                val imported = store.importBackup(content)
                                exportStatus.text = "✓ Import završen: $imported novih noći; " +
                                    "ukupno ${store.history().length()} sačuvanih."
                                settings = Settings(this)
                                setupProfileControls()
                                updateWindowButtons()
                                findViewById<Switch>(R.id.smartFollowupsSwitch).isChecked = settings.smartFollowups
                                findViewById<Switch>(R.id.phoneVibrationSwitch).isChecked =
                                    settings.phoneVibration
                                refresh()
                            } catch (error: Exception) {
                                exportStatus.text = "✗ Uvoz nije uspeo: ${error.message}"
                            }
                        }
                        .show()
                }
            }
        } catch (error: Exception) {
            exportStatus.text = "✗ Operacija nije uspela: ${error.message}"
        }
    }

    private fun setupRecordingAndTimeControls() {
        val startButton = findViewById<Button>(R.id.setStartTimeButton)
        val endButton = findViewById<Button>(R.id.setEndTimeButton)
        startButton.setOnClickListener { chooseTime(true) }
        endButton.setOnClickListener { chooseTime(false) }
        val toggle = findViewById<Switch>(R.id.saveClipsSwitch)
        toggle.isChecked = settings.saveSnoreClips
        toggle.setOnCheckedChangeListener { _, enabled ->
            if (enabled && !settings.saveSnoreClips) {
                AlertDialog.Builder(this)
                    .setTitle("Uključi snimanje hrkanja?")
                    .setMessage("SnoreGuard će lokalno sačuvati kratke WAV isečke " +
                        "kada AI potvrdi ponovljeno hrkanje (do 10 po sesiji, " +
                        "40 ukupno). Snimci mogu sadržati razgovore ili druge osobe " +
                        "u sobi. Ne šalju se automatski nikome. " +
                        "Uključuj snimanje samo uz saglasnost prisutnih.")
                    .setNegativeButton("Ne") { _, _ -> toggle.isChecked = false }
                    .setPositiveButton("Uključi") { _, _ ->
                        settings.saveSnoreClips = true
                        updateRecordingDescription()
                    }.show()
            } else if (!enabled) {
                settings.saveSnoreClips = false
                updateRecordingDescription()
            }
        }
        updateWindowButtons()
        updateRecordingDescription()
    }

    private fun chooseTime(start: Boolean) {
        val original = if (start) settings.windowStartMinutes else settings.windowEndMinutes
        TimePickerDialog(this, { _, hour, minute ->
            if (start) settings.windowStartMinutes = hour * 60 + minute
            else settings.windowEndMinutes = hour * 60 + minute
            updateWindowButtons()
        }, original / 60, original % 60, true).show()
    }

    private fun updateWindowButtons() {
        findViewById<Button>(R.id.setStartTimeButton).text =
            "Početak: " + Settings.timeLabel(settings.windowStartMinutes)
        findViewById<Button>(R.id.setEndTimeButton).text =
            "Kraj: " + Settings.timeLabel(settings.windowEndMinutes)
        findViewById<TextView>(R.id.windowDescription).text =
            "Praćenje se pokreće ručno i automatski staje na kraju intervala. " +
                "Ako su vremena ista, interval traje 24 h. " +
                "Promene tokom rada važe narednim pokretanjem."
    }

    private fun updateRecordingDescription() {
        recordingDescription.text = if (settings.saveSnoreClips) {
            "✓ Snimanje potvrđenih epizoda uključeno, nezavisno od alarma. Od sledeće noćne sesije. Do 40 snimaka, najmanje 1 min razmaka. Najstariji se zamenjuju. Test hrkanja ne čuva snimke."
        } else "Čuvanje zvuka je isključeno. Raniji snimci ostaju do brisanja."
    }

    private fun stopPlayback() {
        val old = clipPlayer
        clipPlayer = null
        old?.close()
    }

    private fun showSavedClips() {
        val clips = clipStore.list()
        clipCountText.text = if (clips.isEmpty()) {
            if (settings.saveSnoreClips) {
                "Nema sačuvanih snimaka. Čuvanje je uključeno za sledeću sesiju. " +
                    "Test hrkanja ne čuva zvuk. Ako je noćno praćenje završeno, proveri dijagnostiku ispod."
            } else {
                "Nema snimaka. Čuvanje zvuka je isključeno. Uključi ga u Podešavanjima pre početka nove sesije."
            }
        } else {
            "Sačuvano: ${clips.size} WAV snimaka. " +
                "Preslušavanje i ocenjivanje su opcioni."
        }
        if (settings.advancedMode) clipCountText.append("\n\nDijagnostika čuvanja (kumulativno, ne samo poslednja noć):\n" + clipStore.captureDiagnostics())
        val signature = settings.adaptiveDetection.toString() + "|" + settings.advancedMode + "|" + clipFilter + "|" + clips.joinToString("|") { it.filename + ":" + it.label.name + ":" + it.note + ":" + it.falseSource.name }
        if (signature == lastClipSignature) return
        lastClipSignature = signature
        clipList.removeAllViews()
        val positives = clips.count { it.label == ClipLabel.SNORE }
        val negatives = clips.count { it.label == ClipLabel.FALSE_ALARM }
        clipList.addView(TextView(this).apply {
            text = "Preslušaj šta je SnoreGuard čuo. Ocena je opciona i pomaže da detekcija bude tačnija."
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
        })
        // Learning from reviews is an expert tool; simple mode only lists recordings.
        if (settings.advancedMode) {
            clipList.addView(TextView(this).apply {
                text = "Personal AI · eksperimentalna personalizacija\n" +
                    "Status: ${if (settings.adaptiveDetection) "Uključeno" else "Isključeno"}\n" +
                    "Ocenjeno: ${positives + negatives} / ${clips.size} • Neocenjeno: ${clips.size - positives - negatives}\n" +
                    "Hrkanje: $positives • Lažni alarmi: $negatives\n" +
                    "Kandidati za učenje: najviše ${minOf(12, positives) + minOf(12, negatives)} (pre provere kvaliteta i duplikata).\n" +
                    "Potrebna su najmanje 2 slična ocenjena snimka; sličan snimak sa suprotnom ocenom sprečava izmenu. Izmene važe od sledećeg pokretanja."
                setTextColor(getColor(R.color.text_primary))
            })
            clipList.addView(Button(this).apply {
                isAllCaps = false
                text = if (settings.adaptiveDetection) "Isključi adaptivnu detekciju" else "Uključi adaptivnu detekciju"
                setOnClickListener {
                    settings.adaptiveDetection = !settings.adaptiveDetection
                    lastClipSignature = ""
                    showSavedClips()
                }
            })
            clipList.addView(Button(this).apply {
                isAllCaps = false
                text = "Proveri Personal AI"
                setTextColor(getColor(R.color.button_text))
                setBackgroundResource(R.drawable.bg_primary)
                setOnClickListener { evaluatePersonalAi() }
            })
            clipList.addView(Button(this).apply {
                isAllCaps = false
                text = "Resetuj naučene ocene"
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle("Reset ocena")
                        .setMessage("Sve ocene postaju neocenjene. WAV snimci i beleške ostaju. Promena važi od sledećeg pokretanja.")
                        .setNegativeButton("Otkaži", null)
                        .setPositiveButton("Resetuj") { _, _ ->
                            if (clipStore.clearReviews()) { lastClipSignature = ""; showSavedClips() }
                            else toast("Reset nije uspeo.")
                        }.show()
                }
            })
        }
        val sources = clips.filter { it.label == ClipLabel.FALSE_ALARM }.groupingBy { it.falseSource }.eachCount()
        if (sources.isNotEmpty()) clipList.addView(TextView(this).apply {
            text = "Uzroci lažnih alarma (tvoje ocene)\n" +
                sources.entries.sortedByDescending { it.value }.joinToString("\n") { "${it.key.display}: ${it.value}" }
            setTextColor(getColor(R.color.text_primary))
        })
        val format = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("sr-RS"))
        val filtered = clips.filter { clip ->
            when (clipFilter) {
                "unreviewed" -> clip.label == ClipLabel.UNREVIEWED
                "snore" -> clip.label == ClipLabel.SNORE
                "false" -> clip.label == ClipLabel.FALSE_ALARM
                "uncertain" -> clip.label == ClipLabel.UNCERTAIN
                else -> true
            }
        }
        if (filtered.isEmpty()) clipList.addView(TextView(this).apply {
            text = "Nema snimaka za izabrani filter."
            setTextColor(getColor(R.color.text_secondary))
        })
        for (clip in filtered.take(40)) {
            val dp = (resources.displayMetrics.density * 12).toInt()
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp,dp,dp,dp)
                setBackgroundResource(R.drawable.bg_card)
            }
            clipList.addView(tile,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp })
            tile.addView(TextView(this).apply {
                text = format.format(Date(clip.recordedAt))
                textSize=16f; setTypeface(typeface,android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.text_primary))
            })
            tile.addView(TextView(this).apply {
                text = "${clip.durationMs/1000} s · ${clip.label.display}" +
                    (if (clip.label == ClipLabel.FALSE_ALARM) " · " + clip.falseSource.display else "") +
                    (if (clip.note.isBlank()) "" else "\n" + clip.note)
                textSize=13f
                setTextColor(getColor(R.color.text_secondary))
            })
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            tile.addView(actions,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp/2 })
            fun action(title: String, primary: Boolean, click: () -> Unit) {
                val b = Button(this).apply {
                    text=title; isAllCaps=false; textSize=13f; minWidth=0; minimumWidth=0
                    setTextColor(getColor(if (primary) R.color.button_text else R.color.text_primary))
                    setBackgroundResource(if (primary) R.drawable.bg_primary else R.drawable.bg_secondary)
                    setOnClickListener { click() }
                }
                actions.addView(b,LinearLayout.LayoutParams(0,-2,1f).apply { if (!primary) marginStart=dp/2 })
            }
            action("Pusti",true) { playClip(clip) }
            action("Opcije",false) { chooseClipAction(clip) }
        }
    }

    private fun editClipLabel(clip: SnoreClip) {
        val labels = ClipLabel.values()
        var selected = clip.label.ordinal
        AlertDialog.Builder(this)
            .setTitle("Ocenjivanje snimka")
            .setSingleChoiceItems(labels.map { it.display }.toTypedArray(), selected) { _, which ->
                selected = which
            }
            .setNegativeButton("Otkaži", null)
            .setPositiveButton("Sačuvaj") { _, _ ->
                if (labels[selected] == ClipLabel.FALSE_ALARM) {
                    editFalseSource(clip)
                } else if (clipStore.setReview(clip.filename, labels[selected], clip.note)) {
                    lastClipSignature = ""
                    showSavedClips()
                    toast("Ocena sačuvana. Detekcija se prilagođava od sledeće sesije.")
                } else toast("Ocena nije sačuvana.")
            }.show()
    }

    private fun editFalseSource(clip: SnoreClip) {
        val sources = FalseAlarmSource.values()
        var index = clip.falseSource.ordinal
        AlertDialog.Builder(this).setTitle("Šta se čuje umesto hrkanja?")
            .setSingleChoiceItems(sources.map { it.display }.toTypedArray(),index) { _, which -> index=which }
            .setNegativeButton("Otkaži",null)
            .setPositiveButton("Sačuvaj") { _,_ ->
                if (clipStore.setReview(clip.filename,ClipLabel.FALSE_ALARM,clip.note,sources[index])) {
                    lastClipSignature = ""
                    showSavedClips()
                    toast("Ocena sačuvana. Važi od sledećeg praćenja.")
                } else toast("Ocena nije sačuvana.")
            }.show()
    }

    private fun cancelAudioAnalysis() {
        audioAnalysisGeneration++
        audioAnalysisDialog?.dismiss()
        audioAnalysisDialog = null
    }

    private fun evaluatePersonalAi() {
        if (MonitorService.isActive || fullBackupBusy || audioAnalysisBusy || manualBurst.isRunning) {
            toast("Zaustavi praćenje, test ili sačekaj prethodnu obradu."); return
        }
        stopPlayback()
        cancelAudioAnalysis()
        val generation = audioAnalysisGeneration
        val threshold = settings.sensitivity.modelThreshold
        val dialog = AlertDialog.Builder(this).setTitle("Provera Personal AI")
            .setMessage("Lokalno proveravam ocenjene snimke. Odvajam cele noći od učenja…")
            .setNegativeButton("Otkaži",null).create()
        audioAnalysisDialog=dialog
        dialog.setOnDismissListener {
            if (audioAnalysisGeneration == generation) audioAnalysisGeneration++
            if (audioAnalysisDialog === dialog) audioAnalysisDialog=null
        }
        dialog.show()
        audioAnalysisBusy=true
        Thread({
            val result=runCatching {
                YamnetSnoreDetector(applicationContext).use { model ->
                    val data=ReviewedClipProfile.collect(clipStore,model::classifyScores) {
                        generation == audioAnalysisGeneration && !MonitorService.isActive
                    }
                    check(generation == audioAnalysisGeneration)
                    data to PersonalAiEvaluation.evaluate(data.samples,threshold)
                }
            }
            handler.post {
                audioAnalysisBusy=false
                if (generation != audioAnalysisGeneration || isFinishing || isDestroyed || MonitorService.isActive) {
                    if (audioAnalysisDialog === dialog) dialog.dismiss()
                    return@post
                }
                dialog.dismiss()
                result.onSuccess { (data,score) -> showPersonalAi(data,score) }
                    .onFailure { toast("Provera nije uspela: " + (it.message ?: "greška")) }
            }
        },"SnoreGuardPersonalAi").start()
    }

    private fun showPersonalAi(data: ReviewedClipProfile.Dataset,r: PersonalAiEvaluation.Result) {
        val panel=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            val pad=(16*resources.displayMetrics.density).toInt()
            setPadding(pad,pad,pad,pad)
        }
        fun line(value: String) {
            panel.addView(TextView(this).apply {
                text=value; textSize=14f; setTextColor(getColor(R.color.text_primary))
                setPadding(0,0,0,(8*resources.displayMetrics.density).toInt())
            })
        }
        fun percent(v: Double?)=v?.let { NightReport.decimal(it)+"%" } ?: "—"
        line("Izabrano: ${data.selected} · upotrebljivo: ${data.samples.size}\n" +
            "Duplikati: ${data.duplicates} · nečitljivi ili bez upotrebljivog skora: ${data.unreadable}")
        line("Provereno: ${r.baseline.total} snimaka iz ${r.evaluatedNights}/${r.totalNights} noći · izostavljeno: ${r.excluded}.")
        if (r.baseline.total == 0) {
            line("Još nema dovoljno raznovrsnih ocena. Za svaku testiranu noć potrebna su najmanje 2 hrkanja i 2 lažna alarma iz drugih noći.")
        } else {
            panel.addView(MorningOverviewView(this).apply {
                render(listOf(percent(r.baseline.accuracy) to "Osnovni AI",
                    percent(r.personalized.accuracy) to "Personal AI",
                    r.corrected.toString() to "Ispravljene greške",
                    r.worsened.toString() to "Nove greške"))
            })
            line("\nLažno pozitivni: ${r.baseline.fp} → ${r.personalized.fp}\n" +
                "Propuštena potvrđena hrkanja: ${r.baseline.fn} → ${r.personalized.fn}\n" +
                "Prepoznata potvrđena: ${percent(r.baseline.sensitivity)} → ${percent(r.personalized.sensitivity)}\n" +
                "Ispravno odbačeni lažni: ${percent(r.baseline.specificity)} → ${percent(r.personalized.specificity)}")
            line(when {
                r.worsened > 0 -> "Oprez: personalizacija je napravila nove greške na ovim snimcima."
                r.corrected > 0 -> "Na ovom uzorku je ispravila greške bez novih grešaka."
                else -> "Na ovom uzorku nema promene."
            })
            if (r.baseline.total < 20 || r.evaluatedNights < 3) line("Mali uzorak: rezultat nije dovoljan za pouzdan zaključak.")
        }
        line("Provera koristi jedan reprezentativni pre-alarmni AI prozor po snimku, a ne ceo tok noći. Noći su grupisane po lokalnom podnevu; ocene su tvoje, a ne medicinska potvrda. Ne meri koliko je stvarnih alarma sprečeno. Podešavanja se ne menjaju automatski.")
        val scroll=android.widget.ScrollView(this).apply { addView(panel) }
        audioAnalysisDialog=AlertDialog.Builder(this).setTitle("Personal AI · rezultat")
            .setView(scroll).setNegativeButton("Zatvori",null).create()
        audioAnalysisDialog?.show()
    }

    private fun analyseClip(clip: SnoreClip) {
        if (MonitorService.isActive || fullBackupBusy || audioAnalysisBusy || manualBurst.isRunning) {
            toast("Zaustavi praćenje, test ili sačekaj završetak prethodne obrade."); return
        }
        val file = clipStore.fileFor(clip.filename) ?: run { toast("Snimak nije dostupan."); return }
        stopPlayback()
        cancelAudioAnalysis()
        val generation = audioAnalysisGeneration
        val threshold = settings.sensitivity.modelThreshold
        val dialog = AlertDialog.Builder(this).setTitle("Lokalna AI analiza")
            .setMessage("Analiziram sačuvani WAV snimak…")
            .setNegativeButton("Otkaži",null).create()
        audioAnalysisDialog = dialog
        dialog.setOnDismissListener {
            if (audioAnalysisGeneration == generation) audioAnalysisGeneration++
            if (audioAnalysisDialog === dialog) audioAnalysisDialog = null
        }
        dialog.show()
        audioAnalysisBusy = true
        Thread({
            val result = runCatching {
                check(generation == audioAnalysisGeneration)
                val samples = ClipAudioAnalysis.readWav(file)
                YamnetSnoreDetector(applicationContext).use { model ->
                    ClipAudioAnalysis.analyse(samples,threshold,model::classifyScores) {
                        generation == audioAnalysisGeneration && !MonitorService.isActive
                    }
                }
            }
            handler.post {
                audioAnalysisBusy = false
                if (generation != audioAnalysisGeneration || isFinishing || isDestroyed || MonitorService.isActive) {
                    if (audioAnalysisDialog === dialog) dialog.dismiss()
                    return@post
                }
                dialog.dismiss()
                result.onSuccess { showAudioAnalysis(clip,it) }
                    .onFailure { toast("Analiza nije uspela: " + (it.message ?: "greška")) }
            }
        },"SnoreGuardClipAnalysis").start()
    }

    private fun showAudioAnalysis(clip: SnoreClip, result: ClipAudioAnalysis.Result) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding,padding,padding,padding)
        }
        fun label(value: String) {
            panel.addView(TextView(this).apply { text=value; textSize=14f; setTextColor(getColor(R.color.text_primary)) })
        }
        fun db(value: Double?) = value?.let { NightReport.decimal(it) + " dBFS" } ?: "Tišina"
        label("Trajanje: ${NightReport.decimal(result.durationMs/1000.0)} s\nProsečan nivo signala (RMS): ${db(result.rmsDbfs)}\nVršni nivo: ${db(result.peakDbfs)}")
        label("\nNajviši skorovi AI klasa (nisu procenti verovatnoće)")
        panel.addView(AnalyticsRowsView(this).apply {
            render(ClipAudioAnalysis.Sound.values().mapIndexed { i,sound ->
                AnalyticsRowsView.Row(sound.display,result.peaks[i].toDouble(),
                    "Maks. skor: " + String.format(Locale.ROOT,"%.3f",result.peaks[i]))
            })
        })
        label("\nHrkanje iznad baznog praga ${result.threshold}: ${result.positiveWindows}/${result.frames.size} preklapajućih prozora. Nije trajanje hrkanja u sekundama.")
        label("\nVremenska analiza: skor hrkanja po početku prozora (0,975 s; korak 0,5 s)")
        panel.addView(AnalyticsRowsView(this).apply {
            render(result.frames.map { frame ->
                AnalyticsRowsView.Row(String.format(Locale.ROOT,"%.1f s",frame.atMs/1000.0),
                    frame.scores[0].toDouble(),"Skor hrkanja: " + String.format(Locale.ROOT,"%.3f",frame.scores[0]))
            })
        })
        // Adjacent model windows overlap: show score transitions, not breathing duration.
        label("\nAkustički prelazi u snimku")
        val transitions = result.frames.zipWithNext().filter { (before, after) ->
            before.scores[0] < result.threshold && after.scores[0] >= result.threshold
        }
        label(if (transitions.isEmpty()) "Nema prelaza skora hrkanja preko baznog praga u ovom snimku."
            else transitions.joinToString("\n") { (before, after) ->
                String.format(Locale.ROOT, "%.1f s · skor hrkanja %.3f → %.3f",
                    after.atMs / 1000.0, before.scores[0], after.scores[0])
            })
        label("Prelaz skora nije dokaz naglog udaha ili nastavka disanja. Kratak snimak ne omogućava procenu apneje; odsustvo detekcije ne znači odsustvo disanja.")
        label("\nDigitalni nivo zavisi od mikrofona i udaljenosti. Nije mera glasnoće u dB SPL niti medicinski nalaz. AI ne menja tvoju ocenu.")
        val scroll = android.widget.ScrollView(this).apply { addView(panel) }
        audioAnalysisDialog = AlertDialog.Builder(this).setTitle("AI analiza snimka")
            .setView(scroll).setNegativeButton("Zatvori",null)
            .setPositiveButton("Oceni snimak") { _,_ -> editClipLabel(clip) }.create()
        audioAnalysisDialog?.show()
    }

    private fun editClipNote(clip: SnoreClip) {
        val input = EditText(this).apply {
            setText(clip.note)
            hint = "Npr. spavao sam na leđima"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(160))
            minLines = 2
            maxLines = 4
            setSelection(text.length)
        }
        val padding = (16 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Beleška uz snimak")
            .setView(container)
            .setNegativeButton("Otkaži", null)
            .setPositiveButton("Sačuvaj") { _, _ ->
                if (clipStore.setReview(clip.filename, clip.label, input.text.toString())) {
                    lastClipSignature = ""
                    showSavedClips()
                } else toast("Beleška nije sačuvana.")
            }.show()
    }

    private fun playClip(clip: SnoreClip) {
        if (MonitorService.isActive || fullBackupBusy || audioAnalysisBusy || manualBurst.isRunning) {
            toast("Zaustavi praćenje, test ili obradu pre preslušavanja.")
            return
        }
        val file = clipStore.fileFor(clip.filename)
        if (file == null) { toast("Snimak nije dostupan."); return }
        try {
            stopPlayback()
            clipPlayer = ClipPlayer(this, file, clip.label.display,
                onReview = { stopPlayback(); editClipLabel(clip) },
                onAnalysis = { stopPlayback(); analyseClip(clip) })
        } catch (error: Exception) {
            stopPlayback()
            toast("Ne može da se pusti snimak: " + error.message)
        }
    }

    private fun chooseClipAction(clip: SnoreClip) {
        AlertDialog.Builder(this)
            .setTitle("Zvučni snimak • " + clip.label.display)

            .setItems(arrayOf("Preslušaj", "Označi: hrkanje / lažni alarm",
                "Dodaj ili izmeni belešku", "Podeli WAV sa lekarom", "Obriši", "AI analiza zvuka")) { _, which ->
                val file = clipStore.fileFor(clip.filename)
                if (file == null) {
                    toast("Snimak nije dostupan.")
                    return@setItems
                }
                when (which) {
                    5 -> analyseClip(clip)
                    0 -> playClip(clip)
                    1 -> editClipLabel(clip)
                    2 -> editClipNote(clip)
                    3 -> try {
                        val uri = FileProvider.getUriForFile(
                            this, packageName + ".files", file)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/wav"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newUri(contentResolver, "SnoreGuard WAV", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(send, "Podeli WAV snimak"))
                    } catch (error: Exception) {
                        toast("Deljenje nije uspelo: " + error.message)
                    }
                    4 -> if (MonitorService.isActive) {
                        toast("Zaustavi praćenje pre brisanja snimka.")
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("Trajno obriši snimak?")
                            .setNegativeButton("Otkaži", null)
                            .setPositiveButton("Obriši") { _, _ ->
                                stopPlayback()
                                if (!clipStore.delete(clip.filename)) {
                                    toast("Brisanje nije uspelo.")
                                }
                                lastClipSignature = ""
                                showSavedClips()
                            }.show()
                    }
                }
            }.show()
    }

    private fun showHistory(records: List<JSONObject>) {
        if (records.isEmpty()) {
            history.text = "Još nema sačuvanih noći."
            return
        }
        val rows = ArrayList<String>()
        for (item in records.take(7)) {
            val date = dateFormat.format(Date(item.optLong("start")))
            val mins = (item.optInt("snoreFrames").toLong() * item.optInt("hopMs", 975) / 60_000L).toInt()
            val episodeUnit = if (item.optString("detectorVersion") == "breaths_v1") "hrkaja" else "ep."
            rows.add("$date  •  $mins min  •  ${item.optInt("episodes")} $episodeUnit  •  ${item.optInt("alerts")} serija  •  ${item.optInt("notifications", item.optInt("alerts"))} obav.")
        }
        history.text = rows.joinToString("\n\n")
    }

    private fun configureTestBurst() {
        if (::manualBurst.isInitialized) manualBurst.cancel()
        val plan = settings.alarmPlan
        val fingerprint = ProductionReadiness.alarmFingerprint(plan,settings.phoneVibration)
        watchTestCompletedFingerprint = null
        watchTestCompletedAt = 0L
        manualBurst = AlarmBurst(
            scheduler = BurstScheduler { delay, action ->
                handler.postDelayed({
                    action()
                    if (!manualBurst.isRunning) testBurst.isEnabled = true
                }, delay)
            },
            canContinue = {
                val allowed = !isFinishing && !isDestroyed && !MonitorService.isActive &&
                    fingerprint == ProductionReadiness.alarmFingerprint(settings.alarmPlan,settings.phoneVibration) &&
                    AlertNotifier.canPostWatchAlert(this)
                if (!allowed) {
                    testBurstStatus.text = "Test prekinut: proveri dozvole i status praćenja."
                    testBurst.isEnabled = true
                }
                allowed
            },
            emit = { step ->
                try {
                    AlertNotifier.sendWatchAlert(this, test = true, step = step, totalSteps = plan.steps)
                    testBurstStatus.text = if (step < plan.steps) {
                        "Test: poslato $step/${plan.steps} • sledeće za ${plan.intervalSeconds} s"
                    } else "Test završen: ${plan.steps} obaveštenja predato Androidu. Proveri vibracije na satu."
                    if (step == plan.steps) {
                        watchTestCompletedFingerprint=fingerprint
                        watchTestCompletedAt=System.currentTimeMillis()
                        testBurst.isEnabled = true
                        refreshReadiness()
                        // Ask right away, while the user still remembers what the watch did.
                        handler.postDelayed({ if (!isFinishing && !isDestroyed) confirmWatchTest() }, 3_000L)
                    }
                } catch (e: Exception) {
                    testBurst.isEnabled = true
                    testBurstStatus.text = "Test prekinut: obaveštenje nije poslato."
                    throw e
                }
            },
            totalAlerts = plan.steps,
            intervalMillis = plan.intervalMillis
        )
        val durationSeconds = (plan.steps - 1) * plan.intervalSeconds
        testBurst.text = "Test alarma ×${plan.steps} (${durationSeconds} sekundi)"
        testBurst.isEnabled = true
        testBurstStatus.text = "Test šalje maksimalni izabrani broj. Vibraciju proveri na satu."
        findViewById<TextView>(R.id.customAlarmSummary).text = plan.description() +
            "\nIzmene važe od sledeće sesije. Test proverava maksimum; ne menja jačinu motora sata."
    }

    private fun editAlarmPlan() {
        if (MonitorService.isActive || manualBurst.isRunning || fullBackupBusy) {
            toast("Zaustavi praćenje, test ili backup pre izmene alarma."); return
        }
        val current = settings.alarmPlan
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad,pad,pad,0)
        }
        fun picker(title: String, items: List<String>, selected: Int): Spinner {
            panel.addView(TextView(this).apply { text=title; setTextColor(getColor(R.color.text_primary)) })
            return Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,items)
                setSelection(selected)
                panel.addView(this,LinearLayout.LayoutParams(-1,-2))
            }
        }
        val steps = picker("Maksimalan broj upozorenja",(1..AlarmPlan.MAX_STEPS).map { it.toString() },current.steps-1)
        val intervalLabel = TextView(this).apply { setTextColor(getColor(R.color.text_primary)) }
        fun showInterval(seconds: Int) { intervalLabel.text = "Razmak između upozorenja: $seconds s" }
        showInterval(current.intervalSeconds)
        panel.addView(intervalLabel)
        val interval = SeekBar(this).apply {
            max = AlarmPlan.INTERVAL_RANGE.last - AlarmPlan.INTERVAL_RANGE.first
            progress = current.intervalSeconds - AlarmPlan.INTERVAL_RANGE.first
            contentDescription = "Razmak između upozorenja u sekundama"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) =
                    showInterval(value + AlarmPlan.INTERVAL_RANGE.first)
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
            panel.addView(this,LinearLayout.LayoutParams(-1,(48 * resources.displayMetrics.density).toInt()))
        }
        val cooldown = picker("Između početaka serija", AlarmPlan.COOLDOWNS.map { "$it s" },
            AlarmPlan.COOLDOWNS.indexOf(current.cooldownSeconds))
        val escalation = Switch(this).apply {
            text = "Postepeni alarm (eksperimentalno)"
            isChecked = current.progressive
            setTextColor(getColor(R.color.text_primary))
        }
        panel.addView(escalation)
        panel.addView(TextView(this).apply {
            text = "Počinje jednim upozorenjem; ako se detekcija nastavlja, naredne serije rastu do izabranog maksimuma. Posle 30 s bez detekcije vraća se na jedno. Kraći razmak ne garantuje svaku vibraciju sata."
            setTextColor(getColor(R.color.text_secondary))
        })
        fun save(plan: AlarmPlan) {
            settings.alarmPlan = plan
            setupProfileControls()
            configureTestBurst()
            toast("Plan alarma sačuvan.")
        }
        AlertDialog.Builder(this).setTitle("Personalizuj alarm").setView(panel)
            .setNegativeButton("Otkaži",null)
            .setNeutralButton("Podrazumevano") { _,_ -> save(AlarmPlan(3)) }
            .setPositiveButton("Sačuvaj") { _,_ ->
                val chosenCooldown = AlarmPlan.COOLDOWNS[cooldown.selectedItemPosition]
                val plan = AlarmPlan.fitted(steps.selectedItemPosition+1,
                    interval.progress + AlarmPlan.INTERVAL_RANGE.first,chosenCooldown,escalation.isChecked)
                save(plan)
                if (plan.cooldownSeconds != chosenCooldown)
                    toast("Pauza između serija povećana na ${plan.cooldownSeconds} s da bi cela serija stala.")
            }.show()
    }

    private fun setupProfileControls() {
        sensitivitySpinner = findViewById(R.id.sensitivitySpinner)
        alertModeSpinner = findViewById(R.id.alertModeSpinner)
        val sensitivities = Sensitivity.values()
        sensitivitySpinner.adapter = ArrayAdapter(this,
            android.R.layout.simple_spinner_item, sensitivities.map { it.title }).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        sensitivitySpinner.setSelection(settings.sensitivity.ordinal)
        sensitivitySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?,
                                        position: Int, id: Long) {
                settings.sensitivity = sensitivities[position]
                renderSegments()
            }
        }
        val modes = AlertMode.values()
        alertModeSpinner.onItemSelectedListener = null
        alertModeSpinner.adapter = ArrayAdapter(this,
            android.R.layout.simple_spinner_item, modes.map { it.title }).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        alertModeSpinner.setSelection(settings.alertMode.ordinal)
        configureTestBurst()
        alertModeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?,
                                        position: Int, id: Long) {
                if (!::manualBurst.isInitialized || !manualBurst.isRunning) {
                    settings.alertMode = modes[position]
                    configureTestBurst()
                }
                renderSegments()
            }
        }
        setupSegments()
    }

    /** Simple-mode choices that drive the same settings as the Advanced-mode spinners. */
    private fun setupSegments() {
        listOf(R.id.sensLow to Sensitivity.LOW, R.id.sensNormal to Sensitivity.NORMAL, R.id.sensHigh to Sensitivity.HIGH)
            .forEach { (id, value) ->
                findViewById<Button>(id).setOnClickListener {
                    settings.sensitivity = value
                    sensitivitySpinner.setSelection(value.ordinal)
                    renderSegments()
                }
            }
        listOf(R.id.alarmGentle to AlertMode.GENTLE, R.id.alarmNormal to AlertMode.NORMAL,
            R.id.alarmStrong to AlertMode.STRONG, R.id.alarmLong to AlertMode.ALARM)
            .forEach { (id, mode) ->
                findViewById<Button>(id).setOnClickListener {
                    if (::manualBurst.isInitialized && manualBurst.isRunning) return@setOnClickListener
                    if (mode == AlertMode.ALARM) {
                        // Alarm feel: six buzzes close together (8 s apart unless a shorter spacing is already set).
                        val current = settings.alarmPlan
                        settings.alarmPlan = AlarmPlan.fitted(6, minOf(current.intervalSeconds, 8),
                            current.cooldownSeconds, current.progressive)
                    } else settings.alertMode = mode
                    alertModeSpinner.setSelection(mode.ordinal)
                    configureTestBurst()
                    renderSegments()
                }
            }
        findViewById<Button>(R.id.tryOnWatchButton).setOnClickListener {
            findViewById<Button>(R.id.testBurstButton).performClick()
            Toast.makeText(this, "Šaljem probnu vibraciju na sat. Ostavi aplikaciju otvorenu; posle probe pitaću te da li je sat zavibrirao.", Toast.LENGTH_LONG).show()
        }
        renderSegments()
    }

    private fun renderSegments() {
        fun paint(id: Int, on: Boolean) = findViewById<Button>(id).apply {
            setBackgroundResource(if (on) R.drawable.bg_primary else R.drawable.bg_secondary)
            setTextColor(getColor(if (on) R.color.button_text else R.color.text_primary))
            isSelected = on
            contentDescription = text.toString() + if (on) ", izabrano" else ""
        }
        val sensitivity = settings.sensitivity
        paint(R.id.sensLow, sensitivity == Sensitivity.LOW)
        paint(R.id.sensNormal, sensitivity == Sensitivity.NORMAL)
        paint(R.id.sensHigh, sensitivity == Sensitivity.HIGH)
        findViewById<TextView>(R.id.sensitivityHint).text = when (sensitivity) {
            Sensitivity.LOW -> "Reaguje samo na jasno hrkanje. Najmanje lažnih vibracija, ali može da propusti tiše hrkanje."
            Sensitivity.NORMAL -> "Ravnoteža između propuštenog hrkanja i lažnih vibracija."
            Sensitivity.HIGH -> "Hvata i tiše hrkanje. Najmanje propušta, ali češće reaguje na ventilator, TV ili govor."
        }
        val mode = settings.alertMode
        val plan = settings.alarmPlan
        paint(R.id.alarmGentle, mode == AlertMode.GENTLE)
        paint(R.id.alarmNormal, mode == AlertMode.NORMAL)
        paint(R.id.alarmStrong, mode == AlertMode.STRONG)
        paint(R.id.alarmLong, mode.steps > 3)
        findViewById<TextView>(R.id.alarmHint).text = when (mode) {
            AlertMode.GENTLE -> "Jedna vibracija na satu za svako hrkanje."
            AlertMode.NORMAL -> "Dve vibracije u razmaku od ${plan.intervalSeconds} s."
            AlertMode.STRONG -> "Tri vibracije u razmaku od ${plan.intervalSeconds} s."
            AlertMode.FOUR, AlertMode.FIVE, AlertMode.ALARM ->
                "${plan.steps} vibracija zaredom, na ${plan.intervalSeconds} s, kao alarm. Isprobaj na satu: ako stižu prebrzo, sat neke spoji ili preskoči."
        } + " Sledeća serija najranije posle ${plan.cooldownSeconds} s."
    }

    private fun refreshReadiness() {
        val now=System.currentTimeMillis()
        val fingerprint=ProductionReadiness.alarmFingerprint(settings.alarmPlan,settings.phoneVibration)
        val mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
        val nm=getSystemService(NotificationManager::class.java)
        val pm=getSystemService(PowerManager::class.java)
        val notificationPermission=notificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
        val selected=nm.getNotificationChannel(if(settings.phoneVibration) AlertNotifier.VIBRATE_CHANNEL else AlertNotifier.SILENT_CHANNEL)
        val groupBlocked=if(Build.VERSION.SDK_INT>=28) selected?.group?.let { nm.getNotificationChannelGroup(it)?.isBlocked }==true else false
        val check=ProductionReadiness.Check(mic,notificationPermission,
            selected!=null && selected.importance!=NotificationManager.IMPORTANCE_NONE && !groupBlocked,
            pm.isIgnoringBatteryOptimizations(packageName),pm.isPowerSaveMode,
            // DND only matters if the alarm channel is not allowed through it.
            nm.currentInterruptionFilter!=NotificationManager.INTERRUPTION_FILTER_ALL && selected?.canBypassDnd()!=true,
            settings.watchConfirmed(now))
        val (icon, title, subtitle) = when {
            check.blocked -> Triple(R.drawable.ic_ready_block, "Potrebno podešavanje",
                "Mikrofon ili obaveštenja nisu dozvoljeni · dodirni za pomoć")
            check.caution -> Triple(R.drawable.ic_ready_warn, "Skoro spremno",
                ProductionReadiness.cautionReasons(check).joinToString(" · ") + " · dodirni za pomoć")
            else -> Triple(R.drawable.ic_ready_ok, "Sve je spremno", "Mikrofon, obaveštenja i sat provereni")
        }
        findViewById<android.widget.ImageView>(R.id.readyIcon).setImageResource(icon)
        findViewById<TextView>(R.id.readyTitle).text = title
        findViewById<TextView>(R.id.readySubtitle).text = subtitle
        findViewById<android.view.View>(R.id.readyRow).contentDescription = "$title. $subtitle"
        findViewById<Button>(R.id.confirmWatchButton).isEnabled =
            !MonitorService.isActive && !manualBurst.isRunning &&
            ProductionReadiness.confirmationValid(now,watchTestCompletedAt,watchTestCompletedFingerprint,fingerprint) &&
            now-watchTestCompletedAt <= 10*60*1000L
        if (currentTab == AppNavigation.SETUP) readinessStatus.text=evaluateReadiness()
    }

    private fun confirmWatchTest() {
        val fingerprint=ProductionReadiness.alarmFingerprint(settings.alarmPlan,settings.phoneVibration)
        val now=System.currentTimeMillis()
        if (manualBurst.isRunning || MonitorService.isActive ||
            !ProductionReadiness.confirmationValid(now,watchTestCompletedAt,watchTestCompletedFingerprint,fingerprint) ||
            now-watchTestCompletedAt > 10*60*1000L) {
            toast("Najpre završi novi test alarma."); return
        }
        val steps = settings.alarmPlan.steps
        AlertDialog.Builder(this).setTitle("Da li je sat zavibrirao?")
            .setMessage(if (steps == 1) "SnoreGuard je poslao 1 vibraciju. Potvrdi samo ono što si osetio na satu."
                else "SnoreGuard je poslao $steps ${if (steps <= 4) "vibracije" else "vibracija"}. Odgovori „Da“ samo ako je sat zavibrirao svaki put.")
            .setNegativeButton("Ne") { _,_ ->
                settings.clearWatchConfirmation(); refreshReadiness(); updateWatchChoice()
                toast(settings.watch.tip)
            }.setNeutralButton("Nisam siguran") { _,_ ->
                settings.clearWatchConfirmation(); refreshReadiness(); updateWatchChoice()
            }.setPositiveButton("Da") { _,_ ->
                if (fingerprint == ProductionReadiness.alarmFingerprint(settings.alarmPlan,settings.phoneVibration)) {
                    settings.confirmWatch(System.currentTimeMillis(),fingerprint)
                    watchTestCompletedFingerprint=null
                }
                refreshReadiness(); updateWatchChoice()
            }.show()
    }

    private var permissionCenter: AlertDialog? = null
    private var permissionCenterReturning = false

    private fun missingCorePermissions(): Array<String> = buildList {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    private fun requestSetupPermissions(permissions: Array<String>) {
        val prefs = getSharedPreferences("permission_setup", MODE_PRIVATE)
        val requestable = permissions.filter {
            !prefs.getBoolean(it, false) || shouldShowRequestPermissionRationale(it)
        }
        if (requestable.isEmpty()) {
            openPermissionSettings(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            return
        }
        prefs.edit().apply { requestable.forEach { putBoolean(it, true) } }.apply()
        requestPermissions(requestable.toTypedArray(), REQUEST_SETUP)
    }

    private fun openPermissionSettings(intent: Intent) {
        permissionCenterReturning = true
        try { startActivity(intent) }
        catch (_: Exception) {
            try { startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            catch (_: Exception) { permissionCenterReturning = false; toast("Podešavanje nije dostupno na ovom telefonu."); showSetupGuide() }
        }
    }

    private fun showSetupGuide() {
        permissionCenter?.dismiss()
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val alarm = AlertNotifier.canPostWatchAlert(this)
        val pm = getSystemService(PowerManager::class.java)
        val battery = pm.isIgnoringBatteryOptimizations(packageName)
        val watch = settings.watchConfirmed()
        val appDetails = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        val notificationSettings = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
        val batterySettings = Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        fun color(id: Int) = getColor(id)
        fun rounded(fill: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
        }
        fun heading(value: String, size: Float, bold: Boolean = false) {
            content.addView(TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color(R.color.text_primary))
                if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, dp(6), 0, dp(6))
            })
        }
        fun row(label: String, primary: Boolean = false, action: () -> Unit) {
            content.addView(Button(this).apply {
                text = label
                isAllCaps = false
                gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                textSize = 15f
                minHeight = dp(54)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setTextColor(color(if (primary) R.color.button_text else R.color.text_primary))
                backgroundTintList = null
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(color(R.color.ripple)),
                    rounded(color(if (primary) R.color.primary else R.color.background), 14), null)
                if (primary) gravity = android.view.Gravity.CENTER
                setOnClickListener { permissionCenter?.dismiss(); action() }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        fun mark(ok: Boolean) = if (ok) "✓" else "○"
        val completed = listOf(mic, alarm, battery).count { it }
        heading("Spremni za mirnu noć?", 24f, true)
        heading("Podesi mikrofon, obaveštenja i rad u pozadini.", 15f)
        heading("Napredak podešavanja · $completed od 3", 14f, true)
        content.addView(android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 3
            progress = completed
            contentDescription = "$completed od 3 Android provere završene"
        }, LinearLayout.LayoutParams(-1, dp(12)).apply { bottomMargin = dp(16) })
        fun next() {
            when {
                missingCorePermissions().isNotEmpty() -> requestSetupPermissions(missingCorePermissions())
                !alarm -> openPermissionSettings(notificationSettings)
                !battery -> openPermissionSettings(batterySettings)
                else -> permissionCenter?.dismiss()
            }
        }
        row(if (completed == 3) "Završi podešavanje" else if (!mic) "Dozvoli mikrofon" else if (!alarm) "Podesi obaveštenja" else "Podesi rad u pozadini", primary = true) { next() }
        row("${mark(mic)} Mikrofon · detekcija hrkanja") {
            if (!mic)
                requestSetupPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            else openPermissionSettings(appDetails)
        }
        row("${mark(alarm)} Obaveštenja · alarm na satu") {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestSetupPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else openPermissionSettings(notificationSettings)
        }
        row("${mark(battery)} Rad u pozadini · noćno praćenje") { openPermissionSettings(batterySettings) }
        heading("Sat i dodatne opcije", 16f, true)
        row("Xiaomi / HyperOS · automatsko pokretanje") {
            openPermissionSettings(Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        }
        row("${mark(watch)} Test vibracije sata") {
            permissionCenter?.dismiss()
            selectTab(AppNavigation.SETUP)
            requirePermissionsThen("test_burst")
        }
        row("Sat: ${settings.watchProfile?.label ?: "nije izabran"} · promeni") { permissionCenter?.dismiss(); chooseWatch() }
        val watchApp = settings.watch.packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        row("${settings.watch.companionApp.replaceFirstChar { it.uppercase() }} · podešavanje sata") {
            if (watchApp != null) openPermissionSettings(watchApp)
            else { toast(settings.watch.tip) }
        }
        row("Health Connect · opcionalno") {
            if (Build.VERSION.SDK_INT >= 34) openPermissionSettings(Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"))
            else { toast("Integracija zahteva Android 14 ili noviji."); showSetupGuide() }
        }
        val scroll = android.widget.ScrollView(this).apply {
            background = rounded(color(R.color.card), 24)
            addView(content)
        }
        permissionCenter = AlertDialog.Builder(this).setView(scroll).setNegativeButton(if (completed == 3) "Zatvori" else "Podesi kasnije", null).show()
    }

    private fun evaluateReadiness(): String {
        val lines = mutableListOf<String>()
        val microphoneOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        lines += if (microphoneOk) "✓ Mikrofon: dozvoljen" else "✗ Mikrofon: potrebna dozvola"
        val notificationsOk = notificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED)
        lines += if (notificationsOk) "✓ Obaveštenja: dozvoljena"
                 else "✗ Obaveštenja: uključiti u podešavanjima"
        val nm = getSystemService(NotificationManager::class.java)
        val channelId = if (settings.phoneVibration) AlertNotifier.VIBRATE_CHANNEL
                        else AlertNotifier.SILENT_CHANNEL
        val channel = nm.getNotificationChannel(channelId)
        lines += if (channel != null && channel.importance != NotificationManager.IMPORTANCE_NONE) {
            "✓ Kanal SnoreGuard alarma: aktivan"
        } else {
            "✗ Kanal alarma: blokiran (proveri podešavanja)"
        }
        val powerManager = getSystemService(PowerManager::class.java)
        lines += if (powerManager.isIgnoringBatteryOptimizations(packageName)) {
            "✓ Android ne optimizuje bateriju za SnoreGuard"
        } else {
            "⚠ Štednja baterije može prekinuti praćenje — proveri podešavanja"
        }
        if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.MANUFACTURER.equals("Redmi", ignoreCase = true) ||
            Build.MANUFACTURER.equals("POCO", ignoreCase = true)) {
            lines += "ℹ Xiaomi / HyperOS: u informacijama o aplikaciji proveri Baterija → Bez ograničenja. Nazivi menija zavise od verzije sistema. Android ne može pouzdano proveriti ovo dodatno podešavanje."
        }
        lines += if (powerManager.isPowerSaveMode) "⚠ Štednja baterije je trenutno uključena." else "✓ Štednja baterije je isključena."
        lines += when (nm.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "✓ Android režim Ne uznemiravaj nije aktivan."
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> "ℹ Android režim Ne uznemiravaj nije poznat."
            else -> if (channel?.canBypassDnd() == true) "✓ Ne uznemiravaj je uključen, ali SnoreGuard alarm sme da prođe."
                else "⚠ Ne uznemiravaj je uključen i može da utiša alarm. Dozvoli SnoreGuard kao izuzetak u podešavanjima Ne uznemiravaj."
        }
        if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
            lines += "ℹ Xiaomi/HyperOS: u podešavanjima aplikacije proveri Baterija → Bez ograničenja za SnoreGuard i ${settings.watch.companionApp}. Proveri i automatsko pokretanje; nazivi zavise od verzije sistema."
        }
        val hours = Settings.timeLabel(settings.windowStartMinutes) + "–" +
            Settings.timeLabel(settings.windowEndMinutes)
        lines += if (NightWindow.isNight(LocalTime.now(),
                settings.windowStart(), settings.windowEnd())) {
            "✓ Sada je unutar izabranog intervala $hours"
        } else {
            "ℹ Praćenje se pokreće ručno u intervalu $hours"
        }
        lines += if (settings.saveSnoreClips) {
            "ℹ Snimanje kratkih WAV isečaka je uključeno."
        } else "✓ Čuvanje zvuka je isključeno."
        lines += "ℹ Sat: ${settings.watchProfile?.label ?: "nije izabran"} (${settings.watch.statusNote}). ${settings.watch.tip} Pokreni test i potvrdi vibraciju svake poruke."
        lines += if (settings.watchConfirmed()) "✓ Ručno si potvrdio sve vibracije u prethodnih 7 dana za isti plan."
            else "⚠ Nema sveže ručne potvrde testa za ovaj plan."
        lines += "ℹ Android ne potvrđuje vibraciju sata. Podešavanja aplikacije ${settings.watch.companionApp} i sistema nije moguće pouzdano proveriti iz SnoreGuard-a."
        return lines.joinToString("\n")
    }

    override fun onResume() {
        super.onResume()
        if (permissionCenterReturning) { permissionCenterReturning = false; showSetupGuide() }
        handler.removeCallbacks(updater)
        handler.post(updater)
    }

    override fun onPause() {
        handler.removeCallbacks(updater)
        cancelAudioAnalysis()
        stopPlayback()
        clearSleep()
        super.onPause()
    }

    override fun onDestroy() {
        if (::manualBurst.isInitialized) manualBurst.cancel()
        cancelAudioAnalysis()
        stopPlayback()
        handler.removeCallbacks(updater)
        super.onDestroy()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val REQUEST_PERMISSIONS = 1001
        private const val REQUEST_SLEEP = 1002
        private const val REQUEST_SETUP = 1003
        private const val REQUEST_EXPORT_CSV = 5001
        private const val REQUEST_BACKUP = 5002
        private const val REQUEST_RESTORE = 5003
        private const val REQUEST_EXPORT_CLIP_REVIEWS = 5004
        private const val REQUEST_DOCTOR_PDF = 5005
        private const val REQUEST_FULL_EXPORT = 6001
        private const val REQUEST_FULL_IMPORT = 6002
    }
}
