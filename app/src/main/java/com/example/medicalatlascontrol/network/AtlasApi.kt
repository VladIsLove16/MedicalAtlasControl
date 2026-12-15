package com.example.medicalatlascontrol.network

import android.os.SystemClock
import android.util.Log
import com.example.medicalatlascontrol.domain.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.ProtocolException
import java.net.URL
import java.util.UUID

data class AtlasStatus(val roomId: String, val roomName: String, val state: RunState,
                       val activeScenarioId: String?)
data class AtlasCatalog(val status: AtlasStatus, val scenarios: List<Scenario>)
data class AtlasAck(val state: RunState, val activeScenarioId: String?)
class AtlasHttpError(val code: Int) : IOException("HTTP " + code)
class AtlasTransportError(val route: String, val phase: String, cause: IOException) :
    IOException("HTTP $route: $phase", cause)

/** Synchronous transport; callers must use a background thread. */
class AtlasApi(private val endpoint: RoomEndpoint, private val code: String? = null) {
    init {
        require(ScenarioRules.validEndpoint(endpoint.host, endpoint.port.toString()))
        require(code == null || code.length == 6 && code.all { it in '0'..'9' })
        // Only private IPv4 / link-local LAN addresses for the teaching debug transport.
        val octets = endpoint.host.split('.').map { it.toInt() }
        require(octets[0] == 10 || octets[0] == 192 && octets[1] == 168 ||
            octets[0] == 172 && octets[1] in 16..31 ||
            octets[0] == 169 && octets[1] == 254) { "Private LAN IPv4 required" }
    }

    private fun request(path: String, body: JSONObject? = null): JSONObject {
        return try {
            requestOnce(path, body)
        } catch (e: AtlasTransportError) {
            // GET is read-only. Retry a transient transport failure once, never HTTP 401/429
            // or a malformed response. Commands are never retried at application level.
            if (body != null || e.cause is ProtocolException) throw e
            Log.w("AtlasHttp", "GET $path: one transport retry")
            requestOnce(path, null)
        }
    }

    private fun requestOnce(path: String, body: JSONObject?): JSONObject {
        val method = if (body == null) "GET" else "POST"
        val start = SystemClock.elapsedRealtime()
        var phase = "connect/headers"
        var responseStatus = 0
        Log.i("AtlasHttp", "$method $path begin")
        val conn = URL("http", endpoint.host, endpoint.port, "/api/v1/" + path)
            .openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 4000
            conn.readTimeout = 5000
            conn.useCaches = false
            conn.requestMethod = method
            // Unity handles exactly one request per TCP connection.
            conn.setRequestProperty("Connection", "close")
            conn.setRequestProperty("Accept", "application/json")
            if (path != "scenarios") conn.setRequestProperty("X-Atlas-Code", requireNotNull(code))
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                phase = "send body"
                conn.outputStream.use { it.write(bytes) }
            }
            phase = "response headers"
            val status = conn.responseCode
            responseStatus = status
            Log.i("AtlasHttp", "$method $path status=$status elapsedMs=${SystemClock.elapsedRealtime() - start}")
            if (status !in 200..299) throw AtlasHttpError(status)
            phase = "response body"
            val bytes = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(out.size() + n <= 1024 * 1024) { "Response too large" }
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            val expected = conn.contentLength
            if (expected >= 0 && expected != bytes.size) throw java.io.EOFException("Incomplete response")
            phase = "JSON"
            val result = JSONObject(String(bytes, Charsets.UTF_8))
            Log.i("AtlasHttp", "$method $path complete bytes=${bytes.size} elapsedMs=${SystemClock.elapsedRealtime() - start}")
            return result
        } catch (e: IOException) {
            Log.w("AtlasHttp", "$method $path failed phase=$phase status=$responseStatus type=${e.javaClass.simpleName} elapsedMs=${SystemClock.elapsedRealtime() - start}")
            if (e is AtlasHttpError) throw e
            throw AtlasTransportError(path, phase, e)
        } catch (e: Exception) {
            Log.w("AtlasHttp", "$method $path failed phase=$phase status=$responseStatus type=${e.javaClass.simpleName}")
            throw e
        } finally {
            conn.disconnect()
        }
    }

    fun status(): AtlasStatus {
        val json = request("status")
        val id = room(json)
        val state = RunState.valueOf(json.getString("state"))
        val active = nullableId(json, "activeScenarioId")
        require(state == RunState.Ready && active == null ||
            state != RunState.Ready && active != null)
        return AtlasStatus(id, json.getString("roomName").also { require(it.isNotBlank()) }, state, active)
    }

    fun load(expectedRoomId: String? = null): AtlasCatalog {
        val status = status()
        if (expectedRoomId != null) require(status.roomId == expectedRoomId)
        val scenarios = catalog(status.roomId)
        require(status.activeScenarioId == null || scenarios.any { it.id == status.activeScenarioId })
        return AtlasCatalog(status, scenarios)
    }

    /** Read-only LAN catalog; no pairing credential is sent or required. */
    fun catalog(expectedRoomId: String): List<Scenario> {
        val json = request("scenarios")
        require(room(json) == expectedRoomId)
        val items = json.getJSONArray("scenarios")
        require(items.length() <= 1000)
        val scenarios = (0 until items.length()).map { i ->
            val item = items.getJSONObject(i)
            val events = item.getJSONArray("events")
            val allowed = (0 until events.length()).map { n ->
                ScenarioEvent.valueOf(events.getString(n)).also { require(it in trainingEvents) }
            }.distinct()
            Scenario(item.getString("id").also { require(it.isNotBlank()) },
                item.getString("title").also { require(it.isNotBlank()) },
                item.getString("description"), item.getString("icon"), allowed)
        }
        require(scenarios.map { it.id }.distinct().size == scenarios.size)
        return scenarios
    }

    fun command(roomId: String, scenarioId: String, event: ScenarioEvent,
                previous: RunState): AtlasAck {
        val requestId = UUID.randomUUID().toString()
        val body = JSONObject().put("requestId", requestId).put("roomId", roomId)
            .put("scenarioId", scenarioId).put("event", event.name)
        // No application-level retry: the outcome of an interrupted POST is unknown.
        val json = request("commands", body)
        require(room(json) == roomId && json.getString("requestId") == requestId)
        require(json.get("accepted") == true)
        val state = RunState.valueOf(json.getString("state"))
        val active = nullableId(json, "activeScenarioId")
        require(active == scenarioId && state == ScenarioRules.next(previous, event))
        return AtlasAck(state, active)
    }

    private fun room(json: JSONObject): String {
        require(json.getInt("protocolVersion") == 1)
        return json.getString("roomId").also { require(UUID.fromString(it).toString().equals(it, true)) }
    }

    private fun nullableId(json: JSONObject, field: String): String? {
        require(json.has(field))
        return if (json.isNull(field)) null else json.getString(field).also { require(it.isNotBlank()) }
    }

    companion object {
        private val trainingEvents = setOf(ScenarioEvent.VesselDamage, ScenarioEvent.BloodPressureIncrease,
            ScenarioEvent.BloodPressureDecrease, ScenarioEvent.Arrhythmia)
    }
}
