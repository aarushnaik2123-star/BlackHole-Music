package com.blackhole.music

/**
 * CSV interchange foundation for playlist metadata.
 * This intentionally stores content URIs as references; it does not copy media files.
 */
data class PlaylistEntry(
    val title: String,
    val artist: String,
    val album: String = "",
    val uri: String = ""
)

object PlaylistCsv {
    fun export(entries: List<PlaylistEntry>): String = buildString {
        appendLine("title,artist,album,uri")
        entries.forEach { entry ->
            appendLine(listOf(entry.title, entry.artist, entry.album, entry.uri)
                .joinToString(",") { escape(it) })
        }
    }

    fun parse(csv: String): List<PlaylistEntry> {
        val rows = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (rows.size < 2) return emptyList()
        return rows.drop(1).mapNotNull { row ->
            val fields = parseRow(row)
            if (fields.isEmpty()) null else PlaylistEntry(
                title = fields.getOrElse(0) { "" },
                artist = fields.getOrElse(1) { "" },
                album = fields.getOrElse(2) { "" },
                uri = fields.getOrElse(3) { "" }
            )
        }
    }

    private fun escape(value: String): String =
        "\"" + value.replace("\"", "\"\"") + "\""

    private fun parseRow(row: String): List<String> {
        val out = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < row.length) {
            val c = row[i]
            when {
                c == '"' && quoted && i + 1 < row.length && row[i + 1] == '"' -> {
                    field.append('"'); i++
                }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += field.toString(); field.setLength(0) }
                else -> field.append(c)
            }
            i++
        }
        out += field.toString()
        return out
    }
}
