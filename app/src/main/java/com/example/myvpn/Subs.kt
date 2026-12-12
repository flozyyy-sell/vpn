package com.example.myvpn

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * One subscription: its URL, what the provider reported last time (title, traffic, expiry),
 * the servers it gave us and when we last refreshed it.
 *
 * [info] is the string produced by fetchSub: "title|used|total|expire".
 */
class SubEntry(
    val id: String,
    var url: String,
    var info: String,
    var links: MutableList<String>,
    var updated: Long
) {
    /** Title from the provider, or the host of the URL. */
    fun title(): String {
        val t = info.substringBefore("|").trim()
        if (t.isNotBlank()) return t
        return runCatching { URI(url).host }.getOrNull() ?: url
    }
}

object SubStore {
    fun newId(): String = java.util.UUID.randomUUID().toString().take(8)

    fun load(prefs: SharedPreferences): MutableList<SubEntry> {
        val out = mutableListOf<SubEntry>()
        val raw = prefs.getString("subs", null)
        if (raw != null) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ls = mutableListOf<String>()
                    val la = o.optJSONArray("links")
                    if (la != null) for (j in 0 until la.length()) ls.add(la.getString(j))
                    out.add(SubEntry(o.getString("id"), o.getString("url"), o.optString("info", ""), ls, o.optLong("updated", 0L)))
                }
            }
            return out
        }
        // Older versions kept a single subscription in three separate keys: move it over.
        val url = prefs.getString("subUrl", null)
        if (url != null) {
            val saved = prefs.getString("sub_links", "").orEmpty().lines().filter { it.isNotBlank() }.toMutableList()
            val all = prefs.getString("links", "").orEmpty().lines().filter { it.isNotBlank() }
            out.add(SubEntry(newId(), url, prefs.getString("info", "").orEmpty(), if (saved.isEmpty()) all.toMutableList() else saved, 0L))
            save(prefs, out)
            prefs.edit().remove("subUrl").remove("info").remove("sub_links").apply()
        }
        return out
    }

    fun save(prefs: SharedPreferences, subs: List<SubEntry>) {
        val arr = JSONArray()
        for (s in subs) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("url", s.url)
            o.put("info", s.info)
            o.put("updated", s.updated)
            val la = JSONArray()
            for (l in s.links) la.put(l)
            o.put("links", la)
            arr.put(o)
        }
        prefs.edit().putString("subs", arr.toString()).apply()
    }
}
