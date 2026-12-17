package com.hx.unimate

import org.json.JSONObject

data class Profile(
    val name: String,
    val degree: String,
    val semester: Int?,
    val section: String
) {

    // "MUHAMMAD HARIS ALI" -> "Muhammad Haris Ali"
    fun displayName(): String =
        name.lowercase()
            .split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    // "BS(CS)(Evening)" -> program "BSCS", shift "Evening"
    private fun splitDegree(): Pair<String, String> {
        val text = degree.trim()
        if (text.isEmpty()) return Pair("", "")

        val groups = Regex("\\(([^)]*)\\)").findAll(text)
            .map { it.groupValues[1].trim() }
            .toList()
        val base = text.substringBefore("(").trim()

        return when {
            groups.size >= 2 -> Pair(base + groups.dropLast(1).joinToString(""), groups.last())
            groups.size == 1 -> Pair(base + groups[0], "")
            else -> Pair(text, "")
        }
    }

    // Example: "BSCS 5A Evening"
    fun classLine(): String {
        val (program, shift) = splitDegree()
        val sem = (semester?.toString() ?: "") + section
        return listOf(program, sem, shift)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    fun toJson(): String = JSONObject()
        .put("name", name)
        .put("degree", degree)
        .put("semester", semester ?: JSONObject.NULL)
        .put("section", section)
        .toString()

    companion object {
        fun fromJson(json: String?): Profile? {
            if (json.isNullOrEmpty()) return null
            return try {
                val o = JSONObject(json)
                Profile(
                    name = o.optString("name", ""),
                    degree = o.optString("degree", ""),
                    semester = if (o.isNull("semester")) null else o.optInt("semester"),
                    section = o.optString("section", "")
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

object ClassInfoParser {

    /**
     * Reads a table (headers + rows as JSON) and returns:
     *  - semester = the highest semester number found
     *  - section  = the section that appears most often
     */
    fun fromTable(json: String): Pair<Int?, String> {
        return try {
            val obj = JSONObject(json)
            val headersArr = obj.getJSONArray("headers")
            val headers = (0 until headersArr.length())
                .map { headersArr.getString(it).lowercase() }

            val iSem = headers.indexOfFirst { it.contains("semester") }
            val iSec = headers.indexOfFirst { it.contains("section") }

            val rows = obj.getJSONArray("rows")
            val semesters = mutableListOf<Int>()
            val sections = mutableListOf<String>()

            for (r in 0 until rows.length()) {
                val cells = rows.getJSONArray(r)
                if (iSem in 0 until cells.length()) {
                    cells.getString(iSem).trim().toIntOrNull()?.let { semesters.add(it) }
                }
                if (iSec in 0 until cells.length()) {
                    cells.getString(iSec).trim().uppercase()
                        .takeIf { it.isNotEmpty() }
                        ?.let { sections.add(it) }
                }
            }

            val semester = semesters.maxOrNull()
            val section = sections.groupingBy { it }.eachCount()
                .maxByOrNull { it.value }?.key ?: ""

            Pair(semester, section)
        } catch (e: Exception) {
            Pair(null, "")
        }
    }
}