package ru.nyxsed.combobreaker

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager

/*
 * "Add deck" imports a deck link it finds on the clipboard, and the clipboard outlives a test.
 * So a test that adds a deck says itself what is on it. Call on the UI thread.
 */

private fun Activity.clipboard() = getSystemService(ClipboardManager::class.java)

fun Activity.putOnClipboard(text: String) = clipboard().setPrimaryClip(ClipData.newPlainText("test", text))

fun Activity.clearClipboard() = clipboard().clearPrimaryClip()
