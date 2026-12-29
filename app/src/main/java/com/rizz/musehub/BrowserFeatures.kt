package com.rizz.musehub

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebView

object BrowserFeatures {

    fun configure(wv: WebView) {
        wv.settings.apply {
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            loadWithOverviewMode = true
            useWideViewPort = true
        }
    }

    fun downloads(ctx: Context): DownloadListener = DownloadListener { url, ua, contentDisposition, mime, _ ->
        val name = URLUtil.guessFileName(url, contentDisposition, mime)
        val req = DownloadManager.Request(Uri.parse(url)).apply {
            setMimeType(mime)
            addRequestHeader("User-Agent", ua)
            setTitle(name)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        }
        ctx.getSystemService(DownloadManager::class.java).enqueue(req)
    }

    // link ke domain selain host muse dibuka di browser HP
    fun isExternal(url: String, museHost: String?): Boolean {
        val host = Uri.parse(url).host ?: return false
        if (museHost == null) return false
        return host != museHost && !host.endsWith(".$museHost")
    }

    fun openExternal(ctx: Context, url: String) {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
