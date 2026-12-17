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
    const val DEFAULT_NEXUS = "100.65.202.81"
    const val PORT = 8767

    private lateinit var p: SharedPreferences
    /** Bumped on every change so Compose screens redraw. */
    val version = MutableStateFlow(0)

    fun init(ctx: Context) {
        if (!::p.isInitialized) p = ctx.getSharedPreferences("j55one", Context.MODE_PRIVATE)
    }

    private fun str(k: String, d: String) = if (::p.isInitialized) p.getString(k, d) ?: d else d
    private fun bool(k: String, d: Boolean) = if (::p.isInitialized) p.getBoolean(k, d) else d
    private fun put(block: SharedPreferences.Editor.() -> Unit) {
        if (!::p.isInitialized) return
        p.edit().apply(block).apply()
        version.value++
    }

    /** Nexus's address on the tailnet. Found on its own unless Jon typed one. */
    var nexusHost: String
        get() = str("nexus_host", DEFAULT_NEXUS)
        set(v) = put { putString("nexus_host", v.trim()) }
    var nexusHostTyped: Boolean
        get() = bool("nexus_typed", false)
        set(v) = put { putBoolean("nexus_typed", v) }
    var token: String
        get() = str("token", "")
        set(v) = put { putString("token", v.trim()) }

    val baseUrl: String
        get() {
            val h = nexusHost.ifBlank { DEFAULT_NEXUS }
            return when {
                h.startsWith("http://") || h.startsWith("https://") -> h.trimEnd('/')
                h.contains(":") && !h.contains("::") -> "http://$h"
                else -> "http://$h:$PORT"
            }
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

    /** "" means let Nexus work out the language. */
    var language: String
        get() = str("language", "")
        set(v) = put { putString("language", v) }
    var vocabulary: String
        get() = str("vocabulary", "")
        set(v) = put { putString("vocabulary", v) }
    var defaultTemplate: String
        get() = str("template", Templates.DEFAULT_ID)
        set(v) = put { putString("template", v) }

    /** Who writes summaries and answers: "muse" (Muse Code on Nexus, on your Muse plan) or "local" (the local model on Nexus). */
    var engine: String
        get() = str("engine", "muse")
        set(v) = put { putString("engine", v) }

    var saveToVault: Boolean
        get() = bool("vault", true)
        set(v) = put { putBoolean("vault", v) }
    var autoProcess: Boolean
        get() = bool("auto_process", true)
        set(v) = put { putBoolean("auto_process", v) }

    var onboarded: Boolean
        get() = bool("onboarded", false)
        set(v) = put { putBoolean("onboarded", v) }
}
