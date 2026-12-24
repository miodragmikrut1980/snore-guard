## v1.0.0-rc.39 — Spacing slider

- Personalizuj alarm: the spacing between watch notifications is now a slider, 5–20 s in 1 s steps (8 s made the watch skip every other buzz in a field test; 10 s was requested).

## v1.0.0-rc.38 — Longer watch alarm

- New "6× alarm" choice: up to 6 watch notifications in a row (8 s apart by default), which feels like one long alarm on the watch. The watch itself still decides how long each buzz is.
- Personalizuj alarm now allows 1–6 notifications and a 5 s spacing; if a long series would not fit, the pause between series is raised automatically.
- The watch test sends the full series and asks whether every buzz arrived.

## v1.0.0-rc.37 — Permanent Play id

- Application id is now rs.devlab.snoreguard (permanent on Google Play); the Kotlin namespace stays rs.snoreguard.mvp. This installs as a new app: move nights with a ZIP backup.
- Debug builds use rs.devlab.snoreguard.debug and are labelled "SnoreGuard test", so a test build and the Play version can sit side by side.
- Signed release builds use the new upload key from GitHub Secrets (SNOREGUARD_RELEASE_*).

## v1.0.0-rc.36 — Ready for a Play closed test

- "Politika privatnosti" at the bottom of Settings opens https://devlab.rs/snoreguard/privatnost/ in the browser (the app itself still has no internet permission). The page source is in docs/privacy/index.html.
- The signed release workflow also builds the Android App Bundle (app-release.aab) that Google Play needs, signed with the same upload key.

## v1.0.0-rc.35 — Trends show the difference

- Trend headline: "Prosek poslednjih 7 noći: 32 (prethodnih 7: 41)", a month line ("Decembar: prosek 31 · novembar 44") and the change against your baseline ("Hrkanje ovih 7 dana: −22% u odnosu na tvoju polaznu tačku (prve 3 noći)"). The baseline is drawn as a dashed line on the chart; the score definition lives in "Šta znači skor?".
- Factors read "Alkohol +18 · 5 sa / 9 bez" with a verdict under the bar ("verovatno više hrkanja", "verovatno manje hrkanja", "nema jasne razlike"), and factors without enough nights say how many are missing.
- "Koliko vibracija pomaže" starts with "Vibracija je pomogla 14 od 19 puta (74%) · obično za 12 s."
- Each block names its period; factors use all tagged nights at the same sensitivity.
- A night well above your average adds: "Ova noć je dosta iznad tvog proseka. Označeno: alkohol. Prati trend, ne jednu noć."

## v1.0.0-rc.34 — Doctor PDF, one watch try, simpler recordings

- Doctor PDF: "Izveštaj o hrkanju — za razgovor sa lekarom · nije medicinski nalaz". Page 1 is a table of up to 7 nights (monitored, score and band, snoring time and %, vibrations, helped, factors); then one page per night in the same words as the app. Detector names, AI windows and smart counters moved to a one-line technical footnote; "AI zastoji" is now "prekidi analize".
- One watch try: "Isprobaj vibraciju na satu" sends exactly the chosen 1×/2×/3× and then asks "Da li je sat zavibrirao?" (Da / Ne / Nisam siguran). The single-notification test and the separate confirm button are advanced-only. The watch line in Settings says whether it is proven on real nights, confirmed by your try, or not yet tried.
- Snimci: "Snimci hrkanja · Preslušaj šta je SnoreGuard čuo. Ocena je opciona i pomaže da detekcija bude tačnija." Storage diagnostics and Personal AI tools are advanced-only.

## v1.0.0-rc.33 — Night details you can act on

- Tap a 10-minute bar in "Tok noći" to hear the recording closest to it (when recordings are on), so the chart can be checked by ear.
- "Šta je bilo drugačije te noći?" sits right under the night sentences, and the "Sinoć" card on Noć has "Označi sinoćnu noć" chips, so factor comparison gets enough tagged nights.
- Simple mode keeps four blocks in "Detalji noći"; hourly snoring and acoustic gaps move to advanced mode.
- While monitoring, simple mode shows "Vibracije: N" and a warning only if a vibration could not be sent; delivery counters are advanced-only.
- Footer: "SnoreGuard prati hrkanje radi udobnosti sna. Nije medicinski uređaj."

## v1.0.0-rc.32 — The night report answers three questions

