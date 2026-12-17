package com.jondude.j55one

import android.view.KeyEvent
import com.jondude.j55one.asr.ModelFiles
import com.jondude.j55one.asr.Resampler
import com.jondude.j55one.asr.SpeakerClusters
import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.Highlight
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Search
import com.jondude.j55one.data.Segment
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Summary
import com.jondude.j55one.data.TapAction
import com.jondude.j55one.data.Templates
import com.jondude.j55one.muse.MuseFormat
import com.jondude.j55one.service.ButtonMapper
import com.jondude.j55one.service.EarbudsReceiver
import com.jondude.j55one.update.Updater
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.sin

class LogicTest {
    private val ny = TimeZone.getTimeZone("America/New_York")

    // Thu Dec 17 2026, 11:50:00 AM in New York.
    private val start = 1_797_526_200_000L

    private fun rec(
        id: String = "1797526200000-abc123",
        endedAt: Long = start + 52 * 60_000L + 30_000,
        durationMs: Long = 50 * 60_000L,
        stage: Stage = Stage.MUSE,
    ) = Recording(
        id = id,
        title = "Support call",
        startedAt = start,
        endedAt = endedAt,
        durationMs = durationMs,
        stage = stage,
        segments = listOf(
            Segment(0, 4_000, 0, "Thanks for calling, what's going on with the PDU?"),
            Segment(4_000, 9_000, 1, "The outlet group three won't switch on."),
            Segment(9_000, 12_000, 1, "It started after the firmware update."),
        ),
        highlights = listOf(Highlight(9_500)),
        pendingSummary = "call",
    )

    // ---- Start and stop times ----

    @Test fun spanShowsStartAndStopOnTheSameDay() {
        assertEquals("Thu, Dec 17 2026, 11:50 AM to 12:42 PM", Exporter.span(rec(), ny))
    }

    @Test fun spanGivesTheStopDateWhenItRunsPastMidnight() {
        val r = rec(endedAt = start + 13 * 3_600_000L)
        assertEquals("Thu, Dec 17 2026, 11:50 AM to Fri, Dec 18 2026, 12:50 AM", Exporter.span(r, ny))
    }

    @Test fun stillRecordingHasNoStopTime() {
        val r = rec(endedAt = 0, durationMs = 0, stage = Stage.RECORDING)
        assertEquals(0L, r.stoppedAt)
        assertEquals("started Thu, Dec 17 2026, 11:50 AM", Exporter.span(r, ny))
    }

    @Test fun olderRecordingsWithoutAStopTimeUseStartPlusLength() {
        val r = rec(endedAt = 0, durationMs = 10 * 60_000L, stage = Stage.DONE)
        assertEquals(start + 10 * 60_000L, r.stoppedAt)
    }

    @Test fun markdownKeepsStartAndStop() {
        val md = Exporter.markdown(rec(), tz = ny, frontMatter = true)
        assertTrue(md, md.contains("started: 2026-12-17T11:50:00"))
        assertTrue(md, md.contains("stopped: 2026-12-17T12:42:30"))
        assertTrue(md, md.contains("Thursday, December 17, 2026, 11:50 AM to 12:42 PM"))
    }

    @Test fun museRequestSaysWhenItStartedAndStopped() {
        val req = MuseFormat.summaryRequest(rec(), Templates.find("call", emptyList()), tz = ny)
        assertTrue(req, req.contains("Recorded: Thu, Dec 17 2026, 11:50 AM to 12:42 PM"))
    }

    // ---- Handing off to Muse and reading the answer back ----

    @Test fun requestStartsWithItsReference() {
        val req = MuseFormat.summaryRequest(rec(), Templates.find("call", emptyList()), tz = ny)
        val ref = MuseFormat.findRef(req.lineSequence().first())
        assertEquals(MuseFormat.Ref("abc123", "call"), ref)
        assertTrue(req.contains("Speaker 2: The outlet group three won't switch on."))
    }

    @Test fun parsesMusesAnswerAndFilesIt() {
        val answer = """
            J55-abc123-call
            **Title:** PDU outlet group won't switch
            ### Summary
            A customer's outlet group stopped switching after a firmware update.
            ## Key points:
            - Group three is stuck off
            - Started after the update
            ## Action Items
            - [ ] Send the rollback steps | Jon | today
            - [ ] Follow up | | Friday
            ## Mind map
            - PDU issue
              - Outlet group 3
                - Won't switch
              - Firmware update
        """.trimIndent()
        val reply = MuseFormat.parse(answer)
        assertEquals(MuseFormat.Ref("abc123", "call"), reply.ref)
        assertEquals("PDU outlet group won't switch", reply.title)
        assertEquals(listOf("Group three is stuck off", "Started after the update"), reply.keyPoints)
        assertEquals(ActionItem("Send the rollback steps", "Jon", "today"), reply.actionItems[0])
        assertEquals("Friday", reply.actionItems[1].due)
        assertNotNull(reply.mindMap)

        val r = rec()
        assertEquals(r, MuseFormat.match(reply.ref, listOf(rec(id = "x-zzzzzz"), r)))
        val filed = MuseFormat.apply(r, reply, now = 5)
        assertEquals(Stage.DONE, filed.stage)
        assertEquals("", filed.pendingSummary)
        assertEquals("Muse", filed.summary?.model)
        assertEquals("PDU outlet group won't switch", filed.title)
    }

