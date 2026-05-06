package com.fullthrottlediag.app.core.bt.oem.db

import android.content.Context
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/**
 * Singleton loader for the OEM PID database.
 *
 * Data sources (in priority order):
 *  1. OTA-downloaded DB stored in app internal files (if newer than bundled)
 *  2. Bundled `assets/oem/oem_pid_db.json` that ships with the APK
 *
 * Thread-safe via [AtomicReference]. OTA check is fail-open — if the
 * network call fails, the bundled DB is used.
 */
object OemPidDatabase {

    private const val ASSET_PATH = "oem/oem_pid_db.json"
    private const val OTA_FILENAME = "oem_pid_db_ota.json"
    private const val TAG = "OemPidDb"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val cachedDb = AtomicReference<OemPidDb?>(null)
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (cachedDb.get() != null) return

        val otaFile = File(context.filesDir, OTA_FILENAME)
        val otaDb = if (otaFile.exists()) tryParse(otaFile.readText()) else null
        val bundledDb = tryParseAsset(context)

        val db = pickNewer(otaDb, bundledDb) ?: return
        cachedDb.set(db)
        val totalCmds = db.vehicles.sumOf { it.commands.size }
        val totalSigs = db.vehicles.sumOf { v -> v.commands.sumOf { it.signals.size } }
        Timber.tag(TAG).i(
            "Loaded OEM PID DB v${db.version}: " +
            "${db.vehicles.size} vehicles, $totalCmds commands, $totalSigs signals" +
            if (otaDb != null && db === otaDb) " (OTA)" else " (bundled)"
        )
    }

    /**
     * Check the backend for a newer PID database. Call from a background
     * coroutine on session start. Fail-open: if anything goes wrong, the
     * current DB stays in place.
     *
     * @param apiBaseUrl e.g. "https://full-throttle-diag-app1-dev.up.railway.app/api/"
     */
    fun checkForUpdate(apiBaseUrl: String) {
        val ctx = appContext ?: return
        try {
            val manifestUrl = URL("${apiBaseUrl.trimEnd('/')}/../oem-pids/manifest")
            val conn = manifestUrl.openConnection() as HttpURLConnection
            conn.connectTimeout = 5_000
            conn.readTimeout = 5_000
            conn.requestMethod = "GET"
            if (conn.responseCode != 200) {
                conn.disconnect()
                return
            }
            val manifestJson = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            val manifest = json.decodeFromString<OtaManifest>(manifestJson)
            val currentVersion = cachedDb.get()?.version
            if (currentVersion != null && manifest.version == currentVersion) {
                Timber.tag(TAG).d("OTA check: DB is current (v${manifest.version})")
                return
            }

            val dbUrl = URL("${apiBaseUrl.trimEnd('/')}/../oem-pids/db")
            val dbConn = dbUrl.openConnection() as HttpURLConnection
            dbConn.connectTimeout = 10_000
            dbConn.readTimeout = 30_000
            dbConn.requestMethod = "GET"
            if (dbConn.responseCode != 200) {
                dbConn.disconnect()
                return
            }
            val dbJson = dbConn.inputStream.bufferedReader().readText()
            dbConn.disconnect()

            val newDb = tryParse(dbJson) ?: return
            File(ctx.filesDir, OTA_FILENAME).writeText(dbJson)
            cachedDb.set(newDb)
            Timber.tag(TAG).i("OTA update applied: v${newDb.version} (${newDb.vehicles.size} vehicles)")
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "OTA check failed (non-fatal)")
        }
    }

    private fun tryParse(raw: String): OemPidDb? = try {
        json.decodeFromString<OemPidDb>(raw)
    } catch (e: Exception) {
        Timber.tag(TAG).w(e, "Failed to parse OEM PID DB")
        null
    }

    private fun tryParseAsset(context: Context): OemPidDb? = try {
        val raw = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        json.decodeFromString<OemPidDb>(raw)
    } catch (e: Exception) {
        Timber.tag(TAG).e(e, "Failed to load bundled OEM PID DB")
        null
    }

    private fun pickNewer(a: OemPidDb?, b: OemPidDb?): OemPidDb? {
        if (a == null) return b
        if (b == null) return a
        return if (a.version >= b.version) a else b
    }

    @kotlinx.serialization.Serializable
    private data class OtaManifest(
        val version: String,
        val vehicleCount: Int = 0,
        val sha256: String = "",
        val sizeBytes: Int = 0,
    )

    /**
     * Lookup commands for a vehicle by make, model, and year.
     * Returns null if no match is found.
     *
     * Matching logic:
     *  1. Exact make+model (case-insensitive, hyphen/space normalised)
     *  2. Year within the vehicle's yearFrom..yearTo range (null = any year)
     *  3. Per-command year filters further narrow the returned set
     */
    fun lookup(make: String, model: String, year: Int): OemVehicleDef? {
        val db = cachedDb.get() ?: return null
        val normMake = normalise(make)
        val normModel = normalise(model)

        val vehicle = db.vehicles.firstOrNull { v ->
            normalise(v.make) == normMake && normalise(v.model) == normModel &&
                yearInRange(year, v.yearFrom, v.yearTo)
        } ?: db.vehicles.firstOrNull { v ->
            normalise(v.make) == normMake && modelFuzzyMatch(normModel, normalise(v.model)) &&
                yearInRange(year, v.yearFrom, v.yearTo)
        }

        if (vehicle == null) {
            Timber.tag(TAG).d("No DB match for make=$make model=$model year=$year")
            return null
        }

        val filteredCmds = vehicle.commands.filter { cmd ->
            yearInRange(year, cmd.yearFrom, cmd.yearTo)
        }

        if (filteredCmds.isEmpty()) {
            Timber.tag(TAG).d("DB match for $make $model but 0 commands for year=$year")
            return null
        }

        Timber.tag(TAG).i(
            "DB match: ${vehicle.make} ${vehicle.model} → " +
            "${filteredCmds.size} commands for year=$year"
        )
        return vehicle.copy(commands = filteredCmds)
    }

    fun version(): String? = cachedDb.get()?.version

    fun vehicleCount(): Int = cachedDb.get()?.vehicles?.size ?: 0

    private fun normalise(s: String): String =
        s.lowercase().replace(Regex("[\\s\\-_]+"), "")

    private fun modelFuzzyMatch(query: String, candidate: String): Boolean {
        if (query == candidate) return true
        if (candidate.contains(query) || query.contains(candidate)) return true
        return false
    }

    private fun yearInRange(year: Int, from: Int?, to: Int?): Boolean {
        if (from != null && year < from) return false
        if (to != null && year > to) return false
        return true
    }
}