- Three short numbers under the score: snoring time with its share of the night (3% × 4 = score 12), vibrations sent, and how many helped.
- "Šta znači skor?" explains the score, its bands and that it is not a medical device.
- A quiet night (score 0–5) shows a calm green ring and "Skoro bez hrkanja — odlična noć".
- New "Vibracija je pomogla 5 od 6 puta" card right under the score, with dots and "Hrkanje je obično prestalo za 12 s." ("medijana" now reads "obično" everywhere).
- "Pauze posle hrkanja" are now "Tihi razmaci posle hrkanja", shown as count and longest gap only, with no per-hour rate, in the app and the PDF.

## v1.0.0-rc.31 — One number, honest words

- One 0–100 number everywhere: the doctor PDF and the advanced view now show the same "Skor hrkanja" as the app (it was 40 in the app and 10 in the PDF for the same night), plus the raw share as a percentage and a one-line formula.
- Gauge ends say "malo" / "mnogo": the score measures how much of the night, not loudness.
- No vibration claims: "SnoreGuard je poslao 6 vibracija na sat", with a reminder when the watch test is not confirmed.
- Comparisons are parallel and carry the average ("Manje hrkanja nego tvoj prosek (32).").
- A night without a score says why: too short, or only part of it analysed.
- One vocabulary: hrkaj, vibracija, skor hrkanja. Alarm choice reads "Koliko puta da zavibrira: 1× / 2× / 3×"; sensitivity "Samo jasno / Srednje / I tiše"; the setup guide uses "ti".

## v1.0.0-rc.30 — Last night in plain words

- "Sinoć" on the Noć screen is a headline and two or three sentences ("Hrkanje: oko 14 s tokom 6 h 55 min praćenja.", "Sat je zavibrirao 6 puta. Posle 5 od 5 vibracija hrkanje je prestalo.") instead of a gauge and truncated numbers.
- The night report uses the same sentences under the score; the cryptic "1 bolje od proseka 7 noći (1)" is gone.
- One snoring estimate everywhere (the old card said 14 s while the score card said 0 min).
- The technical live card shows only while monitoring runs, also in advanced mode.

## v1.0.0-rc.29 — Simpler screens

- Noć shows only what matters before sleep: readiness, the start button and last night's score with a link to the full report.
- Priprema (tap the readiness row) holds the setup guide, the pre-sleep check, watch and microphone tests, and diagnostics in advanced mode.
- Izveštaji switch between one night (score, night flow, recordings, doctor PDF, and one "Detalji noći" section) and trends (four charts; the rest in advanced mode).
- Podešavanja are ordered by importance: schedule, watch and alarm, sensitivity, recording, appearance, backup, advanced mode last.

## v1.0.0-rc.28 — Clearer score, cleaner buttons

- The half ring now says what it is: "Skor hrkanja", the number, "od 100 · manje je bolje", ends labelled "tiho" and "glasno", and a correct headline ("Skoro bez hrkanja", "Malo hrkanja", "Umereno hrkanje", "Mnogo hrkanja").
- Buttons are flat: the default Material press shadow drew a hard, clipped edge under the rounded shapes. The bottom-navigation highlight is an inset pill that no longer touches the bar edge.

## v1.0.0-rc.27 — Any watch, not only Huawei GT 2

- New "Sat" choice in Settings and in the setup guide: Huawei/Honor, Samsung Galaxy Watch, Wear OS, Amazfit, Xiaomi/Redmi, Garmin, or another watch. Guidance, the companion-app shortcut and readiness checks follow the chosen watch.
- Only Huawei is marked as tested on real nights; every other watch says "treba proveriti" until someone confirms it. Changing the watch clears the old vibration confirmation.
- "Skoro spremno" now names exactly what is missing (DND, battery saver, battery restriction, unconfirmed watch test). DND no longer warns when the SnoreGuard alarm channel may bypass it.
- Installs that already have nights keep Huawei automatically. Texts no longer say "GT 2" where any watch applies.

## v1.0.0-rc.26 — Design C "Lavanda"

- New look from proposal C: lavender background, violet accent, white cards with 26 dp corners and a soft shadow, pill-shaped navigation highlight. Night mode uses a deep violet variant of the same palette.
- Nunito font across the app (SIL Open Font License, bundled; license in assets/licenses).
- The night score is a half-ring gauge with the Malo/Umereno/Mnogo bands, the number in the middle and the band label below.