    @Test fun keepsATitleYouTyped() {
        val r = rec().copy(title = "My name for it", titleEdited = true)
        val filed = MuseFormat.apply(r, MuseFormat.parse("## Title\nSomething else\n## Summary\nText"), now = 5)
        assertEquals("My name for it", filed.title)
    }

    @Test fun textWithoutHeadingsStillBecomesASummary() {
        val reply = MuseFormat.parse("Just a paragraph Muse wrote without any of the headings.")
        assertNull(reply.ref)
        assertTrue(reply.markdown.contains("Just a paragraph"))
    }

    @Test fun longRequestsSplitIntoNumberedParts() {
        val req = MuseFormat.summaryRequest(rec().copy(segments = List(400) { Segment(it * 1000L, it * 1000L + 900, it % 2, "Sentence number $it about the rack.") }),
            Templates.find("auto", emptyList()), tz = ny)
        val parts = MuseFormat.split(req, 4_000)
        assertTrue(parts.size > 1)
        parts.forEach { assertTrue(it.length <= 4_400) }
        assertTrue(parts.first().contains("part 1 of ${parts.size}"))
        assertNotNull(MuseFormat.findRef(parts.last()))
    }

    @Test fun mindMapFollowsIndentation() {
        val node = MuseFormat.mindMap(listOf("- A", "  - B", "    - C", "  - D"), "Root")!!
        assertEquals("A", node.label)
        assertEquals(listOf("B", "D"), node.children.map { it.label })
        assertEquals("C", node.children.first().children.single().label)
        val two = MuseFormat.mindMap(listOf("- A", "- B"), "Root")!!
        assertEquals("Root", two.label)
    }

    // ---- On-phone transcription helpers ----

    @Test fun resamplerKeepsTheRightLength() {
        val r = Resampler(48_000, 16_000)
        var n = 0
        repeat(10) { n += r.process(FloatArray(4_800) { i -> sin(i / 10.0).toFloat() }).size }
        assertTrue("got $n", abs(n - 16_000) <= 2)
    }

    @Test fun speakerClustersSeparateTwoVoices() {
        val a = floatArrayOf(1f, 0.05f, 0f)
        val b = floatArrayOf(0f, 0.1f, 1f)
        val prints = listOf(a, b, a, a, b, b)
        val labels = SpeakerClusters.assign(prints, List(6) { 6_000L })
        assertEquals(listOf(0, 1, 0, 0, 1, 1), labels.toList())
    }

    @Test fun shortPiecesTakeTheirNeighboursSpeaker() {
        assertEquals(listOf(0, 0, 1, 1), SpeakerClusters.fill(listOf(0, null, 1, null)))
    }

    @Test fun extractsOnlyTheWantedFilesFromATarBz2() {
        val bytes = ByteArrayOutputStream().also { out ->
            TarArchiveOutputStream(BZip2CompressorOutputStream(out)).use { tar ->
                listOf("pack/model.onnx" to "model", "pack/tokens.txt" to "tokens", "pack/readme" to "skip").forEach { (name, body) ->
                    val data = body.toByteArray()
                    tar.putArchiveEntry(TarArchiveEntry(name).apply { size = data.size.toLong() })
                    tar.write(data)
                    tar.closeArchiveEntry()
                }
            }
        }.toByteArray()
        val dir = Files.createTempDirectory("models").toFile()
        ModelFiles.extract(ByteArrayInputStream(bytes), mapOf("pack/model.onnx" to "m.onnx", "pack/tokens.txt" to "t.txt"), dir)
        assertEquals("model", dir.resolve("m.onnx").readText())
        assertEquals("tokens", dir.resolve("t.txt").readText())
        assertFalse(dir.resolve("readme").exists())
    }

    // ---- Earbuds, search, updates ----

    @Test fun tapsMapToTheirActions() {
        assertEquals(ButtonMapper.Tap.SINGLE, ButtonMapper.tapFor(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(ButtonMapper.Tap.SINGLE, ButtonMapper.tapFor(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals(ButtonMapper.Tap.DOUBLE, ButtonMapper.tapFor(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(ButtonMapper.Tap.LEFT_DOUBLE, ButtonMapper.tapFor(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertNull(ButtonMapper.tapFor(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(TapAction.MARK, ButtonMapper.action(ButtonMapper.Tap.DOUBLE, TapAction.RECORD, TapAction.MARK, TapAction.PAUSE))
    }

    @Test fun earbudNamesMatchLoosely() {
        assertTrue(EarbudsReceiver.matches("J55 TWS", "j55"))
        assertFalse(EarbudsReceiver.matches("Pixel Buds", "J55"))
        assertFalse(EarbudsReceiver.matches(null, "J55"))
    }

    @Test fun searchFindsThePassage() {
        val hits = Search.rank("firmware update", listOf(rec()))
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.first().text.contains("firmware", ignoreCase = true))
    }

    @Test fun updateTagsCompareByRunNumber() {
        assertEquals(42, Updater.tagNumber("v1.0.42"))
        assertTrue(Updater.isNewer("v1.0.43", 42))
        assertFalse(Updater.isNewer("v1.0.42", 42))
    }

    @Test fun youthLessonTemplateIsBuiltIn() {
        assertEquals("Youth lesson", Templates.find("youth-lesson", emptyList()).name)
    }

    @Test fun summaryIsPickedBySelection() {
        val r = rec().copy(summaries = listOf(Summary("auto", "One"), Summary("call", "Two")), selectedSummary = 1)
        assertEquals("Two", r.summary?.title)
    }
}
