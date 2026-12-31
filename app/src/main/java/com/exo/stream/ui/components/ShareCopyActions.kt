package com.exo.stream.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

object ShareCopyActions {

    fun shareVideo(context: Context, title: String, url: String) {
        if (url.isBlank()) return
        val shareText = if (title.isNotBlank()) "$title\n$url" else url
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "✰ĖӾØ✰ Video" })
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(intent, "Share via ✰ĖӾØ✰").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun copyLink(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("EXO Video Link", url))
            true
        }.getOrDefault(false)
    }
}
