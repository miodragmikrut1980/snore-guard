package rs.snoreguard.mvp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date

/** User feedback is a subjective label, NOT a medically confirmed diagnosis. */
enum class ClipLabel(val display: String) {
    UNREVIEWED("Nije ocenjen"),
    SNORE("Hrkanje"),
    FALSE_ALARM("Lažni alarm"),
    UNCERTAIN("Nisam siguran");

    companion object {
        fun fromStored(value: String?): ClipLabel =
            values().firstOrNull { it.name == value } ?: UNREVIEWED
    }
}

/** Optional user-confirmed source of a false alarm, separate from model scores. */
enum class FalseAlarmSource(val display: String) {
    UNSPECIFIED("Nije određeno"), BREATH("Disanje"), COUGH("Kašalj / grlo"),
    SPEECH("Govor"), MOVEMENT("Pokret / posteljina"), ENVIRONMENT("Okolina / uređaj"),
    ANIMAL("Kućni ljubimac"), OTHER("Drugi zvuk");
    companion object {
        fun fromStored(value: String?) = values().firstOrNull { it.name == value } ?: UNSPECIFIED
    }
}

/** Private on-device WAV snippets; never public until shared by the user. */
data class SnoreClip(
    val filename: String,
    val recordedAt: Long,
    val durationMs: Long,
    val bytes: Long,
    val label: ClipLabel = ClipLabel.UNREVIEWED,
    val note: String = "",
    val falseSource: FalseAlarmSource = FalseAlarmSource.UNSPECIFIED
)

/** Fully validated audio staged in an app-private temporary folder. */
data class StagedSnoreClip(val clip: SnoreClip, val file: File)
data class ClipMergeResult(val imported: Int, val alreadyPresent: Int, val skippedDueToLimit: Int)

class SnoreClipStore(context: Context) {
    private val prefs = context.getSharedPreferences("snoreguard_audio_clips", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "snore_clips")
    private val validFile = Regex("^snore_[0-9]{8}_[0-9]{6}_[a-f0-9]{32}\\.wav$")

    fun captureDiagnostics(): String = synchronized(lock) {
        "Sačuvano: ${prefs.getInt("capture_saved", 0)} • Preskočeno: ${prefs.getInt("capture_skipped", 0)} • Greške: ${prefs.getInt("capture_failed", 0)}"
    }

    fun recordCaptureOutcome(outcome: String) = synchronized(lock) {
        require(outcome in setOf("saved", "skipped", "failed"))
        val key = "capture_$outcome"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    private fun recoverPendingSave() {
        val name = prefs.getString("pending_capture", null) ?: return
        if (!validFile.matches(name)) return
        val file = File(dir, name)
        val array = try { JSONArray(prefs.getString("clips", "[]")) } catch (_: Exception) { return }
        if ((0 until array.length()).any { array.optJSONObject(it)?.optString("filename") == name }) {
            prefs.edit().remove("pending_capture").commit()
            return
        }
        val bytes = file.length()
        val samples = (bytes - 44L) / 2L
        val valid = file.isFile && bytes % 2L == 0L && samples in (SAMPLE_RATE * 2L)..(SAMPLE_RATE * 15L) &&
            runCatching {
                val header = ByteArray(44)
                java.io.DataInputStream(file.inputStream()).use { it.readFully(header) }
                header.contentEquals(wavHeader(samples.toInt()))
            }.getOrDefault(false)
        if (valid && array.length() < MAX_STORED_CLIPS) {
            array.put(JSONObject().put("filename", name)
                .put("recordedAt", prefs.getLong("pending_capture_at", file.lastModified()))
                .put("durationMs", samples * 1000L / SAMPLE_RATE).put("bytes", bytes))
            prefs.edit().putString("clips", array.toString()).remove("pending_capture").commit()
        } else if (!file.exists() || (!valid && file.delete())) {
            prefs.edit().remove("pending_capture").commit()
        }
    }

    fun list(): List<SnoreClip> = synchronized(lock) {
        recoverPendingSave()
        val array = try { JSONArray(prefs.getString("clips", "[]")) } catch (_: Exception) { JSONArray() }
        val clips = ArrayList<SnoreClip>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.optString("filename")
            if (!validFile.matches(name) || !File(dir, name).isFile) continue
            clips.add(
                SnoreClip(name, item.optLong("recordedAt"),
                    item.optLong("durationMs"), item.optLong("bytes"),
                    ClipLabel.fromStored(item.optString("label")),
                    item.optString("note").take(160),
                    if (ClipLabel.fromStored(item.optString("label")) == ClipLabel.FALSE_ALARM)
                        FalseAlarmSource.fromStored(item.optString("falseSource")) else FalseAlarmSource.UNSPECIFIED)
            )
        }
        clips.sortedByDescending { it.recordedAt }
    }

