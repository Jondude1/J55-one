package com.jondude.j55one.muse

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.jondude.j55one.data.Prefs

/**
 * Hands text to the Muse app. Muse runs on your own Muse plan, so the summary is written by Muse itself,
 * in Muse, and you send it there with one tap.
 */
object MuseHandoff {
    /** Meta's Muse app. Also matched by name, in case its package changes. */
    val KNOWN_PACKAGES = listOf("com.facebook.aura")

    data class Target(val label: String, val pkg: String, val cls: String) {
        val key get() = "$pkg/$cls"
    }

    enum class Outcome { SENT, OPENED_TO_PASTE, SHARE_SHEET, FAILED }

    /** Every app that takes shared text, Muse first. */
    fun targets(ctx: Context): List<Target> {
        val pm = ctx.packageManager
        val probe = Intent(Intent.ACTION_SEND).setType("text/plain")
        return pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { Target(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.key }
            .sortedWith(compareByDescending<Target> { looksLikeMuse(it) }.thenBy { it.label.lowercase() })
    }

    fun looksLikeMuse(t: Target) = t.pkg in KNOWN_PACKAGES || t.label.trim().equals("Muse", true) ||
        (t.label.contains("Muse", true) && (t.pkg.contains("facebook") || t.pkg.contains("meta")))

    /** The app picked in Settings, or Muse found on its own. */
    fun target(ctx: Context): Target? {
        val all = targets(ctx)
        val chosen = Prefs.museTarget
        return all.firstOrNull { it.key == chosen } ?: all.firstOrNull { looksLikeMuse(it) }
    }

    fun museInstalled(ctx: Context): Boolean = KNOWN_PACKAGES.any {
        runCatching { ctx.packageManager.getPackageInfo(it, 0) }.isSuccess
    }

    fun copy(ctx: Context, text: String, label: String = "For Muse"): Boolean = runCatching {
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    }.isSuccess

    /**
     * Opens Muse with [text] ready to send. The text also goes on the clipboard, so if Muse opens on an
     * empty chat you can paste it in.
     */
    fun send(ctx: Context, text: String): Outcome {
        copy(ctx, text)
        val t = target(ctx)
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (t != null) {
            try {
                ctx.startActivity(Intent(share).setComponent(ComponentName(t.pkg, t.cls)))
                return Outcome.SENT
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        KNOWN_PACKAGES.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }?.let { launch ->
            return try {
                ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Outcome.OPENED_TO_PASTE
            } catch (_: Exception) { Outcome.FAILED }
        }
        return try {
            ctx.startActivity(Intent.createChooser(share, "Send to Muse").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Outcome.SHARE_SHEET
        } catch (_: Exception) { Outcome.FAILED }
    }

    fun explain(o: Outcome): String = when (o) {
        Outcome.SENT -> "Opened Muse with it. Send it there, then share Muse's answer back to J55 One."
        Outcome.OPENED_TO_PASTE -> "Opened Muse. It's on your clipboard, so paste it in and send."
        Outcome.SHARE_SHEET -> "Pick Muse in the list. It's also on your clipboard."
        Outcome.FAILED -> "Couldn't open Muse. It's on your clipboard, so you can paste it in Muse yourself."
    }

    fun clipboardText(ctx: Context): String? = runCatching {
        ctx.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(ctx)?.toString()
    }.getOrNull()
}
