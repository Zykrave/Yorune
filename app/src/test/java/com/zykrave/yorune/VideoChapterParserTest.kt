package com.zykrave.yorune

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.zykrave.yorune.data.media.ChapterNavigation
import com.zykrave.yorune.data.media.ChapterRepository
import com.zykrave.yorune.data.media.ChapterSanitizer
import com.zykrave.yorune.data.media.RawChapter
import com.zykrave.yorune.data.media.VideoChapter
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoChapterParserTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "chapter_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    // -------------------------------------------------------------------------
    // 1. MKV / WebM (EBML) Tests
    // -------------------------------------------------------------------------

    @Test
    fun mkvAnimeWithSeekHead_parsesMultiLangEditionsFlagsAndSkipsLinkedOrderedEdition() = runTest {
        // Edition 1: Ordered + ChapterSegmentUID (linked OP/ED file) -> MUST be skipped even if marked default!
        val linkedOrderedEdition = ebmlElement(
            0x45B9L,
            concat(
                ebmlUint(0x45DBL, 1L), // EditionFlagDefault = 1
                ebmlUint(0x45DDL, 1L), // EditionFlagOrdered = 1
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 0L),
                        ebmlElement(0x6E67L, ByteArray(16) { 0x42 }), // ChapterSegmentUID
                        ebmlElement(0x80L, ebmlString(0x85L, "Linked OP"))
                    )
                )
            )
        )

        // Edition 2: Non-default normal edition
        val nonDefaultEdition = ebmlElement(
            0x45B9L,
            concat(
                ebmlUint(0x45DBL, 0L),
                ebmlElement(0xB6L, concat(ebmlUint(0x91L, 0L), ebmlElement(0x80L, ebmlString(0x85L, "Alt 1")))),
                ebmlElement(0xB6L, concat(ebmlUint(0x91L, 30_000_000_000L), ebmlElement(0x80L, ebmlString(0x85L, "Alt 2"))))
            )
        )

        // Edition 3: Default anime edition with Prologue, OP, Part A, Part B, ED, Preview + hidden/disabled/nested atoms
        val nestedAtom = ebmlElement(
            0xB6L,
            concat(
                ebmlUint(0x91L, 45_000_000_000L),
                ebmlElement(0x80L, ebmlString(0x85L, "Nested Sub-Chapter Must Be Ignored"))
            )
        )
        val defaultAnimeEdition = ebmlElement(
            0x45B9L,
            concat(
                ebmlUint(0x45DBL, 1L), // EditionFlagDefault = 1
                // Chapter 1: Prologue (jpn + eng -> device is en -> picks "Prologue")
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 0L),
                        ebmlElement(0x80L, concat(ebmlString(0x85L, "アバン"), ebmlString(0x437CL, "jpn"))),
                        ebmlElement(0x80L, concat(ebmlString(0x85L, "Prologue"), ebmlString(0x437CL, "eng"))),
                        nestedAtom
                    )
                ),
                // Hidden chapter -> MUST be skipped
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 30_000_000_000L),
                        ebmlUint(0x98L, 1L), // ChapterFlagHidden = 1
                        ebmlElement(0x80L, ebmlString(0x85L, "Hidden"))
                    )
                ),
                // Disabled chapter -> MUST be skipped
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 60_000_000_000L),
                        ebmlUint(0x4598L, 0L), // ChapterFlagEnabled = 0
                        ebmlElement(0x80L, ebmlString(0x85L, "Disabled"))
                    )
                ),
                // Chapter 2: OP at 01:30
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 90_000_000_000L),
                        ebmlElement(0x80L, concat(ebmlString(0x85L, "Opening"), ebmlString(0x437CL, "eng")))
                    )
                ),
                // Chapter 3: Part A at 03:00 (only jpn display -> falls back to first display)
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 180_000_000_000L),
                        ebmlElement(0x80L, concat(ebmlString(0x85L, "Aパート"), ebmlString(0x437CL, "jpn")))
                    )
                ),
                // Chapter 4: Blank title at 12:00 -> becomes "Chapter 4"
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 720_000_000_000L),
                        ebmlElement(0x80L, ebmlString(0x85L, "   "))
                    )
                ),
                // Chapter 5: ED at 22:30 with ChapterTimeEnd at 24:00
                ebmlElement(
                    0xB6L,
                    concat(
                        ebmlUint(0x91L, 1_350_000_000_000L),
                        ebmlUint(0x92L, 1_440_000_000_000L),
                        ebmlElement(0x80L, concat(ebmlString(0x85L, "Ending"), ebmlString(0x437CL, "eng")))
                    )
                )
            )
        )

        val chaptersElem = ebmlElement(
            0x1043A770L,
            concat(linkedOrderedEdition, nonDefaultEdition, defaultAnimeEdition)
        )
        // Put a big fake Cluster before Chapters and point SeekHead directly to Chapters
        val bigCluster = ebmlElement(0x1F43B675L, ByteArray(128 * 1024) { 0x7F })

        // Compute SeekHead with exact offset of Chapters relative to Segment payload start
        val placeholderSeekHead = buildSeekHead(chaptersRelPos = 0x123456L)
        val chaptersRelOffset = placeholderSeekHead.size.toLong() + bigCluster.size.toLong()
        val realSeekHead = buildSeekHead(chaptersRelPos = chaptersRelOffset)
        assertEquals(placeholderSeekHead.size, realSeekHead.size)

        // Unknown-size Segment (8-byte all-1s VINT = 0x01FFFFFFFFFFFFFF)
        val mkvBytes = concat(
            ebmlHeader(),
            ebmlUnknownSizeElement(0x18538067L, concat(realSeekHead, bigCluster, chaptersElem))
        )

        val file = writeTempFile("anime_ep01.mkv", mkvBytes)
        val repo = ChapterRepository(context, localeProvider = { Locale.US })
        val chapters = repo.getChapters(Uri.fromFile(file), videoDurationMs = 1_440_000L)

        assertEquals(5, chapters.size)
        assertEquals(VideoChapter(0, "Prologue", 0L, 90_000L), chapters[0])
        assertEquals(VideoChapter(1, "Opening", 90_000L, 180_000L), chapters[1])
        assertEquals(VideoChapter(2, "Aパート", 180_000L, 720_000L), chapters[2])
        assertEquals(VideoChapter(3, "Chapter 4", 720_000L, 1_350_000L), chapters[3])
        assertEquals(VideoChapter(4, "Ending", 1_350_000L, 1_440_000L), chapters[4])

        // Verify Japanese device locale selects the Japanese display for Prologue
        val jpRepo = ChapterRepository(context, localeProvider = { Locale.JAPAN })
        val jpChapters = jpRepo.getChapters(Uri.fromFile(file), videoDurationMs = 1_440_000L)
        assertEquals("アバン", jpChapters[0].title)
        assertEquals("Opening", jpChapters[1].title) // Falls back to "eng"
    }

    @Test
    fun mkvWithoutSeekHead_scansTopLevelAndSkipsClustersBySize() = runTest {
        val chaptersElem = ebmlElement(
            0x1043A770L,
            ebmlElement(
                0x45B9L,
                concat(
                    ebmlElement(0xB6L, concat(ebmlUint(0x91L, 0L), ebmlElement(0x80L, ebmlString(0x85L, "Cold Open")))),
                    ebmlElement(0xB6L, concat(ebmlUint(0x91L, 45_000_000_000L), ebmlElement(0x80L, ebmlString(0x85L, "Title Card")))),
                    ebmlElement(0xB6L, concat(ebmlUint(0x91L, 120_000_000_000L), ebmlElement(0x80L, ebmlString(0x85L, "Main Story"))))
                )
            )
        )
        val cluster1 = ebmlElement(0x1F43B675L, ByteArray(64 * 1024))
        val cluster2 = ebmlElement(0x1F43B675L, ByteArray(64 * 1024))
        val mkvBytes = concat(
            ebmlHeader(),
            ebmlElement(0x18538067L, concat(cluster1, cluster2, chaptersElem))
        )

        val file = writeTempFile("no_seekhead.mkv", mkvBytes)
        val repo = ChapterRepository(context)
        val chapters = repo.getChapters(Uri.fromFile(file), videoDurationMs = 600_000L)

        assertEquals(3, chapters.size)
        assertEquals(listOf("Cold Open", "Title Card", "Main Story"), chapters.map { it.title })
        assertEquals(listOf(0L, 45_000L, 120_000L), chapters.map { it.startMs })
        assertEquals(listOf(45_000L, 120_000L, 600_000L), chapters.map { it.endMs })
    }

    // -------------------------------------------------------------------------
    // 2. MP4 / M4V / MOV Tests (Nero & QuickTime)
    // -------------------------------------------------------------------------

    @Test
    fun mp4NeroChapters_withMoovAtEndAfter64BitMdat_parsesCorrectly() = runTest {
        val ftyp = mp4Box("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.US_ASCII))
        val mdat64 = mp4Box64("mdat", ByteArray(4096))

        val chplPayload = ByteArrayOutputStream().apply {
            write(1) // version 1
            write(byteArrayOf(0, 0, 0)) // flags
            write(byteArrayOf(0, 0, 0, 0)) // 4 reserved bytes for version 1
            write(3) // 3 chapters
            writeNeroEntry(0L, "Intro")
            writeNeroEntry(95_000L, "Act One")
            writeNeroEntry(420_000L, "Credits")
        }.toByteArray()

        val moov = mp4Box("moov", mp4Box("udta", mp4Box("chpl", chplPayload)))
        val file = writeTempFile("nero_end_moov.mp4", concat(ftyp, mdat64, moov))

        val repo = ChapterRepository(context)
        val chapters = repo.getChapters(Uri.fromFile(file), videoDurationMs = 500_000L)

        assertEquals(3, chapters.size)
        assertEquals(VideoChapter(0, "Intro", 0L, 95_000L), chapters[0])
        assertEquals(VideoChapter(1, "Act One", 95_000L, 420_000L), chapters[1])
        assertEquals(VideoChapter(2, "Credits", 420_000L, 500_000L), chapters[2])
    }

    @Test
    fun mp4QuickTimeChapters_supportsUtf8AndUtf16BomAndPreferredOverNero() = runTest {
        val ftyp = mp4Box("ftyp", "M4V \u0000\u0000\u0000\u0000M4V mp42".toByteArray(Charsets.US_ASCII))

        // Build 3 QuickTime chapter text samples: UTF-8, UTF-16BE BOM, UTF-16LE BOM
        val sample1 = qtTextSampleUtf8("QT Start")
        val sample2 = qtTextSampleUtf16Be("QT 中盤")
        val sample3 = qtTextSampleUtf16Le("QT Finale")
        val mdatPayload = concat(sample1, sample2, sample3)
        val mdat = mp4Box("mdat", mdatPayload)

        val chunk1Offset = ftyp.size.toLong() + 8L // inside mdat after 8-byte header
        val chunk2Offset = chunk1Offset + sample1.size.toLong() + sample2.size.toLong()

        val videoTrak = buildVideoTrackWithChapRef(trackId = 1L, chapTrackId = 2L)
        val chapterTrak = buildQuickTimeChapterTrack(
            trackId = 2L,
            timescale = 1000L,
            durations = listOf(60_000L, 180_000L, 60_000L),
            sampleSizes = listOf(sample1.size, sample2.size, sample3.size),
            stscEntries = listOf(1 to 2, 2 to 1), // Chunk 1 has 2 samples, Chunk 2 has 1 sample
            chunkOffsets = listOf(chunk1Offset, chunk2Offset),
            useCo64 = true
        )

        // Also embed Nero chapters with different titles to verify QuickTime is preferred
        val neroChpl = ByteArrayOutputStream().apply {
            write(1)
            write(byteArrayOf(0, 0, 0))
            write(byteArrayOf(0, 0, 0, 0))
            write(2)
            writeNeroEntry(0L, "Nero One")
            writeNeroEntry(100_000L, "Nero Two")
        }.toByteArray()
        val udta = mp4Box("udta", mp4Box("chpl", neroChpl))

        val moov = mp4Box("moov", concat(videoTrak, chapterTrak, udta))
        val file = writeTempFile("both_qt_and_nero.m4v", concat(ftyp, mdat, moov))

        val repo = ChapterRepository(context)
        val chapters = repo.getChapters(Uri.fromFile(file), videoDurationMs = 300_000L)

        assertEquals(3, chapters.size)
        assertEquals(VideoChapter(0, "QT Start", 0L, 60_000L), chapters[0])
        assertEquals(VideoChapter(1, "QT 中盤", 60_000L, 240_000L), chapters[1])
        assertEquals(VideoChapter(2, "QT Finale", 240_000L, 300_000L), chapters[2])
    }

    // -------------------------------------------------------------------------
    // 3. Sanitizer, Caching, Robustness & Navigation Tests
    // -------------------------------------------------------------------------

    @Test
    fun sanitizer_sortsDeduplicatesDropsPastDurationFillsBlankAndRequiresAtLeastTwo() {
        val raw = listOf(
            RawChapter(startMs = 120_000L, endMs = null, title = "Second"),
            RawChapter(startMs = 0L, endMs = null, title = "   "),
            RawChapter(startMs = 0L, endMs = null, title = "Opening"), // duplicate startMs, non-blank wins
            RawChapter(startMs = 120_000L, endMs = null, title = "Duplicate Second"),
            RawChapter(startMs = 240_000L, endMs = null, title = ""), // becomes "Chapter 3"
            RawChapter(startMs = 400_000L, endMs = null, title = "Past End") // dropped when duration=300_000
        )

        val cleaned = ChapterSanitizer.finalizeChapters(raw, videoDurationMs = 300_000L)
        assertEquals(3, cleaned.size)
        assertEquals(VideoChapter(0, "Opening", 0L, 120_000L), cleaned[0])
        assertEquals(VideoChapter(1, "Second", 120_000L, 240_000L), cleaned[1])
        assertEquals(VideoChapter(2, "Chapter 3", 240_000L, 300_000L), cleaned[2])

        // Single chapter -> empty list (only treat as has chapters when >= 2)
        val single = ChapterSanitizer.finalizeChapters(
            listOf(RawChapter(0L, 60_000L, "Only One")),
            videoDurationMs = 60_000L
        )
        assertTrue(single.isEmpty())
    }

    @Test
    fun lruCache_cachesReopensInvalidatesOnModificationAndEvictsBeyondCapacity() = runTest {
        val repo = ChapterRepository(context, maxCacheEntries = 2)

        val f1 = writeTempFile("c1.mp4", buildSimpleNeroMp4(listOf(0L to "A", 10_000L to "B")))
        val f2 = writeTempFile("c2.mp4", buildSimpleNeroMp4(listOf(0L to "C", 20_000L to "D")))
        val f3 = writeTempFile("c3.mp4", buildSimpleNeroMp4(listOf(0L to "E", 30_000L to "F")))

        val firstRead = repo.getChapters(Uri.fromFile(f1), 60_000L)
        assertEquals(2, firstRead.size)
        assertEquals(1, repo.cacheSize())

        // Re-finalizing with updated player duration updates endMs from cache with zero disk I/O
        val updatedDur = repo.applyDurationToCachedChapters(Uri.fromFile(f1), 90_000L)
        assertEquals(90_000L, updatedDur?.last()?.endMs)

        // Load f2 and f3 -> LRU capacity 2 evicts f1
        repo.getChapters(Uri.fromFile(f2), 60_000L)
        repo.getChapters(Uri.fromFile(f3), 60_000L)
        assertEquals(2, repo.cacheSize())

        // Modifying f3 content & lastModified invalidates cache and reads updated chapters
        f3.writeBytes(buildSimpleNeroMp4(listOf(0L to "Updated 1", 15_000L to "Updated 2", 30_000L to "Updated 3")))
        f3.setLastModified(System.currentTimeMillis() + 5_000L)
        val reloaded = repo.getChapters(Uri.fromFile(f3), 60_000L)
        assertEquals(3, reloaded.size)
        assertEquals("Updated 1", reloaded[0].title)
    }

    @Test
    fun brokenUnusualAndChapterlessFiles_neverCrashAndReturnEmptyList() = runTest {
        val repo = ChapterRepository(context)

        // 1. Video without chapters (valid MP4 with no chpl/chap)
        val noChaptersMp4 = writeTempFile(
            "plain.mp4",
            concat(
                mp4Box("ftyp", "isom\u0000\u0000\u0002\u0000isom".toByteArray()),
                mp4Box("moov", mp4Box("mvhd", ByteArray(32)))
            )
        )
        assertTrue(repo.getChapters(Uri.fromFile(noChaptersMp4)).isEmpty())

        // 2. Empty file
        val emptyFile = writeTempFile("empty.mkv", ByteArray(0))
        assertTrue(repo.getChapters(Uri.fromFile(emptyFile)).isEmpty())

        // 3. Random garbage bytes
        val garbage = writeTempFile("garbage.mkv", ByteArray(512) { (it * 31).toByte() })
        assertTrue(repo.getChapters(Uri.fromFile(garbage)).isEmpty())

        // 4. Truncated EBML header with absurd VINT length
        val truncatedMkv = writeTempFile(
            "truncated.mkv",
            byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x7F, 0xFF.toByte())
        )
        assertTrue(repo.getChapters(Uri.fromFile(truncatedMkv)).isEmpty())

        // 5. MP4 with malicious huge 64-bit box size and corrupted stsz sample count
        val malformedMp4 = writeTempFile(
            "malformed.mp4",
            concat(
                mp4Box("ftyp", "isom\u0000\u0000\u0002\u0000isom".toByteArray()),
                byteArrayOf(0x00, 0x00, 0x00, 0x01, 'm'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'v'.code.toByte()),
                byteArrayOf(0x7F, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
            )
        )
        assertTrue(repo.getChapters(Uri.fromFile(malformedMp4)).isEmpty())

        // 6. Non-existent URI
        assertTrue(repo.getChapters(Uri.parse("file:///non/existent/path/video.mkv")).isEmpty())
    }

    @Test
    fun chapterNavigation_handlesCurrentLookupNextAndThreeSecondPreviousRule() {
        val chapters = listOf(
            VideoChapter(0, "Opening", 0L, 90_000L),
            VideoChapter(1, "Part A", 90_000L, 300_000L),
            VideoChapter(2, "Ending", 300_000L, 390_000L)
        )

        // Lookup
        assertEquals(0, ChapterNavigation.findChapterAtPosition(chapters, 0L)?.index)
        assertEquals(0, ChapterNavigation.findChapterAtPosition(chapters, 89_999L)?.index)
        assertEquals(1, ChapterNavigation.findChapterAtPosition(chapters, 90_000L)?.index)
        assertEquals(2, ChapterNavigation.findChapterAtPosition(chapters, 350_000L)?.index)

        // Next chapter
        assertEquals(1, ChapterNavigation.resolveNextChapterIndex(chapters, 10_000L))
        assertEquals(2, ChapterNavigation.resolveNextChapterIndex(chapters, 90_000L))
        assertNull(ChapterNavigation.resolveNextChapterIndex(chapters, 300_000L))

        // Previous chapter: > 3s into current chapter jumps to start of current chapter
        assertEquals(1, ChapterNavigation.resolvePreviousChapterIndex(chapters, 93_001L))
        // <= 3s into current chapter jumps to previous chapter
        assertEquals(0, ChapterNavigation.resolvePreviousChapterIndex(chapters, 93_000L))
        assertEquals(0, ChapterNavigation.resolvePreviousChapterIndex(chapters, 90_000L))
        // First chapter > 3s jumps to 0; <= 3s stays at 0
        assertEquals(0, ChapterNavigation.resolvePreviousChapterIndex(chapters, 10_000L))
        assertEquals(0, ChapterNavigation.resolvePreviousChapterIndex(chapters, 1_000L))
    }

    // -------------------------------------------------------------------------
    // Binary Test Builders (EBML & MP4)
    // -------------------------------------------------------------------------

    private fun writeTempFile(name: String, bytes: ByteArray): File {
        return File(tempDir, name).apply { writeBytes(bytes) }
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        arrays.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun ebmlHeader(): ByteArray {
        return ebmlElement(
            0x1A45DFA3L,
            concat(
                ebmlUint(0x4286L, 1L),
                ebmlString(0x4282L, "matroska")
            )
        )
    }

    private fun buildSeekHead(chaptersRelPos: Long): ByteArray {
        // Fixed 4-byte SeekPosition encoding so placeholder size == real size
        val posBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(chaptersRelPos.toInt()).array()
        val seekEntry = ebmlElement(
            0x4DBBL,
            concat(
                ebmlElement(0x53ABL, byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70)),
                ebmlElement(0x53ACL, posBytes)
            )
        )
        return ebmlElement(0x114D9B74L, seekEntry)
    }

    private fun ebmlElement(id: Long, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encodeEbmlId(id))
        out.write(encodeEbmlSize(payload.size.toLong()))
        out.write(payload)
        return out.toByteArray()
    }

    private fun ebmlUnknownSizeElement(id: Long, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encodeEbmlId(id))
        // 8-byte unknown size sentinel: 0x01FFFFFFFFFFFFFF
        out.write(byteArrayOf(0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        out.write(payload)
        return out.toByteArray()
    }

    private fun ebmlUint(id: Long, value: Long): ByteArray {
        val raw = ByteArrayOutputStream()
        if (value == 0L) {
            raw.write(0)
        } else {
            val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()
            val firstNonZero = buf.indexOfFirst { it != 0.toByte() }.coerceAtLeast(0)
            raw.write(buf, firstNonZero, 8 - firstNonZero)
        }
        return ebmlElement(id, raw.toByteArray())
    }

    private fun ebmlString(id: Long, text: String): ByteArray {
        return ebmlElement(id, text.toByteArray(Charsets.UTF_8))
    }

    private fun encodeEbmlId(id: Long): ByteArray {
        val len = when {
            id <= 0xFFL -> 1
            id <= 0xFFFFL -> 2
            id <= 0xFFFFFFL -> 3
            else -> 4
        }
        return ByteArray(len) { i -> ((id shr (8 * (len - 1 - i))) and 0xFF).toByte() }
    }

    private fun encodeEbmlSize(size: Long): ByteArray {
        return when {
            size < 0x7FL -> byteArrayOf((size or 0x80L).toByte())
            size < 0x3FFFL -> byteArrayOf(((size shr 8) or 0x40L).toByte(), (size and 0xFFL).toByte())
            size < 0x1FFFFFL -> byteArrayOf(
                ((size shr 16) or 0x20L).toByte(),
                ((size shr 8) and 0xFFL).toByte(),
                (size and 0xFFL).toByte()
            )
            else -> byteArrayOf(
                ((size shr 24) or 0x10L).toByte(),
                ((size shr 16) and 0xFFL).toByte(),
                ((size shr 8) and 0xFFL).toByte(),
                (size and 0xFFL).toByte()
            )
        }
    }

    private fun mp4Box(type: String, payload: ByteArray): ByteArray {
        val total = 8 + payload.size
        val out = ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN)
        out.putInt(total)
        out.put(type.toByteArray(Charsets.US_ASCII))
        out.put(payload)
        return out.array()
    }

    private fun mp4Box64(type: String, payload: ByteArray): ByteArray {
        val total = 16L + payload.size.toLong()
        val out = ByteBuffer.allocate(total.toInt()).order(ByteOrder.BIG_ENDIAN)
        out.putInt(1)
        out.put(type.toByteArray(Charsets.US_ASCII))
        out.putLong(total)
        out.put(payload)
        return out.array()
    }

    private fun ByteArrayOutputStream.writeNeroEntry(startMs: Long, title: String) {
        val titleBytes = title.toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(startMs * 10_000L).array()
        write(buf)
        write(titleBytes.size)
        write(titleBytes)
    }

    private fun buildSimpleNeroMp4(entries: List<Pair<Long, String>>): ByteArray {
        val chpl = ByteArrayOutputStream().apply {
            write(1)
            write(byteArrayOf(0, 0, 0))
            write(byteArrayOf(0, 0, 0, 0))
            write(entries.size)
            entries.forEach { (ms, title) -> writeNeroEntry(ms, title) }
        }.toByteArray()
        return concat(
            mp4Box("ftyp", "isom\u0000\u0000\u0002\u0000isom".toByteArray()),
            mp4Box("moov", mp4Box("udta", mp4Box("chpl", chpl)))
        )
    }

    private fun qtTextSampleUtf8(title: String): ByteArray {
        val bytes = title.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(2 + bytes.size).order(ByteOrder.BIG_ENDIAN)
            .putShort(bytes.size.toShort())
            .put(bytes)
            .array()
    }

    private fun qtTextSampleUtf16Be(title: String): ByteArray {
        val body = title.toByteArray(Charsets.UTF_16BE)
        val payload = concat(byteArrayOf(0xFE.toByte(), 0xFF.toByte()), body)
        return ByteBuffer.allocate(2 + payload.size).order(ByteOrder.BIG_ENDIAN)
            .putShort(payload.size.toShort())
            .put(payload)
            .array()
    }

    private fun qtTextSampleUtf16Le(title: String): ByteArray {
        val body = title.toByteArray(Charsets.UTF_16LE)
        val payload = concat(byteArrayOf(0xFF.toByte(), 0xFE.toByte()), body)
        return ByteBuffer.allocate(2 + payload.size).order(ByteOrder.BIG_ENDIAN)
            .putShort(payload.size.toShort())
            .put(payload)
            .array()
    }

    private fun buildVideoTrackWithChapRef(trackId: Long, chapTrackId: Long): ByteArray {
        val tkhd = mp4Box(
            "tkhd",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
                .putInt(0) // v0 + flags
                .putInt(0) // creation
                .putInt(0) // mod
                .putInt(trackId.toInt())
                .putInt(0) // reserved
                .putInt(300_000) // duration
                .array()
        )
        val tref = mp4Box(
            "tref",
            mp4Box(
                "chap",
                ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(chapTrackId.toInt()).array()
            )
        )
        val hdlr = mp4Box(
            "hdlr",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
                .putInt(0) // v0 + flags
                .putInt(0) // pre_defined
                .put("vide".toByteArray(Charsets.US_ASCII))
                .array()
        )
        return mp4Box("trak", concat(tkhd, tref, mp4Box("mdia", hdlr)))
    }

    private fun buildQuickTimeChapterTrack(
        trackId: Long,
        timescale: Long,
        durations: List<Long>,
        sampleSizes: List<Int>,
        stscEntries: List<Pair<Int, Int>>,
        chunkOffsets: List<Long>,
        useCo64: Boolean
    ): ByteArray {
        val tkhd = mp4Box(
            "tkhd",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
                .putInt(0).putInt(0).putInt(0)
                .putInt(trackId.toInt())
                .putInt(0).putInt(300_000)
                .array()
        )
        val mdhd = mp4Box(
            "mdhd",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
                .putInt(0) // v0 + flags
                .putInt(0) // creation
                .putInt(0) // mod
                .putInt(timescale.toInt())
                .putInt(durations.sum().toInt())
                .putInt(0)
                .array()
        )
        val hdlr = mp4Box(
            "hdlr",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
                .putInt(0).putInt(0)
                .put("text".toByteArray(Charsets.US_ASCII))
                .array()
        )

        val sttsBuf = ByteBuffer.allocate(8 + durations.size * 8).order(ByteOrder.BIG_ENDIAN)
            .putInt(0)
            .putInt(durations.size)
        durations.forEach { d -> sttsBuf.putInt(1).putInt(d.toInt()) }
        val stts = mp4Box("stts", sttsBuf.array())

        val stszBuf = ByteBuffer.allocate(12 + sampleSizes.size * 4).order(ByteOrder.BIG_ENDIAN)
            .putInt(0)
            .putInt(0) // variable sizes
            .putInt(sampleSizes.size)
        sampleSizes.forEach { s -> stszBuf.putInt(s) }
        val stsz = mp4Box("stsz", stszBuf.array())

        val stscBuf = ByteBuffer.allocate(8 + stscEntries.size * 12).order(ByteOrder.BIG_ENDIAN)
            .putInt(0)
            .putInt(stscEntries.size)
        stscEntries.forEach { (firstChunk, spc) ->
            stscBuf.putInt(firstChunk).putInt(spc).putInt(1)
        }
        val stsc = mp4Box("stsc", stscBuf.array())

        val offsetBox = if (useCo64) {
            val buf = ByteBuffer.allocate(8 + chunkOffsets.size * 8).order(ByteOrder.BIG_ENDIAN)
                .putInt(0).putInt(chunkOffsets.size)
            chunkOffsets.forEach { buf.putLong(it) }
            mp4Box("co64", buf.array())
        } else {
            val buf = ByteBuffer.allocate(8 + chunkOffsets.size * 4).order(ByteOrder.BIG_ENDIAN)
                .putInt(0).putInt(chunkOffsets.size)
            chunkOffsets.forEach { buf.putInt(it.toInt()) }
            mp4Box("stco", buf.array())
        }

        val stbl = mp4Box("stbl", concat(stts, stsz, stsc, offsetBox))
        val minf = mp4Box("minf", stbl)
        val mdia = mp4Box("mdia", concat(mdhd, hdlr, minf))
        return mp4Box("trak", concat(tkhd, mdia))
    }
}
