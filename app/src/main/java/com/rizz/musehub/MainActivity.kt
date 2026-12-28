package com.rizz.musehub

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var store: AccountStore
    private lateinit var container: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var progress: ProgressBar
    private lateinit var navChat: LinearLayout
    private lateinit var navAccounts: LinearLayout
    private lateinit var navSettings: LinearLayout

    private val accounts = mutableListOf<Account>()
    private val webViews = LinkedHashMap<String, WebView>()
    private var activeId: String? = null

    // callback dari <input type="file"> di web muse, dikirim balik setelah picker selesai
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        pendingFileCallback?.onReceiveValue(uris)
        pendingFileCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = AccountStore(this)
        container = findViewById(R.id.container)
        titleView = findViewById(R.id.title)
        progress = findViewById(R.id.progress)
        navChat = findViewById(R.id.navChat)
        navAccounts = findViewById(R.id.navAccounts)
        navSettings = findViewById(R.id.navSettings)

        navChat.setOnClickListener { activeId?.let { activate(it) } ?: showAccounts() }
        navAccounts.setOnClickListener { showAccounts() }
        navSettings.setOnClickListener { showSettings() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = activeId?.let { webViews[it] }
                if (wv != null && wv.canGoBack()) wv.goBack() else finish()
            }
        })

        accounts += store.load()
        if (accounts.size > 1 && !ProfileManager.multiProfile) {
            Toast.makeText(this, "webview ini ga support multi-profile, session kebagi", Toast.LENGTH_LONG).show()
        }

        if (accounts.isEmpty()) {
            titleView.text = "belum ada akun"
            promptAdd()
        } else {
            activate(accounts.first().id)
        }
    }

    private fun activate(id: String) {
        val acc = accounts.firstOrNull { it.id == id } ?: return
        val wv = webViews.getOrPut(id) { createWebView(acc) }

        // yang ga aktif di-pause biar ga makan CPU dan baterai di background
        webViews.forEach { (k, v) ->
            val on = k == id
            v.visibility = if (on) View.VISIBLE else View.GONE
            if (on) v.onResume() else v.onPause()
        }

        if (wv.url == null) wv.loadUrl(store.baseUrl)
        activeId = id
        titleView.text = acc.name
        highlight(navChat)
    }

    private fun createWebView(acc: Account): WebView {
        val wv = WebView(this)
        ProfileManager.bind(wv, acc.id) // harus sebelum loadUrl

        // tampilan & scroll
        wv.setBackgroundColor(ContextCompat.getColor(this, R.color.bg_base))
        wv.isVerticalScrollBarEnabled = false
        wv.isHorizontalScrollBarEnabled = false
        wv.overScrollMode = View.OVER_SCROLL_NEVER

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                // kalau ada picker sebelumnya yang belum kelar, tutup dulu
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = filePathCallback

                val intent = try {
                    fileChooserParams?.createIntent()
                } catch (e: Exception) {
                    null
                }

                if (intent == null) {
                    pendingFileCallback = null
                    filePathCallback?.onReceiveValue(null)
                    return true
                }

                return try {
                    filePicker.launch(intent)
                    true
                } catch (e: ActivityNotFoundException) {
                    pendingFileCallback = null
                    filePathCallback?.onReceiveValue(null)
                    Toast.makeText(this@MainActivity, "ga ada aplikasi buat pilih file", Toast.LENGTH_SHORT).show()
                    true
                }
            }
        }

        container.addView(
            wv,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        return wv
    }

    private fun promptAdd() {
        val input = EditText(this).apply { hint = "nama akun" }
        AlertDialog.Builder(this)
            .setTitle("akun baru")
            .setView(input)
            .setPositiveButton("buat") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val acc = Account("acc_" + UUID.randomUUID().toString().take(8), name)
                accounts += acc
                store.save(accounts)
                activate(acc.id)
            }
            .setNegativeButton("batal", null)
            .show()
    }

    private fun showAccounts() {
        highlight(navAccounts)
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_accounts, null)
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = AccountAdapter(
            items = accounts.toList(),
            activeId = activeId,
            onPick = { sheet.dismiss(); activate(it.id) },
            onDelete = { sheet.dismiss(); confirmDelete(it) }
        )
        view.findViewById<Button>(R.id.btnAdd).setOnClickListener {
            sheet.dismiss()
            promptAdd()
        }
        sheet.setContentView(view)
        sheet.setOnDismissListener { if (activeId != null) highlight(navChat) }
        sheet.show()
    }

    private fun showSettings() {
        highlight(navSettings)
        val input = EditText(this).apply {
            setText(store.baseUrl)
            hint = "https://..."
        }
        AlertDialog.Builder(this)
            .setTitle("url muse")
            .setView(input)
            .setPositiveButton("simpan") { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("https://")) {
                    store.baseUrl = url
                    Toast.makeText(this, "tersimpan. akun baru pakai url ini", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("batal", null)
            .setOnDismissListener { if (activeId != null) highlight(navChat) }
            .show()
    }

    private fun confirmDelete(acc: Account) {
        AlertDialog.Builder(this)
            .setTitle("hapus ${acc.name}?")
            .setMessage("session akun ini ikut hilang.")
            .setPositiveButton("hapus") { _, _ -> removeAccount(acc) }
            .setNegativeButton("batal", null)
            .show()
    }

    private fun removeAccount(acc: Account) {
        webViews.remove(acc.id)?.let {
            container.removeView(it)
            it.destroy()
        }
        ProfileManager.delete(acc.id)
        accounts.removeAll { it.id == acc.id }
        store.save(accounts)

        if (activeId == acc.id) {
            activeId = null
            val next = accounts.firstOrNull()
            if (next != null) activate(next.id) else titleView.text = "belum ada akun"
        }
    }

    private fun highlight(selected: LinearLayout) {
        listOf(navChat, navAccounts, navSettings).forEach { item ->
            val on = item === selected
            item.background = if (on) ContextCompat.getDrawable(this, R.drawable.nav_item_active) else null
            val color = ContextCompat.getColor(this, if (on) R.color.accent else R.color.text_muted)
            item.findViewById<ImageView>(R.id.navIcon).setColorFilter(color)
            item.findViewById<TextView>(R.id.navLabel).setTextColor(color)
        }
    }

    override fun onPause() {
        super.onPause()
        webViews.values.forEach { it.onPause() }
        webViews.values.firstOrNull()?.pauseTimers() // timer JS global, cukup sekali
    }

    override fun onResume() {
        super.onResume()
        webViews.values.firstOrNull()?.resumeTimers()
        activeId?.let { webViews[it]?.onResume() }
    }

    override fun onDestroy() {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        super.onDestroy()
    }
}