## v1.0.0-rc.25 — Android 16 target and calmer Trends

- Targets and compiles against Android 16 (API 36), which Google Play now requires. Back from Recordings uses the Android 13+ back callback, so it keeps working with predictive back.
- Trends no longer draws cards inside a card: the period switch, each chart and the adaptive AI block are separate cards. The adaptive AI card shows only in the advanced view.
- CI can sign debug builds with one stable key (secret `SNOREGUARD_DEBUG_KEYSTORE_B64`), so a new APK installs over the old one without losing data.

## v1.0.0-rc.24 — Time to quiet and three-tab navigation

- Each alarm series now stores how long it took until snoring went quiet (`seriesV1[].quietMs`, optional, ignored if implausible). The night report shows a dot per alarm on 0–60 s with the median; Trends shows the period median.
- Navigation: Noć · Izveštaji · Podešavanja. Recordings open from the night report ("Preslušaj snimke") and return to Reports with the back button or "‹ Izveštaji".

## v1.0.0-rc.23 — Pauses after snoring (wellness)

- New acoustic heuristic: quiet stretches of 10–120 s that start within 3 s after detected snoring and end with snoring, a gasp/snort (YAMNet 39/41) or a loud sound. "Quiet" = no snoring, low YAMNet breathing/gasp/snort scores and a level near an adaptive room noise floor. Digital silence (microphone taken by a call) never counts.
- Night report shows count, per analysed hour, longest pause and a time strip; the doctor PDF lists them. Stored as `pausesV1` (up to 300) and `pauseCountV1`; validated on import.
- Wellness wording only: not a diagnosis and not a measure of breathing. Not clinically validated.

## v1.0.0-rc.22 — More charts

- Night report: longest snoring episodes on the night's time axis, with whether an alarm settled them.
- Trends: 7-night rolling average on the score chart, a 5-week calendar of night scores, average score per weekday, a watch-effect summary (alarm success, no return within 10 min, series) with the path from snoring to quiet, and a nights × hours heatmap of the last 14 nights.
- All built from data already stored per night; unit tests for the new aggregations.

## v1.0.0-rc.21 — Settings

- Sensitivity as three plain choices (Retko / Srednje / Uvek) with what each trades off; watch vibration strength as Blago / Normalno / Jako with "Isprobaj na satu" next to it. Both drive the same stored settings as the Advanced-mode lists.
- Thresholds, analysis rate, custom alarm, experimental follow-ups and JSON/CSV export move to Advanced mode; the full ZIP backup stays in simple mode.
- Clip recording text no longer claims 10 clips per session (the limit is 40 stored clips).

## v1.0.0-rc.20 — Reports screen and storage

- Statistika: night navigator (previous / next, tap the date for the calendar) above the night report; trends and factor comparison shown directly in simple mode. Night summary text, dashboard tiles and calendar buttons move to Advanced mode.
- Storage: the live session and last error moved to their own small preferences file, so the periodic progress save no longer rewrites the whole history (up to 365 nights) every few seconds. Existing data migrates on first start; finishing a night after an interrupted save replaces rather than duplicates it.

## v1.0.0-rc.19 — Home screen redesign

- New home screen: date and greeting, one readiness line (ready / almost / setup needed) that opens the setup guide, large "Počni spavanje" button with the schedule underneath.
- Live session card only while monitoring; technical status lines, version and setup summary move to Advanced mode.
- Calmer visual system: 16 dp card radius, flat hero card, sentence-case section headings instead of uppercase labels.

## v1.0.0-rc.18 — Morning report redesign

- Night score 0–100 on a banded scale (Malo / Umereno / Mnogo): share of the analysed night with detected snoring, a quarter of the night = 100. Same 30 min / 80% coverage gate as the existing index.
- Night flow chart in 10-minute slices (detection frequency, not loudness) with alarm outcome markers; score-per-night trend with average; sleep stages redrawn as a step chart with snore dots.
- Night tags (alcohol, congestion, late meal, tiredness, nasal spray, nothing special) and a with/without comparison that uses only tagged nights and needs 3 nights on each side.
- Simple mode by default; diagnostics, reliability, hourly and detailed alarm analytics behind the Advanced mode switch.
- Steady snoring without a quiet gap alerts once after 8 s per unbroken run (cooldown still applies).
- Android 10+: warns when a call or another app silences the microphone and records silenced time per night.
- Refused starts enter the foreground first (no ForegroundServiceDidNotStartInTimeException); YAMNet download pinned by SHA-256.

