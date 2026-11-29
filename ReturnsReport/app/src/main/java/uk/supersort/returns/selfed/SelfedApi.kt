package uk.supersort.returns.selfed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class RoutePoint(val lat: Double, val lon: Double, val phase: String, val segmentStart: Boolean)

data class SelfedShift(
    val uuid: String,
    val providerName: String,
    val startedAt: Instant,
    val endedAt: Instant?,
    val workedSeconds: Long,
    val breakSeconds: Long,
    val route: List<RoutePoint>,
)

class ApiException(val code: String, message: String) : Exception(message)

/** Tokens live in memory only; they are not written to disk. */
class SelfedSession(val accessToken: String, val refreshToken: String, val username: String)

/**
 * Client for the SelfED backend (https://supersort.uk/self-employed-driver/api/v1).
 * Uses the driver's own SelfED username + password; no app secret is involved.
 */
object SelfedApi {
    private const val BASE = "https://supersort.uk/self-employed-driver/api/v1"

    suspend fun login(username: String, password: String): SelfedSession {
        val data = call("POST", "/auth/login", JSONObject().put("username", username).put("password", password), null)
        val t = data.getJSONObject("tokens")
        return SelfedSession(t.getString("access_token"), t.getString("refresh_token"), username)
    }

    suspend fun refresh(s: SelfedSession): SelfedSession {
        val data = call("POST", "/auth/refresh", JSONObject().put("refresh_token", s.refreshToken), null)
        val t = data.optJSONObject("tokens") ?: data
        return SelfedSession(t.getString("access_token"), t.getString("refresh_token"), s.username)
    }

    /** Latest Amazon DSP shift started today (UK time), with its route, or null if none. */
    suspend fun todaysDspShift(s: SelfedSession): SelfedShift? {
        val today = LocalDate.now(ZoneId.of("Europe/London")).toString()
        val list = call("GET", "/shifts?period=daily&anchor=$today&limit=50", null, s.accessToken)
            .getJSONArray("shifts")
        val shift = list.objects().firstOrNull { isDsp(it) } ?: return null
        val uuid = shift.getString("uuid")
        val detail = call("GET", "/shifts/${URLEncoder.encode(uuid, "UTF-8")}", null, s.accessToken)
        val d = detail.getJSONObject("shift")
        val pts = detail.optJSONArray("route_points")?.objects()?.map {
            RoutePoint(
                it.getDouble("latitude"), it.getDouble("longitude"),
                it.optString("phase", "work"), it.optBoolean("segment_start", false),
            )
        } ?: emptyList()
        return SelfedShift(
            uuid = uuid,
            providerName = d.optJSONObject("provider")?.optString("name").takeUnless { it.isNullOrBlank() }
                ?: d.optString("provider_name_snapshot", "Amazon DSP"),
            startedAt = Instant.parse(d.getString("started_at")),
            endedAt = d.optString("ended_at", "").takeIf { it.isNotBlank() && it != "null" }?.let(Instant::parse),
            workedSeconds = d.optLong("worked_seconds", d.optLong("duration_seconds", 0)),
            breakSeconds = d.optLong("break_seconds", 0),
            route = pts,
        )
    }

    private fun isDsp(o: JSONObject): Boolean =
        !o.isNull("dsp") && o.has("dsp") ||
            (o.optJSONObject("provider")?.optString("name") ?: o.optString("provider_name_snapshot")).contains("amazon dsp", true)

    private suspend fun call(method: String, path: String, body: JSONObject?, token: String?): JSONObject =
        withContext(Dispatchers.IO) {
            val c = URL(BASE + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.setRequestProperty("Accept", "application/json")
                token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                    ?: throw ApiException("bad_response", "Unexpected response (${c.responseCode})")
                if (json.optBoolean("ok")) json.getJSONObject("data")
                else {
                    val e = json.optJSONObject("error")
                    throw ApiException(e?.optString("code") ?: "error", e?.optString("message") ?: "Request failed")
                }
            } finally {
                c.disconnect()
            }
        }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
