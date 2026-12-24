package com.example.domain

data class DriveReleaseFile(
    val id: String,
    val name: String,
    val downloadUrl: String,
    val viewUrl: String
)

data class DriveReleaseCandidate(
    val file: DriveReleaseFile,
    val versionNumber: Int
) {
    val versionName: String get() = "VT$versionNumber"
}

object DriveUpdateParser {
    private val VERSION_REGEX = Regex("""(?i)(?:^|[^a-z0-9])VT(\d+)(?=[^0-9]|$)""")
    private val FOLDER_PATH_REGEX = Regex("""/folders/([a-zA-Z0-9_-]{8,})""")
    private val QUERY_ID_REGEX = Regex("""[?&]id=([a-zA-Z0-9_-]{8,})""")
    private val RAW_ID_REGEX = Regex("""^[a-zA-Z0-9_-]{15,}$""")

    private val ENTRY_ID_REGEX = Regex(
        pattern = """\bid="entry-([a-zA-Z0-9_-]+)"""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val FLIP_TITLE_REGEX = Regex(
        pattern = """class="[^"]*flip-entry-title[^"]*"[^>]*>(.*?)</div>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val FILE_ANCHOR_REGEX = Regex(
        pattern = """<a[^>]*href="[^"]*?/file/d/([a-zA-Z0-9_-]+)[^"]*"[^>]*>(.*?)</a>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")

    fun parseReleaseNumber(name: String?): Int? {
        if (name.isNullOrBlank()) return null
        return VERSION_REGEX.findAll(name)
            .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
            .filter { it > 0 }
            .maxOrNull()
    }

    fun formatVersionName(versionNumber: Int): String = "VT${versionNumber.coerceAtLeast(1)}"

    fun extractDriveFolderId(input: String?): String? {
        val trimmed = input?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        FOLDER_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        if (RAW_ID_REGEX.matches(trimmed)) return trimmed
        return null
    }

    fun buildDirectDownloadUrl(fileId: String): String {
        return "https://drive.google.com/uc?export=download&id=$fileId"
    }

    fun buildViewUrl(fileId: String): String {
        return "https://drive.google.com/file/d/$fileId/view"
    }

    fun parseEmbeddedFolderHtml(html: String): List<DriveReleaseFile> {
        if (html.isBlank()) return emptyList()
        val found = LinkedHashMap<String, DriveReleaseFile>()

        val entryMatches = ENTRY_ID_REGEX.findAll(html).toList()
        for (i in entryMatches.indices) {
            val match = entryMatches[i]
            val fileId = match.groupValues[1].trim()
            val startIdx = match.range.first
            val nextIdx = entryMatches.getOrNull(i + 1)?.range?.first ?: html.length
            val endIdx = minOf(nextIdx, startIdx + 4000)
            val slice = html.substring(startIdx, endIdx)
            val rawName = FLIP_TITLE_REGEX.find(slice)?.groupValues?.getOrNull(1)
            val cleanName = rawName?.let { cleanHtmlText(it) }.orEmpty()
            if (fileId.isNotEmpty() && cleanName.isNotEmpty()) {
                found[fileId] = DriveReleaseFile(
                    id = fileId,
                    name = cleanName,
                    downloadUrl = buildDirectDownloadUrl(fileId),
                    viewUrl = buildViewUrl(fileId)
                )
            }
        }

        if (found.isEmpty()) {
            FILE_ANCHOR_REGEX.findAll(html).forEach { match ->
                val fileId = match.groupValues[1].trim()
                val rawName = match.groupValues[2]
                val cleanName = cleanHtmlText(rawName)
                if (fileId.isNotEmpty() && cleanName.isNotEmpty() && !found.containsKey(fileId)) {
                    found[fileId] = DriveReleaseFile(
                        id = fileId,
                        name = cleanName,
                        downloadUrl = buildDirectDownloadUrl(fileId),
                        viewUrl = buildViewUrl(fileId)
                    )
                }
            }
        }

        return found.values.toList()
    }

    fun pickHighestRelease(files: List<DriveReleaseFile>): DriveReleaseCandidate? {
        return files
            .mapNotNull { file ->
                val number = parseReleaseNumber(file.name) ?: return@mapNotNull null
                DriveReleaseCandidate(file = file, versionNumber = number)
            }
            .sortedWith(
                compareByDescending<DriveReleaseCandidate> { it.versionNumber }
                    .thenByDescending { it.file.name.endsWith(".apk", ignoreCase = true) }
            )
            .firstOrNull()
    }

    private fun cleanHtmlText(raw: String): String {
        val withoutTags = HTML_TAG_REGEX.replace(raw, " ")
        return withoutTags
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
