package com.hx.unimate

import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor

data class SubjectAttendance(
    val name: String,
    val section: String,
    val attended: Int?,
    val total: Int?,
    val portalPercent: String
) {
    val isValid get() = attended != null && total != null && total > 0
    val percent: Double? get() = if (isValid) attended!! * 100.0 / total!! else null
}

data class AttendanceSummary(
    val validCount: Int,
    val subjectCount: Int,
    val attended: Int,
    val total: Int
) {
    val overall: Double? get() = if (total > 0) attended * 100.0 / total else null
}

object AttendanceParser {

    // Change this if your university requires a different minimum
    const val REQUIRED_PERCENT = 75.0

    fun parse(json: String): List<SubjectAttendance> {
        return try {
            val obj = JSONObject(json)
            val headersArr = obj.getJSONArray("headers")
            val headers = (0 until headersArr.length())
                .map { headersArr.getString(it).lowercase() }

            fun idx(key: String, fallback: Int): Int {
                val i = headers.indexOfFirst { it.contains(key) }
                return if (i >= 0) i else fallback
            }

            val iName = idx("subject", 1)
            val iSection = idx("section", 2)
            val iAttended = idx("attendance", 4)
            val iTotal = idx("total", 5)
            val iPercent = idx("percent", 6)

            val rows = obj.getJSONArray("rows")
            (0 until rows.length()).map { r ->
                val cells = rows.getJSONArray(r)
                fun cell(i: Int) = if (i < cells.length()) cells.getString(i).trim() else ""

                SubjectAttendance(
                    name = cell(iName),
                    section = cell(iSection),
                    attended = cell(iAttended).toIntOrNull(),
                    total = cell(iTotal).toIntOrNull(),
                    portalPercent = cell(iPercent)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun summarize(subjects: List<SubjectAttendance>): AttendanceSummary {
        val valid = subjects.filter { it.isValid }
        return AttendanceSummary(
            validCount = valid.size,
            subjectCount = subjects.size,
            attended = valid.sumOf { it.attended!! },
            total = valid.sumOf { it.total!! }
        )
    }

    fun advice(attended: Int, total: Int, percent: Double): String {
        if (REQUIRED_PERCENT >= 100.0) return ""
        return if (percent >= REQUIRED_PERCENT) {
            val canMiss = floor(attended * 100.0 / REQUIRED_PERCENT - total).toInt()
            "You can miss $canMiss more lecture(s) and stay at ${REQUIRED_PERCENT.toInt()}%"
        } else {
            val need = ceil(
                (REQUIRED_PERCENT * total - 100.0 * attended) / (100.0 - REQUIRED_PERCENT)
            ).toInt()
            "Attend the next $need lecture(s) in a row to reach ${REQUIRED_PERCENT.toInt()}%"
        }
    }
}