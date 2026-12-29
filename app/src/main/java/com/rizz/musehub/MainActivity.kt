package com.rizz.musehub

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import org.json.JSONObject
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var store: AccountStore
    private lateinit var container: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var watchBtn: TextView
    private lateinit var progress: ProgressBar
    private lateinit var navChat: LinearLayout
    private lateinit var navAccounts: LinearLayout
    private lateinit var navSettings: LinearLayout

    private val accounts = mutableListOf<Account>()
    private val webViews = LinkedHashMap<String, WebView>()
    private var activeId: String? = null

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPerm: PermissionRequest? = null

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        pendingFileCallback?.onReceiveValue(uris)
        pendingFileCallback = null
    }

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val mediaPerm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val req = pendingPerm ?: return@registerForActivityResult
        pendingPerm = null
        val granted = req.resources.filter { grantedFor(it) }.toTypedArray()
        if (granted.isEmpty()) req.deny() else req.grant(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notifier.channels(this)

        store = AccountStore(this)
        container = findViewById(R.id.container)
        titleView = findViewById(R.id.title)
        watchBtn = findViewById(R.id.watchBtn)
        progress = findViewById(R.id.progress)
        navChat = findViewById(R.id.navChat)
        navAccounts = findViewById(R.id.navAccounts)
        navSettings = findViewById(R.id.navSettings)

        watchBtn.setOnClickListener { toggleWatch() }
        navChat.setOnClickListener { activeId?.let { activate(it) } ?: showAccounts() }
        navAccounts.setOnClickListener { showAccounts() }
        navSettings.setOnClickListener { showSettings() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = activeWv()
                when {
                    wv != null && wv.canGoBack() -> wv.goBack()
                    WatchStore.all(this@MainActivity).isNotEmpty() -> moveTaskToBack(true)
                    else -> finish()
                }
            }
        })

        accounts += store.load()
        if (accounts.size > 1 && !ProfileManager.multiProfile) {
            Toast.makeText(this, "webview ini ga support multi-profile, session kebagi", Toast.LENGTH_LONG).show()
        }

        when {
            accounts.isEmpty() -> {
                titleView.text = "belum ada akun"
                promptAdd()
            }
            intent?.hasExtra("acc") == true -> handleOpen(intent)
            else -> activate(accounts.first().id)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpen(intent)
    }

    // dibuka dari notif: langsung ke akun dan chat yang selesai
    private fun handleOpen(intent: Intent?) {
        if (intent == null) return
        val accId = intent.getStringExtra("acc") ?: return
        val url = intent.getStringExtra("url")
        if (accounts.none { it.id == accId }) return
        activate(accId)
        if (url != null) webViews[accId]?.loadUrl(url)
        intent.removeExtra("acc")
    }

    private fun activeWv(): WebView? = activeId?.let { webViews[it] }

    private fun activate(id: String) {
        val acc = accounts.firstOrNull { it.id == id } ?: return
        val wv = webViews.getOrPut(id) { createWebView(acc) }
        activeId = id
        if (wv.url == null) wv.loadUrl(store.baseUrl)
        titleView.text = acc.name
        highlight(navChat)
        applyLifecycle()
        updateWatchBtn()
    }

    // webview yang ga aktif tetap jalan kalau ada chat yang dipantau, selain itu di-pause
    private fun applyLifecycle() {
        val watching = WatchStore.all(this).isNotEmpty()
        webViews.forEach { (k, v) ->
            v.visibility = if (k == activeId) View.VISIBLE else View.GONE
            if (watching || k == activeId) v.onResume() else v.onPause()
        }
    }

    private fun has(perm: String) =
        ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED

    private fun grantedFor(resource: String): Boolean = when (resource) {
        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> has(Manifest.permission.CAMERA)
        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> has(Manifest.permission.RECORD_AUDIO)
        else -> false
    }

    private fun createWebView(acc: Account): WebView {
        val wv = WebView(this)
        ProfileManager.bind(wv, acc.id)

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
        BrowserFeatures.configure(wv)

        wv.addJavascriptInterface(WatchBridge(acc.id, applicationContext), "MuseHub")
        wv.setDownloadListener(BrowserFeatures.downloads(this))

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                val host = Uri.parse(store.baseUrl).host
                if (BrowserFeatures.isExternal(url, host)) {
                    BrowserFeatures.openExternal(this@MainActivity, url)
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
                view?.evaluateJavascript("window.__mhBusySel=${JSONObject.quote(store.busySel)};", null)
                view?.evaluateJavascript(WatchJs.SCRIPT, null)
                if (view != null && view === activeWv()) updateWatchBtn()
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val supported = request.resources.filter {
                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                }
                if (supported.isEmpty()) {
                    request.deny()
                    return
                }
                val need = supported.mapNotNull {
                    when (it) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
                        else -> null
                    }
                }.distinct()

                if (need.all { has(it) }) {
                    request.grant(supported.toTypedArray())
                    return
                }
                pendingPerm?.deny()
                pendingPerm = request
                mediaPerm.launch(need.toTypedArray())
            }

            // popup dari muse dibuka di browser HP
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val temp = WebView(this@MainActivity)
                temp.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                        val url = req?.url?.toString() ?: return true
                        BrowserFeatures.openExternal(this@MainActivity, url)
                        v?.destroy()
                        return true
                    }
                }
                transport.webView = temp
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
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
                    toast("ga ada aplikasi buat pilih file")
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

    private fun currentKey(): String? {
        val id = activeId ?: return null
        val url = webViews[id]?.url ?: return null
        return WatchStore.key(id, url)
    }

    private fun updateWatchBtn() {
        val key = currentKey()
        val on = key != null && WatchStore.has(this, key)
        watchBtn.text = if (on) "● dipantau" else "pantau"
        watchBtn.setTextColor(ContextCompat.getColor(this, if (on) R.color.accent else R.color.text_muted))
    }

    private fun toggleWatch() {
        val key = currentKey() ?: return toast("buka chat dulu")
        if (WatchStore.has(this, key)) {
            WatchStore.remove(this, key)
            toast("pemantauan dimatikan")
        } else {
            if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            WatchStore.add(this, key)
            toast("chat ini dipantau. notif muncul pas muse selesai")
        }
        WatchService.sync(this)
        applyLifecycle()
        updateWatchBtn()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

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
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, 0)
        }
        val urlIn = EditText(this).apply {
            setText(store.baseUrl)
            hint = "https://..."
        }
        val selIn = EditText(this).apply {
            setText(store.busySel)
            hint = "selector tombol stop (opsional)"
        }
        box.addView(urlIn)
        box.addView(selIn)

        AlertDialog.Builder(this)
            .setTitle("setting")
            .setView(box)
            .setPositiveButton("simpan") { _, _ ->
                val url = urlIn.text.toString().trim()
                if (url.startsWith("https://")) store.baseUrl = url
                store.busySel = selIn.text.toString().trim()
                toast("tersimpan. akun baru pakai url ini")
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

        WatchStore.all(this).filter { it.startsWith(acc.id + "|") }.forEach { WatchStore.remove(this, it) }
        WatchService.sync(this)

        if (activeId == acc.id) {
            activeId = null
            val next = accounts.firstOrNull()
            if (next != null) activate(next.id) else {
                titleView.text = "belum ada akun"
                updateWatchBtn()
            }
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
        if (WatchStore.all(this).isEmpty()) {
            webViews.values.forEach { it.onPause() }
            webViews.values.firstOrNull()?.pauseTimers()
        }
    }

    override fun onResume() {
        super.onResume()
        webViews.values.firstOrNull()?.resumeTimers()
        applyLifecycle()
        updateWatchBtn()
    }

    override fun onDestroy() {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        pendingPerm?.deny()
        pendingPerm = null
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        super.onDestroy()
    }
}