    /** Reject arbitrary paths and identifiers that are not present in local metadata. */
    fun fileFor(filename: String): File? = synchronized(lock) {
        if (!validFile.matches(filename)) return@synchronized null
        if (list().none { it.filename == filename }) return@synchronized null
        File(dir, filename).takeIf { it.isFile }
    }

    fun save(pcm: ShortArray, length: Int, recordedAt: Long): SnoreClip = synchronized(lock) {
        require(length in (SAMPLE_RATE * 2)..pcm.size) { "WAV snippet too short or invalid" }
        require(length <= SAMPLE_RATE * 15) { "WAV snippet exceeds the maximum" }
        check(dir.isDirectory || dir.mkdirs()) { "Cannot create private audio folder" }
        val datePart = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(recordedAt))
        val fileName = "snore_" + datePart + "_" +
            UUID.randomUUID().toString().replace("-", "") + ".wav"
        val previous = list()
        check(previous.count { it.label != ClipLabel.UNREVIEWED } < MAX_STORED_CLIPS) { "Sva mesta za snimke su zauzeta ocenjenim snimcima." }
        check(!prefs.contains("pending_capture")) { "Previous WAV recovery is pending; free a clip slot first" }
        val dest = File(dir, fileName)
        val temp = File(dir, fileName + ".tmp")
        try {
            FileOutputStream(temp).use { out ->
                out.write(wavHeader(length))
                val buffer = ByteArray(4096)
                var index = 0
                while (index < length) {
                    val n = minOf(buffer.size / 2, length - index)
                    for (i in 0 until n) {
                        val sample = pcm[index + i].toInt()
                        buffer[2 * i] = (sample and 0xFF).toByte()
                        buffer[2 * i + 1] = ((sample ushr 8) and 0xFF).toByte()
                    }
                    out.write(buffer, 0, n * 2)
                    index += n
                }
                out.fd.sync()
            }
            check(temp.length() == 44L + length * 2L) { "Incomplete WAV file" }
            val expectedHeader = wavHeader(length)
            val actualHeader = ByteArray(expectedHeader.size)
            java.io.DataInputStream(temp.inputStream()).use { it.readFully(actualHeader) }
            check(actualHeader.contentEquals(expectedHeader)) { "Invalid WAV header" }
            check(prefs.edit().putString("pending_capture", fileName)
                .putLong("pending_capture_at", recordedAt).commit()) { "Cannot journal WAV save" }
            check(temp.renameTo(dest)) { "Cannot finalize WAV file" }
            check(dest.isFile && dest.length() == 44L + length * 2L) { "Final WAV file is incomplete" }
            val newClip = SnoreClip(fileName, recordedAt, length * 1000L / SAMPLE_RATE, dest.length())
            val protected = previous.filter { it.label != ClipLabel.UNREVIEWED }
            val retained = (protected + (listOf(newClip) + previous.filter { it.label == ClipLabel.UNREVIEWED })
                .take(MAX_STORED_CLIPS - protected.size)).sortedByDescending { it.recordedAt }
            val array = JSONArray()
            for (clip in retained) {
                array.put(JSONObject().put("filename", clip.filename)
                    .put("recordedAt", clip.recordedAt)
                    .put("durationMs", clip.durationMs)
                    .put("bytes", clip.bytes)
                    .put("label", clip.label.name)
                    .put("note", clip.note).put("falseSource", clip.falseSource.name))
            }
            check(prefs.edit().putString("clips", array.toString()).remove("pending_capture").commit()) {
                "Cannot save clip metadata"
            }
            val keep = retained.map { it.filename }.toHashSet()
            for (old in previous) {
                if (old.filename !in keep) File(dir, old.filename).delete()
            }
            newClip
        } catch (e: Exception) {
            temp.delete()
            dest.delete()
            if (!dest.exists()) prefs.edit().remove("pending_capture").commit()
            throw e
        }
    }

    /**
     * Locally review an existing WAV. Labels calibrate the local detector; YAMNet weights are unchanged.
     * Unknown file names and path traversal attempts are rejected.
     */
    fun setReview(filename: String, label: ClipLabel, note: String, source: FalseAlarmSource? = null): Boolean = synchronized(lock) {
        if (!validFile.matches(filename)) return@synchronized false
        val clip = list().firstOrNull { it.filename == filename } ?: return@synchronized false
        val clean = note.trim().take(160)
        val array = try {
            JSONArray(prefs.getString("clips", "[]"))
        } catch (_: Exception) { return@synchronized false }
        var found = false
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("filename") == clip.filename) {
                item.put("label", label.name)
                item.put("note", clean)
                item.put("falseSource", if (label == ClipLabel.FALSE_ALARM)
                    (source ?: clip.falseSource).name else FalseAlarmSource.UNSPECIFIED.name)
                found = true
            }
        }
        found && prefs.edit().putString("clips", array.toString()).commit()
    }

    /** Reset feedback without deleting audio or notes. */
    fun clearReviews(): Boolean = synchronized(lock) {
        val array = try { JSONArray(prefs.getString("clips", "[]")) }
            catch (_: Exception) { return@synchronized false }
        for (i in 0 until array.length()) array.optJSONObject(i)?.put("label", ClipLabel.UNREVIEWED.name)
            ?.put("falseSource", FalseAlarmSource.UNSPECIFIED.name)
        prefs.edit().putString("clips", array.toString()).commit()
    }

    /** Review metadata only; no WAV data is exported by this method. */
    fun exportReviewsCsv(): String = synchronized(lock) {
        val header = listOf("recorded_local", "duration_seconds", "user_label",
            "user_note", "wav_filename", "size_bytes", "false_alarm_source")
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT)
        buildString {
            append(CsvCell.row(header)).append("\r\n")
            for (clip in list()) {
                append(CsvCell.row(listOf(
                    format.format(Date(clip.recordedAt)),
                    String.format(Locale.ROOT, "%.2f", clip.durationMs / 1000.0),
                    clip.label.name,
                    clip.note,
                    clip.filename,
                    clip.bytes.toString(),
                    clip.falseSource.name
                ))).append("\r\n")
            }
        }
    }

    /**
     * Merge a validated ZIP archive into free clip slots.
     * Existing WAVs and user reviews always take priority and are never overwritten.
     * A full collection causes incoming clips to be SKIPPED, not local clips removed.
     */
    fun importStaged(incoming: List<StagedSnoreClip>): ClipMergeResult = synchronized(lock) {
        require(incoming.size <= MAX_STORED_CLIPS) { "Previše WAV snimaka." }
        val existing = list()
        val byName = existing.associateBy { it.filename }
        val seen = HashSet<String>()
        var already = 0
        var skipped = 0
        val toCopy = ArrayList<StagedSnoreClip>()
        for (incomingClip in incoming.sortedByDescending { it.clip.recordedAt }) {
            val c = incomingClip.clip
            require(validFile.matches(c.filename) && seen.add(c.filename) &&
                incomingClip.file.isFile && incomingClip.file.length() == c.bytes) {
                "Neispravan ili dupliran WAV snimak."
            }
            if (c.filename in byName) {
                // Same identifier must not silently hide different audio.
                require(FullBackupArchive.digestFile(File(dir,c.filename)) ==
                    FullBackupArchive.digestFile(incomingClip.file)) { "Isto ime snimka, različit WAV sadržaj." }
                already++
            } else if (existing.size + toCopy.size >= MAX_STORED_CLIPS) {
                skipped++
            } else {
                check(!File(dir, c.filename).exists()) {
                    "Neidentifikovan WAV fajl sa istim imenom je već na uređaju."
                }
                toCopy.add(incomingClip)
            }
        }
        if (toCopy.isEmpty()) return@synchronized ClipMergeResult(0, already, skipped)
        check(dir.isDirectory || dir.mkdirs()) { "Ne mogu da otvorim WAV folder." }
        val copiedFiles = ArrayList<File>()
        try {
            for (candidate in toCopy) {
                val dest = File(dir, candidate.clip.filename)
                copiedFiles.add(dest)
                candidate.file.copyTo(dest, overwrite = false)
                check(dest.length() == candidate.clip.bytes) { "WAV fajl nije uspešno kopiran." }
            }
            val merged = (existing + toCopy.map { it.clip }).sortedByDescending { it.recordedAt }
            val array = JSONArray()
            for (clip in merged) {
                array.put(JSONObject()
                    .put("filename", clip.filename)
                    .put("recordedAt", clip.recordedAt)
                    .put("durationMs", clip.durationMs)
                    .put("bytes", clip.bytes)
                    .put("label", clip.label.name)
                    .put("note", clip.note).put("falseSource", clip.falseSource.name))
            }
            check(prefs.edit().putString("clips", array.toString()).commit()) {
                "Nije uspelo čuvanje WAV metapodataka."
            }
            ClipMergeResult(toCopy.size, already, skipped)
        } catch (e: Exception) {
            // A failed merge must never hide or replace previously saved audio.
            copiedFiles.forEach { it.delete() }
            throw e
        }
    }

    fun delete(filename: String): Boolean = synchronized(lock) {
        if (!validFile.matches(filename)) return@synchronized false
        val existing = list()
        if (existing.none { it.filename == filename }) return@synchronized false
        val updated = JSONArray()
        for (clip in existing.filterNot { it.filename == filename }) {
            updated.put(JSONObject().put("filename", clip.filename)
                .put("recordedAt", clip.recordedAt)
                .put("durationMs", clip.durationMs)
                .put("bytes", clip.bytes)
                .put("label", clip.label.name)
                .put("note", clip.note).put("falseSource", clip.falseSource.name))
        }
        // Remove the actual private WAV first. Never hide a file that failed to delete.
        val wav = File(dir, filename)
        if (wav.exists() && !wav.delete()) return@synchronized false
        prefs.edit().putString("clips", updated.toString()).commit()
    }

    fun deleteAll(): Boolean = synchronized(lock) {
        val existing = list()
        // Keep metadata if any sensitive WAV could not be removed.
        for (clip in existing) {
            val wav = File(dir, clip.filename)
            if (wav.exists() && !wav.delete()) return@synchronized false
        }
        prefs.edit().putString("clips", "[]").commit()
    }

    companion object {
        private val lock = Any()
        const val SAMPLE_RATE = 16_000
        const val MAX_STORED_CLIPS = 40

        /** 16-bit signed mono PCM, 16 kHz, little endian RIFF/WAVE. */
        fun wavHeader(samples: Int): ByteArray {
            require(samples in 0..240_000)
            val dataBytes = samples * 2
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray(Charsets.US_ASCII))
            h.putInt(36 + dataBytes)
            h.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            h.putInt(16)
            h.putShort(1.toShort())
            h.putShort(1.toShort())
            h.putInt(SAMPLE_RATE)
            h.putInt(SAMPLE_RATE * 2)
            h.putShort(2.toShort())
            h.putShort(16.toShort())
            h.put("data".toByteArray(Charsets.US_ASCII))
            h.putInt(dataBytes)
            return h.array()
        }
    }
}

