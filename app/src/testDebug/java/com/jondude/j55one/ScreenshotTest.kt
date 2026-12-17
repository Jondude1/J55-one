package com.jondude.j55one

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.jondude.j55one.audio.EarbudsInfo
import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.Highlight
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.data.MindNode
import com.jondude.j55one.data.Note
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Segment
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store
import com.jondude.j55one.data.Summary
import com.jondude.j55one.service.Live
import com.jondude.j55one.service.LiveState
import com.jondude.j55one.ui.Actions
import com.jondude.j55one.ui.J55Ui
import com.jondude.j55one.ui.Nav
import com.jondude.j55one.ui.Page
import com.jondude.j55one.ui.Tab
import com.jondude.j55one.ui.UiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

/**
 * Renders each screen with sample recordings and saves a PNG, so the design can be checked on every build.
 * CI pushes the pictures to the "screenshots" branch. Debug variant only.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var store: Store
    private val actions = object : Actions {}
    private val hour = 3_600_000L

    @Before
    fun seed() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Prefs.init(app)
        val root = File(app.filesDir, "shots").apply { deleteRecursively(); mkdirs() }
        store = Store(root)
        val now = System.currentTimeMillis()
        val call = Recording(
            id = "${now - 2 * hour}-call01",
            title = "PDU outlet group won't switch",
            startedAt = now - 2 * hour,
            endedAt = now - 2 * hour + 23 * 60_000L,
            durationMs = 22 * 60_000L,
            stage = Stage.DONE,
            template = "call",
            highlights = listOf(Highlight(5 * 60_000L), Highlight(14 * 60_000L)),
            notes = listOf(Note(9 * 60_000L, "Ask for the serial number")),
            segments = listOf(
                Segment(0, 6_000, 0, "Thanks for calling. What's going on with the rack PDU today?"),
                Segment(6_000, 14_000, 1, "Outlet group three won't switch on since we updated the firmware last night."),
                Segment(14_000, 20_000, 0, "Okay. Can you read me the model and the firmware version from the display?"),
                Segment(20_000, 27_000, 1, "It's showing version two point four, and the group LED is blinking amber."),
            ),
            speakerNames = mapOf(0 to "Jon", 1 to "Customer"),
            summaries = listOf(
                Summary(
                    template = "call",
                    title = "PDU outlet group won't switch",
                    markdown = "A customer's outlet group three stopped switching after last night's firmware update. " +
                        "The display shows version 2.4 and the group LED blinks amber.",
                    keyPoints = listOf("Group three stuck off since the update", "LED blinking amber", "Firmware 2.4"),
                    actionItems = listOf(ActionItem("Send the rollback steps", "Jon", "today"), ActionItem("Follow up on the fix", "", "Friday")),
                    mindMap = MindNode("PDU issue", listOf(MindNode("Outlet group 3", listOf(MindNode("Won't switch"))), MindNode("Firmware 2.4"))),
                    model = "Muse",
                    createdAt = now - hour,
                ),
            ),
        )
        val lesson = Recording(
            id = "${now - 26 * hour}-lesn02",
            title = "Youth lesson planning",
            startedAt = now - 26 * hour,
            endedAt = now - 26 * hour + 41 * 60_000L,
            durationMs = 40 * 60_000L,
            stage = Stage.MUSE,
            template = "youth-lesson",
            pendingSummary = "youth-lesson",
            mic = MicSource.PHONE,
            segments = listOf(
                Segment(0, 8_000, 0, "So for Sunday I want to start with the story of the lost sheep and then do the rope game."),
                Segment(8_000, 15_000, 1, "That works. We could split them into three groups for the discussion part."),
            ),
        )
        val dnd = Recording(
            id = "${now - 50 * hour}-dnd003",
            title = "Recording · Dec 15, 7:02 PM",
            startedAt = now - 50 * hour,
            endedAt = now - 50 * hour + 3 * hour + 12 * 60_000L,
            durationMs = 3 * hour + 5 * 60_000L,
            stage = Stage.TRANSCRIBING,
            progress = 0.42f,
            stageDetail = "Transcribing · 1:17:40 of 3:05:00",
            template = "dnd",
        )
        listOf(call, lesson, dnd).forEach { store.save(it) }
        UiState.earbuds.value = EarbudsInfo("J55", connected = true, battery = 80)
        Live.state.value = LiveState(mode = LiveState.Mode.READY, micLabel = "J55")
    }

    private fun shot(name: String, nav: Nav) {
        rule.setContent { J55Ui(store, actions, nav) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun home() = shot("01-home", Nav(Tab.HOME))
    @Test fun library() = shot("02-library", Nav(Tab.LIBRARY))
    @Test fun detailWithSummary() = shot("03-recording-summary", Nav().apply { open(Page.Detail(store.recordings.value.first { it.stage == Stage.DONE }.id)) })
    @Test fun detailWaitingOnMuse() = shot("04-recording-for-muse", Nav().apply { open(Page.Detail(store.recordings.value.first { it.stage == Stage.MUSE }.id)) })
    @Test fun detailTranscribing() = shot("05-recording-transcribing", Nav().apply { open(Page.Detail(store.recordings.value.first { it.stage == Stage.TRANSCRIBING }.id)) })

    @Test fun live() {
        Live.state.value = LiveState(
            mode = LiveState.Mode.RECORDING, recordingId = "x", startedAt = System.currentTimeMillis() - 754_000, elapsedMs = 754_000, micLabel = "J55", marks = 2,
            levels = List(Live.LEVELS) { i -> (0.35f + 0.3f * sin(i / 3.0).toFloat()).coerceIn(0.05f, 1f) },
        )
        shot("06-live", Nav().apply { open(Page.Live) })
    }

    @Test fun ask() = shot("07-ask", Nav(Tab.ASK))
    @Test fun settings() = shot("08-settings", Nav(Tab.SETTINGS))
    @Test fun touch() = shot("09-touch-controls", Nav().apply { open(Page.Touch) })
    @Test fun templates() = shot("10-templates", Nav().apply { open(Page.Templates) })
}
