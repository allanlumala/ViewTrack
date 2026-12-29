package com.example.domain

import com.example.model.DriveReleaseCandidate
import com.example.model.DriveReleaseFile
import kotlin.math.max

object DriveUpdateParser {
    private val VERSION_REGEX = Regex("(?:^|[^a-z0-9])VT(\\d+)(?=[^0-9]|$)", RegexOption.IGNORE_CASE)
    private val FOLDER_PATH_REGEX = Regex("/folders/([a-zA-Z0-9_-]{8,})")
    private val QUERY_ID_REGEX = Regex("[?&]id=([a-zA-Z0-9_-]{8,})")
    private val RAW_ID_REGEX = Regex("^[a-zA-Z0-9_-]{15,}$")

    fun parseReleaseNumber(name: String?): Int? {
        if (name.isNullOrBlank()) return null
        var maxNum: Int? = null
        for (match in VERSION_REGEX.findAll(name)) {
            val num = match.groupValues.getOrNull(1)?.toIntOrNull()
            if (num != null && num > 0) {
                maxNum = if (maxNum == null) num else max(maxNum, num)
            }
        }
        return maxNum
    }

    fun formatVersionName(versionNumber: Int): String {
        return "ViewTrack VT${max(1, versionNumber)}"
    }

    fun extractDriveFolderId(input: String?): String? {
        val trimmed = input?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        FOLDER_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        QUERY_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        if (RAW_ID_REGEX.matches(trimmed)) return trimmed
        return null
    }

    fun buildDirectDownloadUrl(fileId: String): String =
        "https://drive.google.com/uc?export=download&id=$fileId"

    fun buildViewUrl(fileId: String): String =
        "https://drive.google.com/file/d/$fileId/view"

    private fun cleanHtmlText(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parseEmbeddedFolderHtml(html: String): List<DriveReleaseFile> {
        if (html.isBlank()) return emptyList()
        val found = LinkedHashMap<String, DriveReleaseFile>()

        val entryRegex = Regex("""\bid="entry-([a-zA-Z0-9_-]+)"""", RegexOption.IGNORE_CASE)
        val flipTitleRegex = Regex(
            """class="[^"]*flip-entry-title[^"]*"[^>]*>([\s\S]*?)</div>""",
            RegexOption.IGNORE_CASE
        )
        val entryMatches = entryRegex.findAll(html).toList()

        for (i in entryMatches.indices) {
            val match = entryMatches[i]
            val fileId = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val startIdx = match.range.first
            val nextIdx = entryMatches.getOrNull(i + 1)?.range?.first ?: html.length
            val endIdx = minOf(nextIdx, startIdx + 4000)
            val slice = html.substring(startIdx, endIdx)
            val titleMatch = flipTitleRegex.find(slice)
            val cleanName = titleMatch?.groupValues?.getOrNull(1)?.let { cleanHtmlText(it) }.orEmpty()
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
            val fileAnchorRegex = Regex(
                """<a[^>]*href="[^"]*?/file/d/([a-zA-Z0-9_-]+)[^"]*"[^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            )
            for (match in fileAnchorRegex.findAll(html)) {
                val fileId = match.groupValues.getOrNull(1)?.trim().orEmpty()
                val cleanName = cleanHtmlText(match.groupValues.getOrNull(2).orEmpty())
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
        val candidates = files.mapNotNull { file ->
            val num = parseReleaseNumber(file.name) ?: return@mapNotNull null
            DriveReleaseCandidate(
                file = file,
                versionNumber = num,
                versionName = formatVersionName(num)
            )
        }
        return candidates.sortedWith(
            compareByDescending<DriveReleaseCandidate> { it.versionNumber }
                .thenByDescending { if (it.file.name.lowercase(java.util.Locale.ROOT).endsWith(".apk")) 1 else 0 }
        ).firstOrNull()
    }
}
