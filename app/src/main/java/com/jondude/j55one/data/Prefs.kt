package com.jondude.j55one.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** What a tap on the earbuds does. */
enum class TapAction(val label: String) {
    RECORD("Start / stop recording"),
    MARK("Mark this moment"),
    PAUSE("Pause / resume"),
    NOTHING("Nothing");
}

object Prefs {
    private lateinit var p: SharedPreferences
    /** Bumped on every change so Compose screens redraw. */
    val version = MutableStateFlow(0)

    fun init(ctx: Context) {
        if (!::p.isInitialized) p = ctx.getSharedPreferences("j55one", Context.MODE_PRIVATE)
    }

    private fun str(k: String, d: String) = if (::p.isInitialized) p.getString(k, d) ?: d else d
    private fun int(k: String, d: Int) = if (::p.isInitialized) p.getInt(k, d) else d
    private fun bool(k: String, d: Boolean) = if (::p.isInitialized) p.getBoolean(k, d) else d
    private fun put(block: SharedPreferences.Editor.() -> Unit) {
        if (!::p.isInitialized) return
        p.edit().apply(block).apply()
        version.value++
    }

    var mic: MicSource
        get() = runCatching { MicSource.valueOf(str("mic", MicSource.EARBUDS.name)) }.getOrDefault(MicSource.EARBUDS)
        set(v) = put { putString("mic", v.name) }

    /** Part of the earbuds' Bluetooth name, used to spot them when they connect. */
    var earbudName: String
        get() = str("earbud_name", "J55")
        set(v) = put { putString("earbud_name", v.trim()) }

    var readyWhenConnected: Boolean
        get() = bool("ready_on_connect", true)
        set(v) = put { putBoolean("ready_on_connect", v) }

    var earcons: Boolean
        get() = bool("earcons", true)
        set(v) = put { putBoolean("earcons", v) }

    var spokenConfirm: Boolean
        get() = bool("spoken_confirm", false)
        set(v) = put { putBoolean("spoken_confirm", v) }

    var singleTap: TapAction
        get() = runCatching { TapAction.valueOf(str("tap_single", TapAction.RECORD.name)) }.getOrDefault(TapAction.RECORD)
        set(v) = put { putString("tap_single", v.name) }
    var doubleTap: TapAction
        get() = runCatching { TapAction.valueOf(str("tap_double", TapAction.MARK.name)) }.getOrDefault(TapAction.MARK)
        set(v) = put { putString("tap_double", v.name) }
    var leftDoubleTap: TapAction
        get() = runCatching { TapAction.valueOf(str("tap_left_double", TapAction.MARK.name)) }.getOrDefault(TapAction.MARK)
        set(v) = put { putString("tap_left_double", v.name) }

    /** Names and words the transcript and Muse should spell right, one per line or comma separated. */
    var vocabulary: String
        get() = str("vocabulary", "")
        set(v) = put { putString("vocabulary", v) }
    var defaultTemplate: String
        get() = str("template", Templates.DEFAULT_ID)
        set(v) = put { putString("template", v) }

    /**
     * The app J55 One hands transcripts to, as "package/activity". Blank means find the Muse app on its own,
     * and fall back to the share sheet if it isn't installed.
     */
    var museTarget: String
        get() = str("muse_target", "")
        set(v) = put { putString("muse_target", v) }

    /** Longest message handed to Muse at once. 0 sends the whole thing as one message. */
    var museMaxChars: Int
        get() = int("muse_max_chars", 0)
        set(v) = put { putInt("muse_max_chars", v) }

    /** Open Muse with the transcript as soon as it's ready, instead of waiting for a tap. */
    var openMuseWhenReady: Boolean
        get() = bool("open_muse_ready", false)
        set(v) = put { putBoolean("open_muse_ready", v) }

    /** A folder picked in Files (a tree URI) where finished notes are saved as Markdown, like an Obsidian vault. */
    var exportFolder: String
        get() = str("export_folder", "")
        set(v) = put { putString("export_folder", v) }
    var autoExport: Boolean
        get() = bool("auto_export", false)
        set(v) = put { putBoolean("auto_export", v) }
    var autoProcess: Boolean
        get() = bool("auto_process", true)
        set(v) = put { putBoolean("auto_process", v) }

    var onboarded: Boolean
        get() = bool("onboarded", false)
        set(v) = put { putBoolean("onboarded", v) }
}
