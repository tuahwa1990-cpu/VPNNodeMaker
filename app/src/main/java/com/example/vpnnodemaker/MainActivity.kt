package com.example.vpnnodemaker

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var httpClient: OkHttpClient
    private val executor = Executors.newFixedThreadPool(10)
    private val cookieStore = HashMap<String, List<Cookie>>()

    // Header & Tabs
    private lateinit var tvVersion: TextView
    private lateinit var btnCheckUpdate: Button
    private lateinit var btnTab3xui: Button
    private lateinit var btnTabVps: Button
    private lateinit var btnTabFree: Button
    private lateinit var btnTabManual: Button
    private lateinit var panel3xui: LinearLayout
    private lateinit var panelVps: LinearLayout
    private lateinit var panelFree: LinearLayout
    private lateinit var panelManual: LinearLayout

    // 3X-UI Views
    private lateinit var et3xUrl: EditText
    private lateinit var et3xUser: EditText
    private lateinit var et3xPass: EditText
    private lateinit var spinner3xInbound: Spinner
    private lateinit var et3xRemark: EditText
    private lateinit var et3xGb: EditText
    private lateinit var et3xDays: EditText
    private lateinit var et3xSni: EditText
    private val loadedInbounds = mutableListOf<JSONObject>()

    // VPS API Views
    private lateinit var etVpsUrl: EditText
    private lateinit var etVpsKey: EditText
    private lateinit var spinnerVpsProto: Spinner
    private lateinit var etVpsName: EditText
    private lateinit var etVpsPass: EditText
    private lateinit var etVpsDays: EditText
    private lateinit var etVpsSni: EditText

    // Free Fetch Views
    private lateinit var etSubUrl: EditText
    private lateinit var spinnerFreeFilter: Spinner
    private lateinit var tvFreeStatus: TextView
    private lateinit var llFreeResults: LinearLayout

    // Manual Views
    private lateinit var spinnerProtocol: Spinner
    private lateinit var etRemark: EditText
    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var etAuth1: EditText
    private lateinit var etAuth2: EditText
    private lateinit var etExtra: EditText
    private lateinit var btnGenUuid: Button

    // Shared Output
    private lateinit var tvStatus: TextView
    private lateinit var etOutput: EditText
    private lateinit var ivQrCode: ImageView

    private val protocols = arrayOf("VLESS", "VMess", "WireGuard", "SSH")
    private var currentOutput: String = ""
    private var currentExportExt: String = "txt"
    private var currentExportName: String = "vpn_node"

    private val defaultRepo = "tuahwa1990-cpu/VPNNodeMaker"
    private val defaultFreeSub = "https://raw.githubusercontent.com/barry-far/V2ray-Config/main/All_Configs_Sub.txt"

    private val createFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(currentOutput.toByteArray())
                }
                Toast.makeText(this, "Fail berjaya disimpan!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal simpan: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("vpn_maker_prefs", Context.MODE_PRIVATE)
        httpClient = buildHttpClient()

        bindViews()
        setupTabs()
        setupSpinners()
        loadSavedSettings()
        setupListeners()
    }

    private fun bindViews() {
        tvVersion = findViewById(R.id.tvVersion)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        tvVersion.text = "Versi ${getAppVersion()}"

        btnTab3xui = findViewById(R.id.btnTab3xui)
        btnTabVps = findViewById(R.id.btnTabVps)
        btnTabFree = findViewById(R.id.btnTabFree)
        btnTabManual = findViewById(R.id.btnTabManual)

        panel3xui = findViewById(R.id.panel3xui)
        panelVps = findViewById(R.id.panelVps)
        panelFree = findViewById(R.id.panelFree)
        panelManual = findViewById(R.id.panelManual)

        et3xUrl = findViewById(R.id.et3xUrl)
        et3xUser = findViewById(R.id.et3xUser)
        et3xPass = findViewById(R.id.et3xPass)
        spinner3xInbound = findViewById(R.id.spinner3xInbound)
        et3xRemark = findViewById(R.id.et3xRemark)
        et3xGb = findViewById(R.id.et3xGb)
        et3xDays = findViewById(R.id.et3xDays)
        et3xSni = findViewById(R.id.et3xSni)

        etVpsUrl = findViewById(R.id.etVpsUrl)
        etVpsKey = findViewById(R.id.etVpsKey)
        spinnerVpsProto = findViewById(R.id.spinnerVpsProto)
        etVpsName = findViewById(R.id.etVpsName)
        etVpsPass = findViewById(R.id.etVpsPass)
        etVpsDays = findViewById(R.id.etVpsDays)
        etVpsSni = findViewById(R.id.etVpsSni)

        etSubUrl = findViewById(R.id.etSubUrl)
        spinnerFreeFilter = findViewById(R.id.spinnerFreeFilter)
        tvFreeStatus = findViewById(R.id.tvFreeStatus)
        llFreeResults = findViewById(R.id.llFreeResults)

        spinnerProtocol = findViewById(R.id.spinnerProtocol)
        etRemark = findViewById(R.id.etRemark)
        etHost = findViewById(R.id.etHost)
        etPort = findViewById(R.id.etPort)
        etAuth1 = findViewById(R.id.etAuth1)
        etAuth2 = findViewById(R.id.etAuth2)
        etExtra = findViewById(R.id.etExtra)
        btnGenUuid = findViewById(R.id.btnGenUuid)

        tvStatus = findViewById(R.id.tvStatus)
        etOutput = findViewById(R.id.etOutput)
        ivQrCode = findViewById(R.id.ivQrCode)
    }

    private fun setupTabs() {
        fun showTab(index: Int) {
            panel3xui.visibility = if (index == 0) View.VISIBLE else View.GONE
            panelVps.visibility = if (index == 1) View.VISIBLE else View.GONE
            panelFree.visibility = if (index == 2) View.VISIBLE else View.GONE
            panelManual.visibility = if (index == 3) View.VISIBLE else View.GONE

            val active = Color.parseColor("#10B981")
            val inactive = Color.parseColor("#334155")
            btnTab3xui.setBackgroundColor(if (index == 0) active else inactive)
            btnTabVps.setBackgroundColor(if (index == 1) active else inactive)
            btnTabFree.setBackgroundColor(if (index == 2) active else inactive)
            btnTabManual.setBackgroundColor(if (index == 3) active else inactive)
        }
        btnTab3xui.setOnClickListener { showTab(0) }
        btnTabVps.setOnClickListener { showTab(1) }
        btnTabFree.setOnClickListener { showTab(2) }
        btnTabManual.setOnClickListener { showTab(3) }
        showTab(0)
    }

    private fun setupSpinners() {
        spinnerProtocol.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, protocols)
        spinnerProtocol.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                updateManualHints(protocols[pos])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerVpsProto.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, arrayOf("WireGuard", "SSH"))
        spinnerFreeFilter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, arrayOf("Semua (VLESS & VMess)", "VLESS Sahaja", "VMess Sahaja"))
        spinner3xInbound.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, arrayOf("-- Tekan Muat Inbound Dahulu --"))
    }

    private fun loadSavedSettings() {
        et3xUrl.setText(prefs.getString("3x_url", ""))
        et3xUser.setText(prefs.getString("3x_user", "admin"))
        et3xPass.setText(prefs.getString("3x_pass", ""))
        et3xSni.setText(prefs.getString("3x_sni", ""))

        etVpsUrl.setText(prefs.getString("vps_url", ""))
        etVpsKey.setText(prefs.getString("vps_key", ""))
        etSubUrl.setText(prefs.getString("sub_url", defaultFreeSub))
    }

    private fun setupListeners() {
        btnCheckUpdate.setOnClickListener { showUpdateDialog() }
        btnCheckUpdate.setOnLongClickListener {
            showUpdateSettingsDialog()
            true
        }

        findViewById<Button>(R.id.btn3xLoadInbounds).setOnClickListener { load3xuiInbounds() }
        findViewById<Button>(R.id.btn3xGenerate).setOnClickListener { create3xuiClient() }
        findViewById<Button>(R.id.btnVpsGenerate).setOnClickListener { createVpsAccount() }
        findViewById<Button>(R.id.btnFreeFetch).setOnClickListener { fetchAndPingFreeNodes() }

        btnGenUuid.setOnClickListener { etAuth1.setText(UUID.randomUUID().toString()) }
        findViewById<Button>(R.id.btnGenerate).setOnClickListener { generateManualConfig() }

        findViewById<Button>(R.id.btnCopy).setOnClickListener {
            val text = etOutput.text.toString()
            if (text.isNotEmpty()) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("VPN Config", text))
                Toast.makeText(this, "Disalin ke papan keratan", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnExport).setOnClickListener {
            currentOutput = etOutput.text.toString()
            if (currentOutput.isEmpty()) {
                Toast.makeText(this, "Tiada konfigurasi untuk disimpan", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            createFileLauncher.launch("${currentExportName}.$currentExportExt")
        }
    }

    // ==================== 1. KEMASKINI DALAM APP ====================

    private fun getAppVersion(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0"
        } catch (e: Exception) { "2.0" }
    }

    private fun showUpdateDialog() {
        val repo = prefs.getString("gh_repo", defaultRepo) ?: defaultRepo
        val token = prefs.getString("gh_token", "") ?: ""
        setStatus("Menyemak kemas kini dari GitHub ($repo)...")

        executor.execute {
            try {
                val reqBuilder = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "VPNNodeMaker-App")
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 404 || resp.code == 401) {
                        runOnUiThread {
                            setStatus("Gagal akses GitHub (${resp.code}).")
                            AlertDialog.Builder(this)
                                .setTitle("Kebenaran Repositori Diperlukan")
                                .setMessage("Repositori '$repo' mungkin bertetapan Private atau belum ada Release.\n\nMasukkan GitHub Token di Tetapan Kemaskini atau tukar repo ke Public.")
                                .setPositiveButton("Tetapan Kemaskini") { _, _ -> showUpdateSettingsDialog() }
                                .setNegativeButton("Tutup", null)
                                .show()
                        }
                        return@execute
                    }
                    if (!resp.isSuccessful) {
                        runOnUiThread { setStatus("Ralat semak kemas kini: HTTP ${resp.code}") }
                        return@execute
                    }

                    val json = JSONObject(resp.body?.string() ?: "{}")
                    val tagName = json.optString("tag_name", "v0.0")
                    val notes = json.optString("body", "Tiada nota keluaran.")
                    val assets = json.optJSONArray("assets") ?: JSONArray()
                    var apkBrowserUrl = ""
                    var apkApiUrl = ""

                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) {
                            apkBrowserUrl = a.optString("browser_download_url")
                            apkApiUrl = a.optString("url")
                            break
                        }
                    }

                    val currentVer = getAppVersion()
                    val remoteVer = tagName.removePrefix("v").removePrefix("V")
                    val newer = isNewerVersion(remoteVer, currentVer)

                    runOnUiThread {
                        setStatus("Semakan siap: Semasa v$currentVer | Terkini $tagName")
                        val title = if (newer) "Kemas Kini Baharu Tersedia ($tagName)" else "Aplikasi Sudah Terkini (v$currentVer)"
                        val builder = AlertDialog.Builder(this)
                            .setTitle(title)
                            .setMessage("Versi Semasa: v$currentVer\nVersi GitHub: $tagName\n\nNota:\n$notes")
                            .setNeutralButton("Tetapan") { _, _ -> showUpdateSettingsDialog() }
                            .setNegativeButton("Tutup", null)

                        if (apkBrowserUrl.isNotEmpty()) {
                            val btnLabel = if (newer) "Muat Turun & Pasang" else "Pasang Semula"
                            builder.setPositiveButton(btnLabel) { _, _ ->
                                val dlUrl = if (token.isNotBlank()) apkApiUrl else apkBrowserUrl
                                downloadAndInstallApk(dlUrl, token)
                            }
                        }
                        builder.show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Ralat semakan kemas kini: ${e.message}") }
            }
        }
    }

    private fun showUpdateSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etRepo = EditText(this).apply {
            hint = "owner/repo (cth: user/VPNNodeMaker)"
            setText(prefs.getString("gh_repo", defaultRepo))
        }
        val etToken = EditText(this).apply {
            hint = "GitHub Token (hanya jika repo Private)"
            setText(prefs.getString("gh_token", ""))
        }
        layout.addView(etRepo)
        layout.addView(etToken)

        AlertDialog.Builder(this)
            .setTitle("Tetapan Kemaskini GitHub")
            .setView(layout)
            .setPositiveButton("Simpan & Semak") { _, _ ->
                prefs.edit()
                    .putString("gh_repo", etRepo.text.toString().trim().ifEmpty { defaultRepo })
                    .putString("gh_token", etToken.text.toString().trim())
                    .apply()
                showUpdateDialog()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun downloadAndInstallApk(url: String, token: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Aktifkan 'Install unknown apps' untuk VPN Node Maker, kemudian tekan Kemaskini semula.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }

        setStatus("Memuat turun fail kemas kini APK...")
        executor.execute {
            try {
                val reqBuilder = Request.Builder().url(url).header("User-Agent", "VPNNodeMaker-App")
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                    reqBuilder.header("Accept", "application/octet-stream")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        runOnUiThread { setStatus("Gagal muat turun APK: HTTP ${resp.code}") }
                        return@execute
                    }
                    val outFile = File(getExternalFilesDir(null), "update.apk")
                    resp.body?.byteStream()?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    runOnUiThread {
                        setStatus("Muat turun selesai. Membuka pemasang APK...")
                        val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", outFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(apkUri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Ralat muat turun APK: ${e.message}") }
            }
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    // ==================== 2. PANEL 3X-UI API ====================

    private fun load3xuiInbounds() {
        val baseUrl = et3xUrl.text.toString().trim().trimEnd('/')
        val user = et3xUser.text.toString().trim()
        val pass = et3xPass.text.toString().trim()

        if (baseUrl.isEmpty() || user.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Sila isi URL, Username & Password 3X-UI", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit()
            .putString("3x_url", baseUrl)
            .putString("3x_user", user)
            .putString("3x_pass", pass)
            .apply()

        setStatus("Menyambung ke panel 3X-UI...")
        executor.execute {
            try {
                if (!login3xui(baseUrl, user, pass)) {
                    runOnUiThread { setStatus("Log masuk 3X-UI gagal! Semak URL/kata laluan.") }
                    return@execute
                }

                val req = Request.Builder().url("$baseUrl/panel/api/inbounds/list").get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string() ?: "{}"
                    val json = JSONObject(bodyStr)
                    if (!json.optBoolean("success", false)) {
                        runOnUiThread { setStatus("Gagal muat inbound: ${json.optString("msg")}") }
                        return@execute
                    }
                    val arr = json.optJSONArray("obj") ?: JSONArray()
                    loadedInbounds.clear()
                    val labels = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val proto = obj.optString("protocol").lowercase()
                        if (proto == "vless" || proto == "vmess") {
                            loadedInbounds.add(obj)
                            labels.add("[ID ${obj.optInt("id")}] ${proto.uppercase()} :${obj.optInt("port")} (${obj.optString("remark")})")
                        }
                    }

                    runOnUiThread {
                        if (labels.isEmpty()) {
                            setStatus("Tiada inbound VLESS/VMess ditemui di 3X-UI.")
                        } else {
                            spinner3xInbound.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
                            setStatus("Berjaya! ${labels.size} inbound dimuatkan.")
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Ralat 3X-UI: ${e.message}") }
            }
        }
    }

    private fun login3xui(baseUrl: String, user: String, pass: String): Boolean {
        val form = FormBody.Builder()
            .add("username", user)
            .add("password", pass)
            .build()
        val req = Request.Builder().url("$baseUrl/login").post(form).build()
        httpClient.newCall(req).execute().use { resp ->
            val str = resp.body?.string() ?: ""
            return resp.isSuccessful && JSONObject(str).optBoolean("success", false)
        }
    }

    private fun create3xuiClient() {
        val pos = spinner3xInbound.selectedItemPosition
        if (loadedInbounds.isEmpty() || pos < 0 || pos >= loadedInbounds.size) {
            Toast.makeText(this, "Sila tekan 'Muat Senarai Inbound' dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val baseUrl = et3xUrl.text.toString().trim().trimEnd('/')
        val user = et3xUser.text.toString().trim()
        val pass = et3xPass.text.toString().trim()
        val remark = et3xRemark.text.toString().trim().ifEmpty { "user_${System.currentTimeMillis() % 10000}" }
        val gb = et3xGb.text.toString().trim().toLongOrNull() ?: 0L
        val days = et3xDays.text.toString().trim().toLongOrNull() ?: 0L
        val customSni = et3xSni.text.toString().trim()
        prefs.edit().putString("3x_sni", customSni).apply()

        val inbound = loadedInbounds[pos]
        val inboundId = inbound.optInt("id")
        val uuid = UUID.randomUUID().toString()
        val totalBytes = gb * 1024L * 1024L * 1024L
        val expiryMs = if (days > 0) System.currentTimeMillis() + (days * 86400_000L) else 0L

        setStatus("Mencipta akaun hidup '$remark' di 3X-UI...")
        executor.execute {
            try {
                if (!login3xui(baseUrl, user, pass)) {
                    runOnUiThread { setStatus("Sesi 3X-UI tamat dan gagal log masuk semula.") }
                    return@execute
                }

                val clientObj = JSONObject().apply {
                    put("id", uuid)
                    put("flow", "")
                    put("email", remark)
                    put("limitIp", 0)
                    put("totalGB", totalBytes)
                    put("expiryTime", expiryMs)
                    put("enable", true)
                    put("tgId", "")
                    put("subId", UUID.randomUUID().toString().take(12))
                    put("reset", 0)
                }
                val settingsStr = JSONObject().put("clients", JSONArray().put(clientObj)).toString()
                val payload = JSONObject().apply {
                    put("id", inboundId)
                    put("settings", settingsStr)
                }

                val req = Request.Builder()
                    .url("$baseUrl/panel/api/inbounds/addClient")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val resJson = JSONObject(resp.body?.string() ?: "{}")
                    if (!resJson.optBoolean("success", false)) {
                        runOnUiThread { setStatus("Gagal cipta klien: ${resJson.optString("msg")}") }
                        return@execute
                    }

                    val link = buildLinkFrom3xuiInbound(baseUrl, inbound, uuid, remark, customSni)
                    runOnUiThread {
                        currentExportName = remark.replace(" ", "_")
                        currentExportExt = "txt"
                        etOutput.setText(link)
                        renderQrCode(link)
                        setStatus("Akaun aktif berjaya dicipta di 3X-UI!")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Ralat cipta klien 3X-UI: ${e.message}") }
            }
        }
    }

    private fun buildLinkFrom3xuiInbound(baseUrl: String, inbound: JSONObject, uuid: String, remark: String, customSni: String): String {
        val serverHost = try { URL(baseUrl).host } catch (e: Exception) { "127.0.0.1" }
        val port = inbound.optInt("port", 443)
        val proto = inbound.optString("protocol", "vless").lowercase()
        val stream = try { JSONObject(inbound.optString("streamSettings", "{}")) } catch (e: Exception) { JSONObject() }

        val net = stream.optString("network", "tcp")
        val sec = stream.optString("security", "none")

        val wsObj = stream.optJSONObject("wsSettings")
        val wsPath = wsObj?.optString("path", "/") ?: "/"
        val wsHost = wsObj?.optJSONObject("headers")?.optString("Host", "") ?: ""

        val tlsObj = stream.optJSONObject("tlsSettings")
        val tlsSni = tlsObj?.optString("serverName", "") ?: ""

        val realityObj = stream.optJSONObject("realitySettings")
        val realitySni = realityObj?.optJSONArray("serverNames")?.optString(0, "") ?: ""
        val realityPub = realityObj?.optJSONObject("settings")?.optString("publicKey", "") ?: ""
        val realityFp = realityObj?.optJSONObject("settings")?.optString("fingerprint", "chrome") ?: "chrome"
        val realitySid = realityObj?.optJSONArray("shortIds")?.optString(0, "") ?: ""

        val effectiveSni = customSni.ifEmpty {
            when (sec) {
                "reality" -> realitySni
                "tls" -> tlsSni.ifEmpty { wsHost.ifEmpty { serverHost } }
                else -> wsHost.ifEmpty { serverHost }
            }
        }

        return if (proto == "vmess") {
            val vmessJson = JSONObject().apply {
                put("v", "2")
                put("ps", remark)
                put("add", serverHost)
                put("port", port.toString())
                put("id", uuid)
                put("aid", "0")
                put("scy", "auto")
                put("net", net)
                put("type", "none")
                put("host", effectiveSni)
                put("path", wsPath)
                put("tls", if (sec == "tls") "tls" else "")
                put("sni", effectiveSni)
            }
            "vmess://" + Base64.encodeToString(vmessJson.toString().toByteArray(), Base64.NO_WRAP)
        } else {
            val sb = StringBuilder("vless://$uuid@$serverHost:$port?type=$net&encryption=none&security=$sec")
            if (net == "ws") {
                sb.append("&path=").append(URLEncoder.encode(wsPath, "UTF-8"))
                if (effectiveSni.isNotEmpty()) sb.append("&host=").append(URLEncoder.encode(effectiveSni, "UTF-8"))
            }
            if (sec == "tls" && effectiveSni.isNotEmpty()) {
                sb.append("&sni=").append(URLEncoder.encode(effectiveSni, "UTF-8"))
            } else if (sec == "reality") {
                sb.append("&pbk=").append(URLEncoder.encode(realityPub, "UTF-8"))
                sb.append("&fp=").append(URLEncoder.encode(realityFp, "UTF-8"))
                if (effectiveSni.isNotEmpty()) sb.append("&sni=").append(URLEncoder.encode(effectiveSni, "UTF-8"))
                if (realitySid.isNotEmpty()) sb.append("&sid=").append(URLEncoder.encode(realitySid, "UTF-8"))
            }
            sb.append("#").append(URLEncoder.encode(remark, "UTF-8"))
            sb.toString()
        }
    }

    // ==================== 3. VPS API (SSH & WIREGUARD) ====================

    private fun createVpsAccount() {
        val baseUrl = etVpsUrl.text.toString().trim().trimEnd('/')
        val apiKey = etVpsKey.text.toString().trim()
        val proto = spinnerVpsProto.selectedItem.toString()
        val name = etVpsName.text.toString().trim().ifEmpty { "klien${System.currentTimeMillis() % 1000}" }
        val pass = etVpsPass.text.toString().trim()
        val days = etVpsDays.text.toString().trim().toIntOrNull() ?: 30
        val extra = etVpsSni.text.toString().trim()

        if (baseUrl.isEmpty() || apiKey.isEmpty()) {
            Toast.makeText(this, "Sila isi URL VPS API dan API Key", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putString("vps_url", baseUrl).putString("vps_key", apiKey).apply()

        val endpoint = if (proto == "WireGuard") "/api/wireguard/create" else "/api/ssh/create"
        val payload = JSONObject().apply {
            put("name", name)
            put("password", pass)
            put("days", days)
            put("dns", extra.ifEmpty { "1.1.1.1, 8.8.8.8" })
        }

        setStatus("Menghubungi VPS untuk jana $proto '$name'...")
        executor.execute {
            try {
                val req = Request.Builder()
                    .url("$baseUrl$endpoint")
                    .header("X-API-Key", apiKey)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string() ?: "{}"
                    val json = JSONObject(bodyStr)
                    if (!resp.isSuccessful || !json.optBoolean("success", false)) {
                        val err = json.optString("error", "HTTP ${resp.code}")
                        runOnUiThread { setStatus("Gagal jana $proto: $err") }
                        return@execute
                    }
                    val configText = json.optString("config", "")
                    runOnUiThread {
                        currentExportName = name.replace(" ", "_")
                        currentExportExt = if (proto == "WireGuard") "conf" else "txt"
                        etOutput.setText(configText)
                        renderQrCode(configText)
                        setStatus("Akaun $proto aktif berjaya dijana di VPS!")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Ralat sambungan VPS API: ${e.message}") }
            }
        }
    }

    // ==================== 4. AUTO-FETCH PERCUMA + PING ====================

    private fun fetchAndPingFreeNodes() {
        val subUrl = etSubUrl.text.toString().trim()
        if (subUrl.isEmpty()) {
            Toast.makeText(this, "Sila masukkan URL Subscription", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putString("sub_url", subUrl).apply()
        val filterIdx = spinnerFreeFilter.selectedItemPosition

        llFreeResults.removeAllViews()
        tvFreeStatus.text = "Memuat turun senarai nod..."
        setStatus("Mengambil senarai nod percuma...")

        executor.execute {
            try {
                val req = Request.Builder().url(subUrl).header("User-Agent", "v2rayNG/1.8.5").get().build()
                val rawText = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                    resp.body?.string() ?: ""
                }

                val decodedText = if (rawText.contains("://")) rawText else decodeBase64Safe(rawText)
                val candidates = decodedText.lines()
                    .map { it.trim() }
                    .filter {
                        when (filterIdx) {
                            1 -> it.startsWith("vless://")
                            2 -> it.startsWith("vmess://")
                            else -> it.startsWith("vless://") || it.startsWith("vmess://")
                        }
                    }
                    .take(45)

                if (candidates.isEmpty()) {
                    runOnUiThread {
                        tvFreeStatus.text = "Tiada nod VLESS/VMess ditemui pada URL ini."
                        setStatus("Selesai (0 nod).")
                    }
                    return@execute
                }

                runOnUiThread { tvFreeStatus.text = "Menguji TCP Ping pada ${candidates.size} nod..." }

                data class LiveNode(val link: String, val label: String, val pingMs: Long)
                val liveNodes = java.util.Collections.synchronizedList(mutableListOf<LiveNode>())
                val pool = Executors.newFixedThreadPool(15)

                for (link in candidates) {
                    pool.submit {
                        val info = parseNodeInfo(link) ?: return@submit
                        val ping = tcpPing(info.first, info.second, 1500)
                        if (ping > 0) {
                            val protoTag = if (link.startsWith("vless://")) "VLESS" else "VMESS"
                            liveNodes.add(LiveNode(link, "${ping}ms | $protoTag | ${info.third}", ping))
                        }
                    }
                }
                pool.shutdown()
                pool.awaitTermination(12, TimeUnit.SECONDS)

                val sorted = liveNodes.sortedBy { it.pingMs }.take(20)
                runOnUiThread {
                    llFreeResults.removeAllViews()
                    if (sorted.isEmpty()) {
                        tvFreeStatus.text = "Tiada nod yang memberi respons ping aktif."
                        setStatus("Tiada nod aktif dijumpai.")
                    } else {
                        tvFreeStatus.text = "Dijumpai ${sorted.size} nod aktif! Tekan mana-mana nod:"
                        setStatus("Berjaya! ${sorted.size} nod lulus ujian ping.")
                        for (node in sorted) {
                            val btn = Button(this).apply {
                                text = "● ${node.label}"
                                textSize = 12f
                                isAllCaps = false
                                gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                                setTextColor(Color.WHITE)
                                setBackgroundColor(Color.parseColor("#1E293B"))
                                setPadding(24, 16, 24, 16)
                                val lp = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                )
                                lp.bottomMargin = 8
                                layoutParams = lp
                                setOnClickListener {
                                    currentExportName = "free_node"
                                    currentExportExt = "txt"
                                    etOutput.setText(node.link)
                                    renderQrCode(node.link)
                                    Toast.makeText(this@MainActivity, "Nod dipilih (${node.pingMs}ms)", Toast.LENGTH_SHORT).show()
                                }
                            }
                            llFreeResults.addView(btn)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvFreeStatus.text = "Gagal tarik nod: ${e.message}"
                    setStatus("Ralat auto-fetch: ${e.message}")
                }
            }
        }
    }

    private fun parseNodeInfo(link: String): Triple<String, Int, String>? {
        return try {
            if (link.startsWith("vless://")) {
                val noScheme = link.removePrefix("vless://")
                val remark = if (noScheme.contains("#")) URLDecoder.decode(noScheme.substringAfter("#"), "UTF-8") else "Node"
                val afterAt = noScheme.substringAfter("@").substringBefore("?").substringBefore("#")
                val host: String
                val port: Int
                if (afterAt.startsWith("[")) {
                    host = afterAt.substringAfter("[").substringBefore("]")
                    port = afterAt.substringAfter("]:").toInt()
                } else {
                    host = afterAt.substringBeforeLast(":")
                    port = afterAt.substringAfterLast(":").toInt()
                }
                Triple(host, port, remark.take(28))
            } else if (link.startsWith("vmess://")) {
                val json = JSONObject(decodeBase64Safe(link.removePrefix("vmess://")))
                val host = json.optString("add")
                val port = json.optString("port").toInt()
                val remark = json.optString("ps", "VMess").take(28)
                Triple(host, port, remark)
            } else null
        } catch (e: Exception) { null }
    }

    private fun tcpPing(host: String, port: Int, timeoutMs: Int): Long {
        return try {
            val start = System.currentTimeMillis()
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
            }
            maxOf(1L, System.currentTimeMillis() - start)
        } catch (e: Exception) { -1L }
    }

    private fun decodeBase64Safe(raw: String): String {
        val cleaned = raw.trim().replace("-", "+").replace("_", "/").replace("\n", "").replace("\r", "")
        val pad = (4 - cleaned.length % 4) % 4
        val padded = cleaned + "=".repeat(pad)
        return String(Base64.decode(padded, Base64.DEFAULT))
    }

    // ==================== 5. MANUAL OFFLINE ====================

    private fun updateManualHints(protocol: String) {
        when (protocol) {
            "VLESS", "VMess" -> {
                etPort.hint = "Port (cth: 443)"
                etAuth1.hint = "UUID"
                etAuth2.hint = "SNI / Host Bug (pilihan)"
                etExtra.hint = "WS Path (cth: /vless)"
                btnGenUuid.visibility = View.VISIBLE
            }
            "WireGuard" -> {
                etPort.hint = "Port Endpoint (cth: 51820)"
                etAuth1.hint = "Client Private Key"
                etAuth2.hint = "Server Public Key"
                etExtra.hint = "Client Address (cth: 10.66.66.2/32)"
                btnGenUuid.visibility = View.GONE
            }
            "SSH" -> {
                etPort.hint = "Port SSH (cth: 22 / 443)"
                etAuth1.hint = "Username"
                etAuth2.hint = "Password"
                etExtra.hint = "SNI / Payload (pilihan)"
                btnGenUuid.visibility = View.GONE
            }
        }
    }

    private fun generateManualConfig() {
        val protocol = spinnerProtocol.selectedItem.toString()
        val remark = etRemark.text.toString().ifBlank { "MyNode" }
        val host = etHost.text.toString().trim()
        val port = etPort.text.toString().trim()
        val auth1 = etAuth1.text.toString().trim()
        val auth2 = etAuth2.text.toString().trim()
        val extra = etExtra.text.toString().trim()

        if (host.isEmpty() || port.isEmpty() || auth1.isEmpty()) {
            Toast.makeText(this, "Sila isi Host, Port & UUID/Key/Username", Toast.LENGTH_SHORT).show()
            return
        }

        val result = when (protocol) {
            "VLESS" -> {
                val sni = auth2.ifEmpty { host }
                val path = URLEncoder.encode(extra.ifEmpty { "/" }, "UTF-8")
                "vless://$auth1@$host:$port?encryption=none&security=tls&sni=$sni&type=ws&host=$sni&path=$path#${URLEncoder.encode(remark, "UTF-8")}"
            }
            "VMess" -> {
                val sni = auth2.ifEmpty { host }
                val json = JSONObject().apply {
                    put("v", "2"); put("ps", remark); put("add", host); put("port", port)
                    put("id", auth1); put("aid", "0"); put("scy", "auto"); put("net", "ws")
                    put("type", "none"); put("host", sni); put("path", extra.ifEmpty { "/" })
                    put("tls", "tls"); put("sni", sni)
                }
                "vmess://" + Base64.encodeToString(json.toString().toByteArray(), Base64.NO_WRAP)
            }
            "WireGuard" -> """
                [Interface]
                PrivateKey = $auth1
                Address = ${extra.ifEmpty { "10.66.66.2/32" }}
                DNS = 1.1.1.1, 8.8.8.8
                MTU = 1280

                [Peer]
                PublicKey = $auth2
                Endpoint = $host:$port
                AllowedIPs = 0.0.0.0/0, ::/0
                PersistentKeepalive = 25
            """.trimIndent()
            "SSH" -> {
                val sniLine = if (extra.isNotEmpty()) "\nSNI/Payload: $extra" else ""
                "Format: $host:$port@$auth1:$auth2\nTerminal: ssh $auth1@$host -p $port$sniLine"
            }
            else -> ""
        }

        currentExportName = remark.replace(" ", "_")
        currentExportExt = if (protocol == "WireGuard") "conf" else "txt"
        etOutput.setText(result)
        renderQrCode(result)
        setStatus("Konfigurasi manual siap dijana.")
    }

    // ==================== HELPER ====================

    private fun setStatus(msg: String) {
        tvStatus.text = msg
    }

    private fun renderQrCode(content: String) {
        try {
            val size = 512
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            ivQrCode.setImageBitmap(bitmap)
            ivQrCode.visibility = View.VISIBLE
        } catch (e: Exception) {
            ivQrCode.visibility = View.GONE
        }
    }

    private fun buildHttpClient(): OkHttpClient {
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, trustAll, SecureRandom())
        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAll[0] as X509TrustManager)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .cookieJar(object : CookieJar {
                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    cookieStore[url.host] = cookies
                }
                override fun loadForRequest(url: HttpUrl): List<Cookie> {
                    return cookieStore[url.host] ?: emptyList()
                }
            })
            .build()
    }
}