## v1.0.0-rc.2 — Premium UI/UX Final Edition

- Native bottom navigation with icon indicators, ripple feedback and selection contrast; refined typography and night-monitor hero card.
- Cleaner empty state, morning metric cards, more readable alarm-response and analytic bars, expanded sleep chart labels and midpoint time.
- Buttons wrap with minimum touch targets; metric layouts respond to larger fonts. No detection, alarm timing or storage schema changes.
- Capture actual light/dark screenshots of all four screens in emulator CI for visual review. Physical-device visual verification remains required.

## v1.0.0-rc.1 — Release audit

- Recover interrupted sessions using last known durable observation instead of next app launch; check final history persistence.
- Compact JSON export and align bounded import limits (8 MiB statistics, 32 MiB ZIP expanded size); validate response timestamps inside session.
- Detect conflicting same-name audio on restore and clean partial new copies after failed copy; preserve existing files.
- Restore theme preference; reset manual watch confirmation on import. Recording opt-in is not silently enabled by backup.
- Surface stale monitoring status on main screen, guard service startup/finalization errors and backup concurrency.
- Document physical-device and signing release gates. Not yet stable 1.0.0.

## v0.14.0 — Production readiness

- Guided phone/watch setup, automatic Android readiness summary and explicit manual watch-test confirmation (expires after seven days or plan change).
- Renewable bounded wake lease while monitoring progresses, visible ongoing-status warning on watchdog stall, no automatic restart. Keep detector cadence unchanged; battery savings not yet measured.
- Harden recorder cleanup and finalization, service-level notification readiness check.
- APK identity report: package/version/certificate/digest. Signed workflow artifact naming and report; owner must configure private signing secrets.
- Tests for readiness, confirmation expiry and watchdog status.

## v0.13.0 — Personal AI

- Conservative conflict veto: a single highly similar opposite label can block threshold changes. Exclude identical reviewed pre-roll duplicates from calibration.
- Local Personal AI evaluation in Audio Library: leave-one-night-out validation on representative pre-alarm windows, with baseline vs personal confusion metrics, corrected/new errors and small-sample warnings.
- No automatic settings change or claim of continuous-night accuracy. Existing backup and audio format unchanged.
- Unit tests cover opposing labels, held-out nights, comparable counts and newly introduced errors.

## v0.12.0 — Sleep Insights

- Compare saved snore and notification markers by Health Connect phase within the common monitoring/sleep interval; unknown gaps and incomplete markers are explicit.
- Store bounded first-notification time and observational response outcome per completed series for new nights. Compare assessed settling by phase at first notification; no causal or clinical claims.
- Older sessions retain their existing data; sleep records are read on request and never added to the backup. New timestamped response data is part of SnoreGuard statistics.
- Tests for clipped overlaps, gaps, conflicting phases, incomplete observations and recorded response outcomes.

## v0.11.1 — Stability and UI polish

- Preserve per-tab scroll and expanded sections on recreation; restore the selected clip filter.
- Cache parsed completed history, skip hidden hourly/trend/history panels until expanded.
- Repair manual-test button state and prevent test/playback/analysis overlap; cancel stale audio analysis results and restore replay label.
- Theme-aware sleep timeline labels, flexible metric tiles and scrollable audio player.
- Add Android instrumentation smoke tests for tab navigation, expansion/recreation and explicit light/dark themes, plus separate emulator CI workflow.

## v0.11.0 — Premium UI refresh

- Compact home overview with four latest-night metric tiles and collapsed technical/test sections.
- Dark, light and system appearance settings; improved color contrast and card styling.
- Expandable sleep, hourly, trend, reliability and history sections; clip filters and compact recording cards.
- Direct review and local AI analysis actions from waveform player; preserve monitoring, history and recording formats.

## v0.10.7 — Local audio intelligence

- On-demand offline clip analysis: RMS/peak digital level, per-window snoring scores and maximum YAMNet scores for snoring, breathing, cough, speech, music and animals. Scores are not probabilities or calibrated loudness.
- User-reviewed false alarm categories, counts, CSV and full ZIP backup/restore. Notes and labels remain separate; clearing reviews clears categories.
- Balance reviewed negative examples across user-specified sources; no automatic labels and no new live classifier suppression rules.
- Bounded clip analysis on background thread, cancellation and monitoring guard.

