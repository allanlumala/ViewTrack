package com.example

import com.example.domain.DriveReleaseFile
import com.example.domain.DriveUpdateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DriveUpdateParserTest {

    @Test
    fun parseReleaseNumber_parsesVtVersionsAccurately() {
        assertEquals(1, DriveUpdateParser.parseReleaseNumber("VT1"))
        assertEquals(2, DriveUpdateParser.parseReleaseNumber("VT2.apk"))
        assertEquals(14, DriveUpdateParser.parseReleaseNumber("ViewTrack_VT14-release.apk"))
        assertEquals(3, DriveUpdateParser.parseReleaseNumber("vt3"))
        assertNull(DriveUpdateParser.parseReleaseNumber("V2.apk"))
        assertNull(DriveUpdateParser.parseReleaseNumber("readme.txt"))
    }

    @Test
    fun extractDriveFolderId_supportsLinksAndRawIds() {
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            DriveUpdateParser.extractDriveFolderId(
                "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz?usp=sharing"
            )
        )
        assertEquals(
            "1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT",
            DriveUpdateParser.extractDriveFolderId(
                "https://drive.google.com/drive/u/1/folders/1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT"
            )
        )
        assertEquals(
            "1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT",
            DriveUpdateParser.extractDriveFolderId(
                "https://drive.google.com/drive/folders/1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT?usp=sharing"
            )
        )
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            DriveUpdateParser.extractDriveFolderId("1AbCdEfGhIjKlMnOpQrStUvWxYz")
        )
        assertNull(DriveUpdateParser.extractDriveFolderId("not-a-link"))
    }

    @Test
    fun pickHighestRelease_picksNumericMaxOverLexicographic() {
        val files = listOf(
            DriveReleaseFile("id1", "VT2.apk", "u1", "v1"),
            DriveReleaseFile("id2", "VT9.apk", "u2", "v2"),
            DriveReleaseFile("id3", "ViewTrack_VT12.apk", "u3", "v3"),
            DriveReleaseFile("id4", "notes.txt", "u4", "v4")
        )
        val highest = DriveUpdateParser.pickHighestRelease(files)!!
        assertEquals(12, highest.versionNumber)
        assertEquals("VT12", highest.versionName)
        assertEquals("id3", highest.file.id)
    }

    @Test
    fun parseEmbeddedFolderHtml_extractsEntriesRegardlessOfAttributeOrder() {
        val sampleHtml = """
            <div id="entry-FILE_ID_10" class="flip-entry">
              <div class="flip-entry-info"><div class="flip-entry-title">VT10.apk</div></div>
            </div>
            <div class="flip-entry" id="entry-FILE_ID_2">
              <div class="flip-entry-title">VT2.apk</div>
            </div>
        """.trimIndent()
        val parsed = DriveUpdateParser.parseEmbeddedFolderHtml(sampleHtml)
        assertEquals(2, parsed.size)
        val highest = DriveUpdateParser.pickHighestRelease(parsed)!!
        assertEquals(10, highest.versionNumber)
        assertEquals("https://drive.google.com/uc?export=download&id=FILE_ID_10", highest.file.downloadUrl)
    }
}
