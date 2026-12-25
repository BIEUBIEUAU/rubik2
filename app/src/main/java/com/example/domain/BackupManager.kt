package com.example.domain

import com.example.data.CUBE_3X3_CODE
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.data.VideoStatus
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

    fun exportToJson(solves: List<SolveRecord>): String {
        val arr = JSONArray()
        for (s in solves.sortedBy { it.timestampMillis }) {
            val obj = JSONObject()
            obj.put("id", s.id)
            obj.put("solveNumber", s.solveNumber)
            obj.put("cubeType", CUBE_3X3_CODE)
            obj.put("rawDurationMillis", s.rawDurationMillis)
            obj.put("rawDurationNanos", s.rawDurationNanos)
            obj.put("penalty", s.penalty)
            obj.put("scramble", s.scramble)
            obj.put("timestampMillis", s.timestampMillis)
            obj.put("isPersonalBest", s.isPersonalBest)
            obj.put("previousBestMillis", s.previousBestMillis ?: JSONObject.NULL)
            obj.put("notes", s.notes)
            obj.put("videoPath", s.videoPath ?: JSONObject.NULL)
            obj.put("videoTitle", s.videoTitle ?: JSONObject.NULL)
            obj.put("videoSizeBytes", s.videoSizeBytes)
            obj.put("videoDurationMillis", s.videoDurationMillis)
            obj.put("videoQuality", s.videoQuality ?: JSONObject.NULL)
            obj.put("videoStatus", s.videoStatus)
            obj.put("mediaStoreUri", s.mediaStoreUri ?: JSONObject.NULL)
            arr.put(obj)
        }
        val root = JSONObject()
        root.put("app", "Rubik Timer Pro 3x3")
        root.put("schemaVersion", 2)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("totalSolves", solves.size)
        root.put("solves", arr)
        return root.toString(2)
    }

    fun exportToCsv(solves: List<SolveRecord>): String {
        val sb = StringBuilder()
        sb.appendLine("STT,ThoiGian(ms),ThoiGianHienThi,TrangThai,KyLuc,NgayGio,Scramble,GhiChu,VideoPath")
        solves.sortedBy { it.timestampMillis }.forEachIndexed { idx, s ->
            val fields = listOf(
                (if (s.solveNumber > 0) s.solveNumber else idx + 1).toString(),
                s.rawDurationMillis.toString(),
                TimeFormatter.formatSolve(s),
                s.penalty,
                if (s.isPersonalBest) "PB" else "",
                TimeFormatter.formatDateTime(s.timestampMillis),
                s.scramble,
                s.notes,
                s.videoPath ?: "",
            )
            sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun parseJsonBackup(jsonText: String): Result<List<SolveRecord>> {
        return runCatching {
            val root = JSONObject(jsonText)
            val arr = root.getJSONArray("solves")
            val list = ArrayList<SolveRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val rawMs = o.getLong("rawDurationMillis")
                if (rawMs <= 0L) continue
                val rawNs = o.optLong("rawDurationNanos", rawMs * 1_000_000L)
                val videoPath = if (o.isNull("videoPath")) null else o.optString("videoPath").takeIf { it.isNotBlank() }
                val videoTitle = if (o.isNull("videoTitle")) null else o.optString("videoTitle").takeIf { it.isNotBlank() }
                val videoQuality = if (o.isNull("videoQuality")) null else o.optString("videoQuality").takeIf { it.isNotBlank() }
                val mediaUri = if (o.isNull("mediaStoreUri")) null else o.optString("mediaStoreUri").takeIf { it.isNotBlank() }
                list.add(
                    SolveRecord(
                        cubeType = CUBE_3X3_CODE,
                        rawDurationMillis = rawMs,
                        rawDurationNanos = rawNs,
                        penalty = PenaltyType.fromCode(o.optString("penalty", PenaltyType.NONE.code)).code,
                        scramble = o.optString("scramble", ""),
                        timestampMillis = o.getLong("timestampMillis"),
                        isPersonalBest = o.optBoolean("isPersonalBest", false),
                        previousBestMillis = if (o.isNull("previousBestMillis")) null else o.optLong("previousBestMillis"),
                        videoPath = videoPath,
                        videoTitle = videoTitle,
                        videoSizeBytes = o.optLong("videoSizeBytes", 0L),
                        videoDurationMillis = o.optLong("videoDurationMillis", 0L),
                        videoQuality = videoQuality,
                        videoStatus = if (videoPath != null) {
                            VideoStatus.fromCode(o.optString("videoStatus", VideoStatus.SAVED.code)).code
                        } else VideoStatus.NONE.code,
                        mediaStoreUri = mediaUri,
                        notes = o.optString("notes", ""),
                        solveNumber = o.optInt("solveNumber", i + 1),
                    )
                )
            }
            list
        }
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        return if (clean.contains(",") || clean.contains("\"")) "\"$clean\"" else clean
    }
}
