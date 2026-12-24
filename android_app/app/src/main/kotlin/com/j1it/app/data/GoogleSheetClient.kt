package com.j1it.app.data

import android.util.Xml
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

object GoogleSheetClient {
  const val DEFAULT_SHEET_URL =
    "https://docs.google.com/spreadsheets/d/1cXZt03xUlGxbO-nwLHLB9tmHmsi5JKwNCzjEp_MQURI/edit?gid=0#gid=0"

  private val SHEET_ID_REGEX = Regex("""/spreadsheets/d/([a-zA-Z0-9-_]+)""")
  private val GID_REGEX = Regex("""[?#&]gid=(\d+)""")

  fun isGoogleSheetUrl(url: String): Boolean =
    url.contains("docs.google.com/spreadsheets", ignoreCase = true)

  fun toXlsxExportUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    val idMatch = SHEET_ID_REGEX.find(trimmed) ?: return null
    val sheetId = idMatch.groupValues[1]
    val gid = GID_REGEX.find(trimmed)?.groupValues?.get(1) ?: "0"
    return "https://docs.google.com/spreadsheets/d/$sheetId/export?format=xlsx&gid=$gid"
  }

  fun toCsvExportUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    val idMatch = SHEET_ID_REGEX.find(trimmed) ?: return null
    val sheetId = idMatch.groupValues[1]
    val gid = GID_REGEX.find(trimmed)?.groupValues?.get(1) ?: "0"
    return "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv&gid=$gid"
  }

  /**
   * Downloads the Google Sheet as XLSX so cell hyperlinks (like TikTok review links)
   * are preserved, and converts it into CSV for `rust_core`. Falls back to plain CSV if needed.
   */
  suspend fun fetchCsv(rawSheetUrl: String): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val xlsxUrl = toXlsxExportUrl(rawSheetUrl)
        ?: error("Link không đúng định dạng Google Sheets")

      val xlsxBytes = runCatching { downloadBytes(xlsxUrl) }.getOrNull()
      if (xlsxBytes != null && xlsxBytes.size > 4 && xlsxBytes[0] == 'P'.code.toByte()) {
        val parsed = parseXlsxToCsv(xlsxBytes)
        if (!parsed.isNullOrBlank()) {
          return@runCatching parsed
        }
      }

      val csvUrl = toCsvExportUrl(rawSheetUrl)!!
      val csvBytes = downloadBytes(csvUrl)
      val body = csvBytes.toString(Charsets.UTF_8)
      if (body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)) {
        error("Sheet đang đặt chế độ riêng tư. Hãy chia sẻ công khai (Viewer) để app đọc được.")
      }
      body
    }
  }

  private fun downloadBytes(targetUrl: String): ByteArray {
    val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      instanceFollowRedirects = true
      connectTimeout = 8000
      readTimeout = 15000
      setRequestProperty("User-Agent", "Mozilla/5.0 (Android) J1IT/1.0")
    }
    try {
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
      if (code !in 200..299) {
        error("Không tải được Sheet (HTTP $code). Hãy bật quyền 'Ai có đường liên kết đều có thể xem'.")
      }
      return bytes
    } finally {
      conn.disconnect()
    }
  }

  private fun parseXlsxToCsv(xlsxBytes: ByteArray): String? {
    var sharedStringsXml: ByteArray? = null
    var sheetXml: ByteArray? = null
    var relsXml: ByteArray? = null

    ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        when (entry.name) {
          "xl/sharedStrings.xml" -> sharedStringsXml = zis.readBytes()
          "xl/worksheets/sheet1.xml" -> sheetXml = zis.readBytes()
          "xl/worksheets/_rels/sheet1.xml.rels" -> relsXml = zis.readBytes()
        }
        entry = zis.nextEntry
      }
    }

    val sheetBytes = sheetXml ?: return null
    val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
    val rels = relsXml?.let { parseRelationships(it) } ?: emptyMap()

    val cells = mutableMapOf<Pair<Int, Int>, String>()
    val hyperlinks = mutableMapOf<Pair<Int, Int>, String>()
    var maxRow = 0
    var maxCol = 0

    val parser = Xml.newPullParser().apply {
      setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      setInput(ByteArrayInputStream(sheetBytes), "UTF-8")
    }

    var currentRef: String? = null
    var currentType: String? = null
    var inValue = false
    var inInlineText = false
    val valueBuf = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> when (parser.name) {
          "c" -> {
            currentRef = parser.getAttributeValue(null, "r")
            currentType = parser.getAttributeValue(null, "t")
          }
          "v" -> {
            inValue = true
            valueBuf.clear()
          }
          "t" -> if (currentType == "inlineStr") {
            inInlineText = true
            valueBuf.clear()
          }
          "hyperlink" -> {
            val ref = parser.getAttributeValue(null, "ref")
            val rId = parser.getAttributeValue(null, "r:id")
              ?: parser.getAttributeValue(null, "id")
            if (ref != null && rId != null) {
              val target = rels[rId]
              val pos = parseCellRef(ref)
              if (target != null && pos != null) {
                hyperlinks[pos] = target
              }
            }
          }
        }

        XmlPullParser.TEXT -> {
          if (inValue || inInlineText) {
            valueBuf.append(parser.text)
          }
        }

        XmlPullParser.END_TAG -> when (parser.name) {
          "v" -> {
            inValue = false
            val pos = currentRef?.let { parseCellRef(it) }
            if (pos != null) {
              val raw = valueBuf.toString()
              val text = if (currentType == "s") {
                val idx = raw.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
              } else {
                raw
              }
              cells[pos] = text
              if (pos.first > maxRow) maxRow = pos.first
              if (pos.second > maxCol) maxCol = pos.second
            }
          }
          "t" -> if (inInlineText) {
            inInlineText = false
            val pos = currentRef?.let { parseCellRef(it) }
            if (pos != null) {
              cells[pos] = valueBuf.toString()
              if (pos.first > maxRow) maxRow = pos.first
              if (pos.second > maxCol) maxCol = pos.second
            }
          }
          "c" -> {
            currentRef = null
            currentType = null
          }
        }
      }
      event = parser.next()
    }

    if (maxRow == 0) return null

    // Find the review column index from header row (row 1).
    var reviewCol = -1
    for (c in 0..maxCol) {
      val header = cells[1 to c]?.lowercase().orEmpty()
      if (header.contains("link") || header.contains("rview") || header.contains("review")) {
        reviewCol = c
        break
      }
    }

    val sb = StringBuilder()
    for (r in 1..maxRow) {
      val rowValues = (0..maxCol).map { c ->
        val rawText = cells[r to c].orEmpty()
        val value = if (r > 1 && c == reviewCol) {
          hyperlinks[r to c] ?: rawText
        } else {
          rawText
        }
        escapeCsvCell(value)
      }
      sb.append(rowValues.joinToString(",")).append('\n')
    }
    return sb.toString()
  }

  private fun parseSharedStrings(bytes: ByteArray): List<String> {
    val result = mutableListOf<String>()
    val parser = Xml.newPullParser().apply {
      setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      setInput(ByteArrayInputStream(bytes), "UTF-8")
    }
    var inSi = false
    var inText = false
    val itemBuf = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> when (parser.name) {
          "si" -> {
            inSi = true
            itemBuf.clear()
          }
          "t" -> if (inSi) inText = true
        }
        XmlPullParser.TEXT -> if (inText) itemBuf.append(parser.text)
        XmlPullParser.END_TAG -> when (parser.name) {
          "t" -> inText = false
          "si" -> {
            inSi = false
            result.add(itemBuf.toString())
          }
        }
      }
      event = parser.next()
    }
    return result
  }

  private fun parseRelationships(bytes: ByteArray): Map<String, String> {
    val map = mutableMapOf<String, String>()
    val parser = Xml.newPullParser().apply {
      setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      setInput(ByteArrayInputStream(bytes), "UTF-8")
    }
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
        val id = parser.getAttributeValue(null, "Id")
        val target = parser.getAttributeValue(null, "Target")
        if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
          map[id] = target
        }
      }
      event = parser.next()
    }
    return map
  }

  private fun parseCellRef(ref: String): Pair<Int, Int>? {
    var col = 0
    var rowStart = 0
    for (i in ref.indices) {
      val ch = ref[i]
      if (ch in 'A'..'Z') {
        col = col * 26 + (ch - 'A' + 1)
        rowStart = i + 1
      } else {
        break
      }
    }
    val row = ref.substring(rowStart).toIntOrNull() ?: return null
    if (col <= 0) return null
    return row to (col - 1)
  }

  private fun escapeCsvCell(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuotes) {
      "\"${value.replace("\"", "\"\"")}\""
    } else {
      value
    }
  }
}
