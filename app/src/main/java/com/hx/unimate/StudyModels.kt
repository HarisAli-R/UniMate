package com.hx.unimate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class StudyTask(
    val id: Long,
    val title: String,
    val subject: String,
    val date: String,          // yyyy-MM-dd
    val timeMinutes: Int,      // minutes since midnight, -1 = no reminder
    val durationMin: Int,
    val tone: Int,
    val done: Boolean
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("subject", subject)
        .put("date", date)
        .put("time", timeMinutes)
        .put("duration", durationMin)
        .put("tone", tone)
        .put("done", done)

    companion object {
        fun fromJson(o: JSONObject) = StudyTask(
            id = o.getLong("id"),
            title = o.optString("title"),
            subject = o.optString("subject"),
            date = o.optString("date"),
            timeMinutes = o.optInt("time", -1),
            durationMin = o.optInt("duration", 60),
            tone = o.optInt("tone", 0),
            done = o.optBoolean("done", false)
        )
    }
}

object StudyDates {

    private fun fmt() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun keyOf(cal: Calendar): String = fmt().format(cal.time)

    fun keyOf(millis: Long): String = fmt().format(Date(millis))

    fun parse(dayKey: String): Calendar? = try {
        val c = Calendar.getInstance()
        c.time = fmt().parse(dayKey)!!
        c
    } catch (e: Exception) {
        null
    }

    fun addDays(dayKey: String, days: Int): String {
        val c = parse(dayKey) ?: return dayKey
        c.add(Calendar.DAY_OF_MONTH, days)
        return keyOf(c)
    }

    // Monday of the week that contains the given day
    fun weekStartKey(cal: Calendar): String {
        val c = cal.clone() as Calendar
        val diff = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7   // Monday = 0
        c.add(Calendar.DAY_OF_MONTH, -diff)
        return keyOf(c)
    }

    // 90 -> "1h 30m"
    fun duration(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    // 1110 -> "6:30 PM"
    fun clock(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
    }
}

// Tasks are saved on the phone, separately for each ARID number
object StudyStore {

    private const val FILE = "unimate_study"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun storeKey(context: Context) =
        "tasks_" + (SecureStore.getArid(context) ?: "guest")

    fun load(context: Context): MutableList<StudyTask> {
        val raw = prefs(context).getString(storeKey(context), null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { StudyTask.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun save(context: Context, tasks: List<StudyTask>) {
        val arr = JSONArray()
        tasks.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(storeKey(context), arr.toString()).apply()
    }
}