package com.rizz.musehub

import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/*
 * satu profil WebView per akun: cookie, localStorage, cache terisolasi.
 * API androidx.webkit multi-profile: cek nama persis di versi webkit yang dipakai.
 */
object ProfileManager {

    val multiProfile: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun bind(webView: WebView, profileId: String) {
        if (!multiProfile) return
        ProfileStore.getInstance().getOrCreateProfile(profileId)
        WebViewCompat.setProfile(webView, profileId)
    }

    fun delete(profileId: String) {
        if (!multiProfile) return
        ProfileStore.getInstance().deleteProfile(profileId)
    }
}