/**
 * Single-threaded 3 s pre-roll + 9 s post-roll.
 * Only allocated if the user opted in to recording.
 */
class SnoreClipCapture(
    private val store: SnoreClipStore,
    private val enabled: Boolean,
    private val error: (String) -> Unit
) {
    private val ring = ShortArray(if (enabled) PRE_SAMPLES else 0)
    private var ringWrite = 0
    private var ringFilled = 0
    private var capture: ShortArray? = null
    private var captureLength = 0
    private var afterSamples = 0
    private var recordedAt = 0L
    private var savedThisSession = 0
    private var lastCaptureAt = -1L

    fun accept(samples: ShortArray, offset: Int, length: Int) {
        if (!enabled) return
        require(offset >= 0 && length >= 0 && offset + length <= samples.size)
        for (i in offset until offset + length) {
            val sample = samples[i]
            ring[ringWrite] = sample
            ringWrite = (ringWrite + 1) % ring.size
            if (ringFilled < ring.size) ringFilled++
            val active = capture
            if (active != null && afterSamples < POST_SAMPLES) {
                active[captureLength++] = sample
                afterSamples++
                if (afterSamples >= POST_SAMPLES) finish()
            }
        }
    }

    /** Called after two distinct snore events confirm an alert. */
    fun trigger(timestamp: Long = System.currentTimeMillis()) {
        if (!enabled) return
        if (capture != null || savedThisSession >= MAX_PER_SESSION ||
            (lastCaptureAt > 0L && timestamp - lastCaptureAt < MIN_CLIP_INTERVAL_MS)) {
            store.recordCaptureOutcome("skipped")
            return
        }
        lastCaptureAt = timestamp
        val buf = ShortArray(PRE_SAMPLES + POST_SAMPLES)
        val first = if (ringFilled == ring.size) ringWrite else 0
        for (i in 0 until ringFilled) buf[i] = ring[(first + i) % ring.size]
        captureLength = ringFilled
        afterSamples = 0
        recordedAt = timestamp
        capture = buf
    }

    fun close() {
        if (capture != null) finish()
    }

    private fun finish() {
        val buf = capture ?: return
        capture = null
        if (captureLength < SnoreClipStore.SAMPLE_RATE * 2) {
            store.recordCaptureOutcome("skipped")
            return
        }
        try {
            store.save(buf, captureLength, recordedAt)
            savedThisSession++
            store.recordCaptureOutcome("saved")
        } catch (ex: Exception) {
            store.recordCaptureOutcome("failed")
            error("Snimak nije sačuvan: " + (ex.message ?: "greška čuvanja"))
        }
    }

    companion object {
        const val PRE_SAMPLES = 3 * SnoreClipStore.SAMPLE_RATE
        const val POST_SAMPLES = 9 * SnoreClipStore.SAMPLE_RATE
        const val MAX_PER_SESSION = 40
        const val MIN_CLIP_INTERVAL_MS = 60 * 1000L
    }
}
