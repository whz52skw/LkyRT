package com.fj.lkyrt.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RunRecord(
    val ts: Long,
    val ok: Boolean,
    val reason: String,
    val elapsedMs: Long
)

object HistoryStore {
    private const val PREF = "lkyrt_store"
    private const val KEY = "history"
    private const val MAX = 50

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun all(ctx: Context): List<RunRecord> {
        val raw = prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RunRecord(
                    ts = o.optLong("ts"),
                    ok = o.optBoolean("ok"),
                    reason = o.optString("reason"),
                    elapsedMs = o.optLong("ms")
                )
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun add(ctx: Context, r: RunRecord) {
        val list = ArrayList(all(ctx))
        list.add(0, r)
        val cut = if (list.size > MAX) list.subList(0, MAX) else list
        val arr = JSONArray()
        cut.forEach {
            arr.put(
                JSONObject()
                    .put("ts", it.ts)
                    .put("ok", it.ok)
                    .put("reason", it.reason)
                    .put("ms", it.elapsedMs)
            )
        }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY).apply()
    }

    /** 运行开始前落一个标记：万一被内核崩溃带走，下次启动就能知道「上次没跑完」 */
    fun setInflight(ctx: Context, ts: Long) {
        prefs(ctx).edit().putLong("inflight", ts).apply()
    }

    fun clearInflight(ctx: Context) {
        prefs(ctx).edit().remove("inflight").apply()
    }

    fun takeInflight(ctx: Context): Long {
        val v = prefs(ctx).getLong("inflight", 0L)
        if (v > 0L) prefs(ctx).edit().remove("inflight").apply()
        return v
    }

    fun getBool(ctx: Context, key: String, def: Boolean): Boolean =
        prefs(ctx).getBoolean(key, def)

    fun setBool(ctx: Context, key: String, v: Boolean) =
        prefs(ctx).edit().putBoolean(key, v).apply()

    fun getInt(ctx: Context, key: String, def: Int): Int =
        prefs(ctx).getInt(key, def)

    fun setInt(ctx: Context, key: String, v: Int) =
        prefs(ctx).edit().putInt(key, v).apply()

    fun remove(ctx: Context, ts: Long) {
        try {
            val list = all(ctx).filter { it.ts != ts }
            save(ctx, list)
        } catch (_: Throwable) {
        }
    }

    private fun save(ctx: Context, list: List<RunRecord>) {
        try {
            val arr = JSONArray()
            list.forEach {
                arr.put(JSONObject().apply {
                    put("ts", it.ts)
                    put("ok", it.ok)
                    put("reason", it.reason)
                    put("ms", it.elapsedMs)
                })
            }
            prefs(ctx).edit().putString(KEY, arr.toString()).apply()
        } catch (_: Throwable) {
        }
    }
}