## v0.10.6 — Smart alarm personalization

- Configurable maximum 1–3 notifications, 8/12/16/20-second spacing and 60/90/120/180-second cooldown between series starts. Existing default remains 3/16/60.
- Optional progressive alarm starts with one notification, increasing across ongoing detected snoring series within the selected maximum; resets after 30 seconds without detection.
- Manual test uses configured maximum and spacing, prevents overlap with night monitoring, and reports blocked/failed attempts. Watch vibration is not verified.
- Alarm configuration and planned series counts persisted per session; configuration included in backup/restore and comparison grouped by the actual configuration.

## v0.10.5 — Night reliability and diagnostics

- Independent worker watchdog for model startup, microphone, inference and storage stalls; one recorded incident per stalled phase until progress resumes.
- Distinguish submitted Android notifications, blocked attempts, exceptions and first-step failures. Do not infer watch delivery.
- Per-night reliability summary with battery state at startup, stop reason and coverage; shared session-store synchronization.
- Readiness now checks Android DND/power save and includes Xiaomi/Huawei Health checklist. No automatic microphone restart or system-setting changes.
- Acquire wake lock before model/profile startup and replace adaptive matching sort with a constant-space top-two scan.

## v0.10.4 — Alarm effectiveness and adaptive AI insights

- Pooled observed response over 7/30 calendar days, prior period comparison, separate groups by alert mode and smart follow-up configuration.
- Weighted time-to-return among measured returns; incomplete observations and 10-minute no-return follow-ups displayed separately.
- Session-level adaptation decision counters (not accuracy or confirmed false alarms), persisted in history and backup; adaptive switch included in settings backup.
- Fix response-record validation for up to two skipped follow-up notifications per three-step series.

## v0.10.3 — Night analytics and trends

- Native hourly rows show detections and posted notifications separately, with direct access to retained clips and their review actions.
- 7/30 calendar-day trends with weighted rates, comparison to the prior period, missing-day distinction and consistent coverage/sensitivity filters.
- Clip reviews in night analytics are restricted to the selected session. No watch-delivery or clinical claims.

## v0.10.2 — Experimental local adaptive detection

- Reviewed WAV clips now inform a bounded, similarity-based detection threshold on the next session. Two distinct matching examples are required; conflicting evidence uses the default threshold.
- Existing ZIP backups preserve the audio and labels needed to rebuild the profile. Disable adaptation or reset labels without deleting audio/notes.
- No model-weight retraining, cloud processing, or clinical validation. Only retained WAV clips are used; deleted clips no longer influence the next session.

# Changelog

## v0.10.1 — Readable night dashboard
- Replace dense analytics and response paragraphs with native summary tiles, response percentage ring, outcome rows, recurrence duration card and collapsible technical details.
- Display sub-0.1% positive-window fractions without implying zero detections; keep index definition and distinguish observed settling from verified watch vibration.
- Preserve storage, Health Connect, detector, alert behavior and PDF export. Show explicit missing-data states and sample sizes. No device screenshot validation yet.

## v0.10.0 — Health Connect sleep integration (Android 14+)
- User-requested read-only sleep session and stage data for a selected completed SnoreGuard night; source package shown, explicit record choice if multiple overlap.
- Local sleep timeline with detected events and posted notification markers at one-second resolution for new nights; bounded first 256 events and 128 notifications, independent full hourly totals. Missing and ambiguous stages remain unknown.
- No Huawei credentials, server, sleep data persistence, writes, or automatic stage-based alerts. Health Connect permission is optional and revocable. Actual Huawei/GT2 sync and Android permission UI require device validation.
- Tests for stage boundaries, gaps, overlap and bounded timestamps. Older sessions do not have precise markers.

## v0.9.2 — Direct clip playback and alarm-response timing
- Direct play button per WAV, and remove message competing with the review choices in the rating dialog.
- Show observed settling and sustained-quiet percentages over valid 60-second observations only.
- Track time from first posted alert and initial confirmed quiet to the first return, up to 10 minutes of quiet. Report interrupted observation separately; no invented timing for earlier nights.
- Include optional timing fields in JSON/ZIP and CSV and summary in PDF; preserve detector and alarm behavior.
- Deterministic recurrence, censoring and stale-frame tests. Huawei sleep integration not yet included.

## v0.9.1 — Night archive fixes
- Clarify missing hourly data and guard nullable history selection.

