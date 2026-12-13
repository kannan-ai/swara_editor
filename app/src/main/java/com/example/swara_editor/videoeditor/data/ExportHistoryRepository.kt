package com.example.swara_editor.videoeditor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ExportRecord(
    val id: String,
    val fileName: String,
    val resolutionLabel: String,
    val durationMs: Long,
    val exportDateMs: Long,
    val status: String,
    val fileSizeFormatted: String,
    val outputUriString: String? = null
)

class ExportHistoryRepository(context: Context) {
    private val prefs = context.getSharedPreferences("swara_export_history", Context.MODE_PRIVATE)

    fun getExportHistory(): List<ExportRecord> {
        val jsonStr = prefs.getString("export_history_json", "[]") ?: "[]"
        val records = mutableListOf<ExportRecord>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val uriStr = obj.optString("outputUriString", "")
                records.add(
                    ExportRecord(
                        id = obj.optString("id", ""),
                        fileName = obj.optString("fileName", "Export"),
                        resolutionLabel = obj.optString("resolutionLabel", "1080p"),
                        durationMs = obj.optLong("durationMs", 0L),
                        exportDateMs = obj.optLong("exportDateMs", System.currentTimeMillis()),
                        status = obj.optString("status", "Completed"),
                        fileSizeFormatted = obj.optString("fileSizeFormatted", "0 MB"),
                        outputUriString = uriStr.ifBlank { null }
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return records.sortedByDescending { it.exportDateMs }
    }

    fun addRecord(record: ExportRecord) {
        val current = getExportHistory().toMutableList()
        current.removeAll { it.id == record.id }
        current.add(0, record)

        val trimmed = current.take(30)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("fileName", item.fileName)
                put("resolutionLabel", item.resolutionLabel)
                put("durationMs", item.durationMs)
                put("exportDateMs", item.exportDateMs)
                put("status", item.status)
                put("fileSizeFormatted", item.fileSizeFormatted)
                put("outputUriString", item.outputUriString ?: "")
            })
        }
        prefs.edit().putString("export_history_json", arr.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().remove("export_history_json").apply()
    }
}
