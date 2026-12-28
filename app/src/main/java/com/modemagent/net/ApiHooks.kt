package com.modemagent.net

import org.json.JSONObject

/**
 * Domain handlers for the full-remote dashboard API. Every handler receives
 * `(action, body)` and returns an HTTP response; routes in [HttpRouter] map
 * request paths/methods onto these hooks. Defaults answer 503 so tests or
 * partial wiring stay safe (same contract as the legacy APN/band callbacks).
 */
class ApiHooks(
    val service: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Layanan") },
    val network: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Jaringan") },
    val tethering: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Tethering") },
    val stb: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("STB") },
    val adb: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("ADB") },
    val power: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Baterai") },
    val notifications: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Notifikasi") },
    val security: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Keamanan") },
    val update: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Pembaruan") },
    val doctor: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Doctor") },
    val system: (String, JSONObject) -> HttpRouter.Resp = { _, _ -> unavailable("Sistem") }
) {
    companion object {
        fun unavailable(domain: String): HttpRouter.Resp =
            HttpRouter.Resp(503, JSONObject().put("ok", false).put("error", "$domain tidak tersedia").toString())
    }
}

/** Shared response builders for API handlers. */
internal object ApiResp {
    fun error(code: Int, message: String): HttpRouter.Resp =
        HttpRouter.Resp(code, JSONObject().put("ok", false).put("error", message).toString())

    fun ok(body: JSONObject = JSONObject()): HttpRouter.Resp =
        HttpRouter.Resp(200, body.put("ok", true).toString())

    fun status(code: Int, body: JSONObject): HttpRouter.Resp =
        HttpRouter.Resp(code, body.put("ok", true).toString())

    fun fail(code: Int, message: String, body: JSONObject = JSONObject()): HttpRouter.Resp =
        HttpRouter.Resp(code, body.put("ok", false).put("error", message).toString())
}

/** Dilempar di dalam transform config/handler untuk membatalkan aksi dengan respons API tertentu. */
internal class ApiActionException(val code: Int, message: String) : RuntimeException(message)