## v0.9.0 — Night-friendly navigation and history
- Four fixed tabs: monitoring, statistics, recordings, settings; live status remains visible.
- Last completed session summary, calendar selection (start date), multiple sessions on the same date, seven/30-day weighted trends.
- Hourly event and posted-notification timeline for new sessions only, including CSV and JSON/ZIP data.
- Local WAV waveform, playback/pause/seek, cleanup on leaving screen, no playback during recording.
- Retain the existing dark theme, all backup controls, settings, detection and alert behavior.
- Tests for weighted trends and bounded PCM peaks; no claim of Android-device visual validation or exact historical alarm timestamps.

## v0.8.1 — Observed alarm response and optional smart follow-ups
- Track 60 seconds after the first posted Android notification: 10 seconds of detected quiet within 30 seconds, recurrence, continuing detection, or inconclusive.
- Reject observation gaps above 2 seconds, stale buffered audio and interrupted/overlapping windows; test sessions do not enter history.
- Optional, off-by-default smart follow-ups only reduce later alerts after observed quiet; no increase in alert intensity, unchanged first alert and default mode.
- Include compact aggregate response counters in UI, JSON/ZIP, CSV and PDF; older sessions remain unmeasured.
- No proof of physical watch vibration, actual sleep, clinical efficacy or apnea detection.
- Deterministic unit tests for response and incomplete/stale observations.

## v0.8.0 — Advanced night analytics
- Descriptive snore index (rounded percentage of positive AI windows), analyzed time, events per analyzed hour and coverage.
- Suppress index below 30 minutes analyzed time or 80% coverage; compare up to seven qualifying nights with matching detector and sensitivity.
- Feedback summary of saved clips, excluding unsure/unreviewed clips from confirmation ratio; not model accuracy.
- Private, user-initiated PDF of up to seven completed sessions with hourly counts, coverage and clip review totals, no raw audio or notes.
- Preserve existing storage schema, detector and alarm behavior. Smart vibration and post-notification response analysis remain future work.
- Unit tests for normalization, invalid input, minimum data and review counts.

## v0.7.1 — Complete ZIP backups and verified signing workflow

- Versioned ZIP export/import with one statistics.json and manifest.json, plus private WAV recordings with notes and user review labels.
- Strict path whitelisting, entry-count/size limits, clip duration checks, ZIP CRC and SHA-256 hashes; no extracted files outside private staging.
- Merge imported completed-night history and existing WAV clips without overwriting old local recordings. Report skipped clips once 40-clip capacity is reached.
- Background execution of full backup operations and explicit consent for exporting private audio.
- Prepare opt-in manual signed-release GitHub Actions job, using 5 repository secrets, private temporary keystore, and certificate fingerprint verification.
- Do not commit signing keys; protect secrets; **stable release is not active until setup**.
- Test WAV signature validation, paths, checksums, and existing tests.

## v0.7.0 — Clip review and inference diagnostics
- Subjectively tag saved WAVs as snoring / false alarm / unsure / unreviewed.
- Attach an optional local 160-character note to each saved audio clip; preserve user reviews when more clips are stored.
- Export a separate CSV report with local clip timestamps, reviewed labels, notes, duration and filenames; no WAV audio in CSV.
- Extend per-session reliability metadata with maximum delay between consecutive AI classification completions and count of gaps over 5 seconds.
- Show metrics in the monitoring diagnostics and include them in the regular statistics CSV (blank for older sessions).
- Tests for stored-label compatibility and deterministic monotonic analysis-gap accounting.
- Does not claim self-training, improved clinical detection accuracy, proof of GT 2 vibration or automatic battery optimization.

## v0.6.2 — Start/stop detection test using the same button
- In the 90-second snore detection test, the original button changes to **Zaustavi test hrkanja**.
- Tapping it requests the existing microphone foreground service STOP action and shows **Zaustavljam test…**.
- Once stopped, the button returns to **Testiraj prepoznavanje hrkanja (90 s)**.
- The test button remains unavailable during normal night monitoring to prevent inadvertently stopping that session.
- Preserves all prior recording, stats import/export, watch notification and manual test functionality.

