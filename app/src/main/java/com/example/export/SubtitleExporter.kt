package com.example.export

import android.content.Context
import android.net.Uri
import com.example.model.SubtitleSegment
import com.example.model.formatTimestampSrt
import com.example.model.formatTimestampVtt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SubtitleExporter {

    fun buildSrt(segments: List<SubtitleSegment>): String {
        val sorted = segments.sortedBy { it.startMs }
        return buildString {
            sorted.forEachIndexed { index, seg ->
                appendLine(index + 1)
                appendLine("${formatTimestampSrt(seg.startMs)} --> ${formatTimestampSrt(seg.endMs)}")
                appendLine(seg.textKu.trim())
                appendLine()
            }
        }.trimEnd() + "\n"
    }

    fun buildVtt(segments: List<SubtitleSegment>): String {
        val sorted = segments.sortedBy { it.startMs }
        return buildString {
            appendLine("WEBVTT")
            appendLine()
            sorted.forEachIndexed { index, seg ->
                appendLine("${index + 1}")
                appendLine("${formatTimestampVtt(seg.startMs)} --> ${formatTimestampVtt(seg.endMs)}")
                appendLine(seg.textKu.trim())
                appendLine()
            }
        }.trimEnd() + "\n"
    }

    suspend fun writeUtf8ToUri(
        context: Context,
        uri: Uri,
        content: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("نەتوانرا فایلەکە دروست بکرێت")
            out.use { stream ->
                // Write UTF-8 BOM for maximum player compatibility with Kurdish script
                stream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
        }
    }
}