## v0.6.1 — Clearly labeled statistics export/import
- Move the data transfer panel to just below the current monitoring statistics; label JSON export/import and CSV spreadsheet export separately.
- JSON export includes completed sessions and settings. JSON import verifies input, deduplicates, merges and restores preferences on confirmation.
- Increase stored history and backup/import capacity from 30 to 365 completed nights.
- Increase import read cap from 500,000 to 1,000,000 characters; the importer enforces a 2 MB UTF-8 payload cap.
- Count only successfully retained imported sessions in confirmation status.
- Validate all 24 hourly counters in backup records, including custom daytime monitoring schedules.
- Prohibit a JSON export while monitoring is active, to avoid losing the unfinished current night in a backup.
- CSV remains export-only; audio WAV files are not included in JSON.

## v0.6.0 — Optional short WAV recordings, flexible hours and anytime microphone test
- Explicit opt-in for 3s pre-roll + 9s post-roll WAV excerpt recording after two distinct snoring events.
- Private on-device 16 kHz mono PCM storage; at most 10 clips per night, at least 20 min between starts and 40 total.
- Play, share via Android FileProvider and delete individual WAV clips or all clips after confirmation.
- Configure local allowed monitoring start/end via time picker (cross-midnight, daytime and 24-hour windows supported).
- Auto-stop when the allowed monitoring window ends; **do not** silently auto-start background mic services.
- 90-second live snoring detection test at any time, with own in-app status; test recordings do not pollute saved night history.
- Persist custom interval in JSON settings backup and capture events across all 24 possible clock hours.
- Add deterministic custom-schedule, time-label and WAV header tests.
- Preserve all legacy snore detection and GT 2 notification behaviour unless user changes settings.
- Audio clips excluded from JSON backup. Sleep-apnea diagnosis is not provided.

## v0.5.0 — Night timelines, comparisons and local backup
- Persist per-hour recognized distinct snore events for each new session (22:00–08:00).
- Graph one session by hour and compare up to seven completed nights with matching detector semantics.
- Export a CSV with 30-session history, count metrics, model metadata and available hourly counts.
- Export/import versioned JSON of completed sessions and settings via Android system file picker; validate input and merge by start/end timestamps.
- Keep all microphone inference and report creation offline, without storing raw sound.
- Unit tests for midnight hour ordering, CSV escaping and spreadsheet formula safety.
- Preserve historical records, but do not invent hourly data for versions older than 0.5.0.

## v0.4.0 — Configurable AI and night readiness
- Three persistent sensitivity profiles, keeping previous HIGH threshold by default.
- Gentle (1), Normal (2) and Strong (3) separate GT 2 notification series.
- Ready-for-bed checklist and quick links to application and battery settings.
- Frame heartbeat diagnostics, chosen threshold and reason for stopping a session.
- Additional unit tests for profile fallback and configurable alert bursts.
- No change in core offline YAMNet detection or medical claims.

## v0.3.4 — Selected SnoreGuard app logo
- Add approved sleeping pillow/face + green shield branding to Android launcher and app home header.
- Use `mipmap-nodpi/ic_launcher.webp` converted from the selected light-background icon.
- Bump to versionName 0.3.4 / versionCode 34 without altering snoring detection, notification timings or session history.

## v0.3.3 — Two short snores in 15 seconds
- Replace 3-of-5 full-second snore rule with distinct-event detection.
- Analyze 975 ms YAMNet windows every 250 ms, with 4,000 new and 11,600 overlapping PCM samples.
- Group overlapping positives within the same inhale; count a new event after >=1,250 ms between positive windows.
- Trigger after two distinct events within 15 s, subject to 60-second cooldown.
- Keep tested GT 2 alerts at 0/16/32 s; normal exhalation no longer cancels subsequent alerts immediately.
- Cancel pending alerts after >20 s without a positive classification, on STOP, or after night ends.
- Mark new sessions as breaths_v1 with hopMs=250 and preserve old statistics interpretation.
- Build version 0.3.3 (33), shown from installed package info.
- Add deterministic event-detector and sliding-window tests. Real overnight validation remains necessary.

## v0.3.2 — GT 2 alarm interval
- Separate alerts spaced 0/16/32 s; user confirmed three daytime watch vibrations.

## v0.3.1 — Visible installed version
- Show installed APK version in the home header.

## v0.3.0 — Burst alerts
- Three independent notifications, manual daytime test, cooldown, night mode, YAMNet model.

## v0.1.2
- Fix textAllCaps in Android XML.

## v0.1.1
- Fix Gradle Kotlin File and URL imports.

## v0.1.0
- First YAMNet microphone prototype.
