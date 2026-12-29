package com.glintschedule.app.ui.importer

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.importer.CourseImportParsers
import com.glintschedule.app.importer.ImportResult
import com.glintschedule.app.importer.PortalAdapterType
import com.glintschedule.app.importer.PortalParsersJs
import com.glintschedule.app.importer.SchoolEntry
import com.glintschedule.app.importer.SchoolRegistryParser
import com.glintschedule.app.importer.SchoolRegistryStore
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.ui.theme.GlintScheduleTheme
import com.glintschedule.app.ui.theme.PureSegmentedControl
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URL

private data class PendingSslPrompt(
    val handler: SslErrorHandler,
    val host: String,
    val reason: String
)

private data class PendingJsDialog(
    val message: String,
    val isConfirm: Boolean = false,
    val isPrompt: Boolean = false,
    val defaultValue: String = "",
    val jsResult: JsResult? = null,
    val jsPromptResult: JsPromptResult? = null
)

/**
 * Isolated disposable academic portal importer running strictly in `android:process=":importer"`.
 * Hardened against CAS / WebVPN / cross-domain cookie / mixed-content / window.open / self-signed SSL blank pages.
 */
class PortalImportActivity : ComponentActivity() {

    private var webViewRef: WebView? = null
    private var pendingSslHandler: SslErrorHandler? = null
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private lateinit var registryStore: SchoolRegistryStore

    private var onBridgeResult: ((String) -> Unit)? = null
    private var onBridgeError: ((String) -> Unit)? = null

    inner class JsBridge {
        @JavascriptInterface
        fun onResult(payload: String) {
            runOnUiThread { onBridgeResult?.invoke(payload) }
        }

        @JavascriptInterface
        fun onError(message: String) {
            runOnUiThread { onBridgeError?.invoke(message) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ThemePrefs.init(this)
        registryStore = SchoolRegistryStore(this)

        setContent {
            val themeMode by ThemePrefs.mode.collectAsState()
            GlintScheduleTheme(themeMode = themeMode) {
                val colors = LocalPureColors.current
                var allSchools by remember { mutableStateOf(registryStore.loadAllMerged()) }
                var activeSchool by remember { mutableStateOf<SchoolEntry?>(null) }
                var showWebViewStage by remember { mutableStateOf(false) }

                // Stage 1 state
                var searchQuery by remember { mutableStateOf("") }
                var filterTab by remember { mutableIntStateOf(0) }
                var showAiScriptDialog by remember { mutableStateOf(false) }
                var showRemoteUrlDialog by remember { mutableStateOf(false) }

                // Stage 2 state
                var urlText by remember { mutableStateOf("https://") }
                var currentProgress by remember { mutableIntStateOf(0) }
                var isLoading by remember { mutableStateOf(false) }
                var desktopMode by remember { mutableStateOf(true) }
                var selectedAdapter by remember { mutableStateOf(PortalAdapterType.AUTO) }
                var adapterMenuExpanded by remember { mutableStateOf(false) }
                var showCustomJsDialog by remember { mutableStateOf(false) }
                var customJs by remember { mutableStateOf("") }
                var providerJs by remember { mutableStateOf("") }
                var timerJs by remember { mutableStateOf("") }

                // Diagnostics & CAS resilience state
                var pageErrorBanner by remember { mutableStateOf<String?>(null) }
                var pendingSsl by remember { mutableStateOf<PendingSslPrompt?>(null) }
                var pendingJsDialog by remember { mutableStateOf<PendingJsDialog?>(null) }
                val consoleErrors = remember { mutableStateListOf<String>() }
                var showConsoleDialog by remember { mutableStateOf(false) }

                var previewResult by remember { mutableStateOf<ImportResult?>(null) }
                val selectedFlags = remember { mutableStateListOf<Boolean>() }
                var replaceExisting by remember { mutableStateOf(true) }

                fun handleParsedRaw(raw: String) {
                    val result = CourseImportParsers.parsePortalExtractedJson(raw)
                    if (result.courses.isEmpty() && result.unscheduledCourses.isEmpty()) {
                        Toast.makeText(
                            this@PortalImportActivity,
                            result.warnings.firstOrNull() ?: "未识别到课程，请确认已进入个人课表页或切换解析器",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        selectedFlags.clear()
                        selectedFlags.addAll(List(result.courses.size) { true })
                        previewResult = result
                    }
                }

                onBridgeResult = { raw -> handleParsedRaw(raw) }
                onBridgeError = { err ->
                    Toast.makeText(this@PortalImportActivity, "脚本执行失败：$err", Toast.LENGTH_LONG).show()
                }

                if (!showWebViewStage) {
                    val filtered = remember(allSchools, searchQuery, filterTab) {
                        val base = when (filterTab) {
                            1 -> allSchools.filter { it.isGeneric }
                            2 -> allSchools.filter { it.hasCustomScript }
                            else -> allSchools
                        }
                        SchoolRegistryParser.search(base, searchQuery)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.canvas)
                    ) {
                        PureHeaderBar(
                            title = "选择学校导入课表",
                            subtitle = "搜索学校登录教务，进入课表页一键提取",
                            onBack = { cleanupAndFinish(Activity.RESULT_CANCELED) }
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                placeholder = { Text("搜学校/简称/拼音/省份（收录 ${allSchools.count { !it.isGeneric }} 所高校）") },
                                shape = RoundedCornerShape(12.dp)
                            )

                            PureSegmentedControl(
                                items = listOf("全部(${allSchools.size})", "通用教务", "自定义脚本"),
                                selectedIndex = filterTab,
                                onSelect = { filterTab = it }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAiScriptDialog = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(11.dp)
                                ) {
                                    Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("小爱脚本导入", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { showRemoteUrlDialog = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(11.dp)
                                ) {
                                    Icon(Icons.Rounded.Language, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("订阅脚本源", fontSize = 12.sp)
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f).navigationBarsPadding(),
                                contentPadding = PaddingValues(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filtered, key = { it.id }) { school ->
                                    PureCard(
                                        onClick = {
                                            activeSchool = school
                                            urlText = school.portalUrl.ifBlank { "https://" }
                                            desktopMode = school.desktopUa
                                            selectedAdapter = PortalAdapterType.fromSystemType(school.systemType)
                                            providerJs = school.providerJs.orEmpty()
                                            customJs = school.parserJs.orEmpty()
                                            timerJs = school.timerJs.orEmpty()
                                            pageErrorBanner = null
                                            consoleErrors.clear()
                                            showWebViewStage = true
                                        },
                                        cornerRadius = 14.dp
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(school.name, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, fontSize = 14.sp)
                                                    if (school.altUrls.size > 1) {
                                                        Spacer(Modifier.width(6.dp))
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(colors.cardSubtle)
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text("${school.altUrls.size}入口", fontSize = 9.5.sp, color = colors.textSecondary)
                                                        }
                                                    }
                                                }
                                                if (school.notes.isNotBlank()) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        school.notes,
                                                        fontSize = 11.5.sp,
                                                        color = colors.textSecondary,
                                                        maxLines = 2
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(colors.accentSoft)
                                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = buildString {
                                                        if (school.province.isNotBlank()) append("${school.province} · ")
                                                        append(school.systemType.uppercase())
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.accent
                                                )
                                            }
                                        }
                                    }
                                }

                                if (searchQuery.isNotBlank() || filtered.isEmpty()) {
                                    item(key = "unlisted_fallback") {
                                        val q = searchQuery.trim()
                                        PureCard(cornerRadius = 14.dp) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = if (q.isNotBlank()) "未找到「$q」？" else "没有找到你的学校？",
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp
                                                )
                                                Text(
                                                    text = "通用智能识别已覆盖绝大部分高校（正方/强智/树维/URP/青果），搜索官网登录课表页即可一键提取。",
                                                    fontSize = 11.5.sp,
                                                    color = colors.textSecondary
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (q.isNotBlank()) {
                                                        Button(
                                                            onClick = {
                                                                activeSchool = SchoolEntry(
                                                                    id = "search_temp",
                                                                    name = q,
                                                                    systemType = "auto",
                                                                    portalUrl = "https://www.bing.com/search?q=${Uri.encode("$q 教务系统")}"
                                                                )
                                                                urlText = activeSchool!!.portalUrl
                                                                desktopMode = true
                                                                selectedAdapter = PortalAdapterType.AUTO
                                                                pageErrorBanner = null
                                                                consoleErrors.clear()
                                                                showWebViewStage = true
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                            shape = RoundedCornerShape(10.dp)
                                                        ) { Text("搜教务官网", fontSize = 12.sp) }
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            activeSchool = SchoolEntry(
                                                                id = "manual_temp",
                                                                name = q.ifBlank { "自定义教务" },
                                                                systemType = "auto",
                                                                portalUrl = "https://"
                                                            )
                                                            urlText = "https://"
                                                            desktopMode = true
                                                            selectedAdapter = PortalAdapterType.AUTO
                                                            pageErrorBanner = null
                                                            consoleErrors.clear()
                                                            showWebViewStage = true
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) { Text("手动输网址", fontSize = 12.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.canvas)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PureHeaderBar(
                                title = activeSchool?.name ?: "教务网站导入",
                                onBack = {
                                    destroyWebView()
                                    showWebViewStage = false
                                },
                                actions = {
                                    PureIconActionButton(
                                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "网页后退",
                                        onClick = {
                                            val wv = webViewRef
                                            if (wv != null && wv.canGoBack()) wv.goBack()
                                            else Toast.makeText(this@PortalImportActivity, "已到第一页", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    PureIconActionButton(
                                        icon = Icons.Rounded.CleaningServices,
                                        contentDescription = "清除Cookie",
                                        onClick = {
                                            CookieManager.getInstance().removeAllCookies(null)
                                            CookieManager.getInstance().flush()
                                            webViewRef?.clearCache(true)
                                            webViewRef?.reload()
                                            Toast.makeText(this@PortalImportActivity, "已清除登录 Cookie 并刷新", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    PureIconActionButton(
                                        icon = Icons.Rounded.DesktopWindows,
                                        contentDescription = "切换UA",
                                        tint = if (desktopMode) colors.accent else colors.textSecondary,
                                        onClick = {
                                            desktopMode = !desktopMode
                                            webViewRef?.settings?.userAgentString = if (desktopMode) DESKTOP_UA else null
                                            webViewRef?.reload()
                                            Toast.makeText(
                                                this@PortalImportActivity,
                                                if (desktopMode) "已切换为桌面版 UA" else "已切换为手机版 UA",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                    PureIconActionButton(
                                        icon = Icons.Rounded.Refresh,
                                        contentDescription = "刷新",
                                        onClick = {
                                            pageErrorBanner = null
                                            webViewRef?.reload()
                                        }
                                    )
                                }
                            )

                            // Address bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = urlText,
                                    onValueChange = { urlText = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    placeholder = { Text("输入教务网址") },
                                    shape = RoundedCornerShape(11.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                TextButton(onClick = {
                                    pageErrorBanner = null
                                    val target = urlText.trim().let {
                                        if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
                                    }
                                    webViewRef?.loadUrl(target)
                                }) { Text("访问", fontWeight = FontWeight.SemiBold) }
                            }

                            // Entrance switcher pills when a school has multiple portals (e.g. WebVPN / Intranet / CAS)
                            activeSchool?.altUrls?.takeIf { it.isNotEmpty() }?.let { links ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    links.forEach { link ->
                                        val active = urlText.trim().startsWith(link.url.trimEnd('/'))
                                        PureSelectablePill(
                                            label = link.label,
                                            selected = active,
                                            onClick = {
                                                urlText = link.url
                                                pageErrorBanner = null
                                                webViewRef?.loadUrl(link.url)
                                            }
                                        )
                                    }
                                }
                            }

                            // Adapter + Diagnostics row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box {
                                    PureSelectablePill(
                                        label = "${selectedAdapter.label} ▾",
                                        selected = true,
                                        onClick = { adapterMenuExpanded = true }
                                    )
                                    DropdownMenu(
                                        expanded = adapterMenuExpanded,
                                        onDismissRequest = { adapterMenuExpanded = false }
                                    ) {
                                        PortalAdapterType.entries.forEach { adapter ->
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(adapter.label, fontWeight = FontWeight.Medium)
                                                        Text(adapter.hint, fontSize = 11.sp, color = colors.textSecondary)
                                                    }
                                                },
                                                onClick = {
                                                    selectedAdapter = adapter
                                                    adapterMenuExpanded = false
                                                    if (adapter == PortalAdapterType.CUSTOM) showCustomJsDialog = true
                                                    if (adapter == PortalAdapterType.AISCHEDULE) showAiScriptDialog = true
                                                }
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (consoleErrors.isNotEmpty()) {
                                    PureSelectablePill(
                                        label = "日志(${consoleErrors.size})",
                                        selected = false,
                                        onClick = { showConsoleDialog = true }
                                    )
                                }
                                TextButton(onClick = {
                                    val toggled = when {
                                        urlText.startsWith("https://") -> urlText.replaceFirst("https://", "http://")
                                        urlText.startsWith("http://") -> urlText.replaceFirst("http://", "https://")
                                        else -> "http://$urlText"
                                    }
                                    urlText = toggled
                                    pageErrorBanner = null
                                    webViewRef?.loadUrl(toggled)
                                }) { Text("切HTTP/S", fontSize = 11.sp) }
                            }

                            // Non-intrusive diagnostic banner for CAS / campus network failures
                            pageErrorBanner?.let { err ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.dangerSoft)
                                        .border(1.dp, colors.danger.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Warning, null, tint = colors.danger, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(err, color = colors.danger, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = {
                                        pageErrorBanner = null
                                        webViewRef?.reload()
                                    }) { Text("重试", fontSize = 11.sp) }
                                }
                            }

                            if (isLoading && currentProgress in 1..99) {
                                LinearProgressIndicator(progress = { currentProgress / 100f }, modifier = Modifier.fillMaxWidth())
                            }

                            Surface(modifier = Modifier.weight(1f).fillMaxWidth(), color = Color.White) {
                                AndroidView(
                                    factory = { ctx ->
                                        createHardenedWebView(
                                            ctx = ctx,
                                            initialUrl = urlText,
                                            initialDesktop = desktopMode,
                                            onUrlChange = { urlText = it },
                                            onLoadingChange = { isLoading = it },
                                            onProgress = { currentProgress = it },
                                            onMainError = { pageErrorBanner = it },
                                            onSslPrompt = { pendingSsl = it },
                                            onJsDialog = { pendingJsDialog = it },
                                            onConsoleError = { msg ->
                                                if (consoleErrors.size >= 15) consoleErrors.removeAt(0)
                                                consoleErrors.add(msg)
                                            }
                                        )
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Compact bottom-right extract button
                        Button(
                            onClick = {
                                val wv = webViewRef ?: return@Button
                                if (selectedAdapter == PortalAdapterType.AISCHEDULE && customJs.isNotBlank()) {
                                    val runner = PortalParsersJs.buildAiScheduleRunnerJs(
                                        providerJs = providerJs,
                                        parserJs = customJs,
                                        timerJs = timerJs.takeIf { it.isNotBlank() }
                                    )
                                    wv.evaluateJavascript(runner, null)
                                } else {
                                    val script = PortalParsersJs.scriptFor(selectedAdapter, customJs)
                                    wv.evaluateJavascript(script) { raw -> handleParsedRaw(raw.orEmpty()) }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(16.dp)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("一键提取课表", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Consent dialog for campus self-signed / intranet SSL certificates
                pendingSsl?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = {
                            prompt.handler.cancel()
                            pendingSslHandler = null
                            pendingSsl = null
                        },
                        title = { Text("站点证书校验未通过") },
                        text = {
                            Text(
                                "站点「${prompt.host}」SSL 证书未被系统信任（${prompt.reason}）。\n" +
                                    "高校内网或 WebVPN 偶有自签证书；如确认是你本校官方教务站点，可选择“仅本次信任并继续”。"
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                prompt.handler.cancel()
                                pendingSslHandler = null
                                pendingSsl = null
                            }) { Text("取消") }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                prompt.handler.proceed()
                                pendingSslHandler = null
                                pendingSsl = null
                            }) { Text("仅本次信任并继续") }
                        }
                    )
                }

                // Native JS alert / confirm / prompt dialogs
                pendingJsDialog?.let { dlg ->
                    var inputText by remember(dlg) { mutableStateOf(dlg.defaultValue) }
                    AlertDialog(
                        onDismissRequest = {
                            dlg.jsResult?.cancel()
                            dlg.jsPromptResult?.cancel()
                            pendingJsDialog = null
                        },
                        title = { Text("页面提示") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(dlg.message)
                                if (dlg.isPrompt) {
                                    OutlinedTextField(inputText, { inputText = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        },
                        dismissButton = if (dlg.isConfirm || dlg.isPrompt) {
                            {
                                TextButton(onClick = {
                                    dlg.jsResult?.cancel()
                                    dlg.jsPromptResult?.cancel()
                                    pendingJsDialog = null
                                }) { Text("取消") }
                            }
                        } else null,
                        confirmButton = {
                            TextButton(onClick = {
                                if (dlg.isPrompt) dlg.jsPromptResult?.confirm(inputText)
                                else dlg.jsResult?.confirm()
                                pendingJsDialog = null
                            }) { Text("确定") }
                        }
                    )
                }

                if (showConsoleDialog) {
                    AlertDialog(
                        onDismissRequest = { showConsoleDialog = false },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.BugReport, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("页面诊断日志")
                            }
                        },
                        text = {
                            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(consoleErrors) { line ->
                                    Text(line, fontSize = 11.sp, color = colors.textSecondary)
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showConsoleDialog = false }) { Text("关闭") }
                        }
                    )
                }

                if (showAiScriptDialog) {
                    var name by remember { mutableStateOf(activeSchool?.name ?: "自定义 AISchedule 学校") }
                    var portal by remember { mutableStateOf(activeSchool?.portalUrl ?: "https://") }
                    var pJs by remember { mutableStateOf(providerJs) }
                    var parseJs by remember { mutableStateOf(customJs) }
                    var tJs by remember { mutableStateOf(timerJs) }
                    AlertDialog(
                        onDismissRequest = { showAiScriptDialog = false },
                        title = { Text("小爱 AISchedule 开源脚本") },
                        text = {
                            LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { OutlinedTextField(name, { name = it }, label = { Text("学校名称（保存到本地）") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                                item { OutlinedTextField(portal, { portal = it }, label = { Text("教务入口网址") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                                item { OutlinedTextField(pJs, { pJs = it }, label = { Text("scheduleHtmlProvider.js") }, modifier = Modifier.fillMaxWidth().height(90.dp)) }
                                item { OutlinedTextField(parseJs, { parseJs = it }, label = { Text("scheduleHtmlParser.js *") }, modifier = Modifier.fillMaxWidth().height(110.dp)) }
                                item { OutlinedTextField(tJs, { tJs = it }, label = { Text("scheduleTimer.js（可选）") }, modifier = Modifier.fillMaxWidth().height(80.dp)) }
                            }
                        },
                        dismissButton = { TextButton(onClick = { showAiScriptDialog = false }) { Text("取消") } },
                        confirmButton = {
                            TextButton(enabled = parseJs.isNotBlank(), onClick = {
                                val entry = SchoolEntry(
                                    id = "custom_${System.currentTimeMillis()}",
                                    name = name.trim().ifEmpty { "自定义学校" },
                                    systemType = "aischedule",
                                    portalUrl = portal.trim(),
                                    desktopUa = true,
                                    notes = "本地保存的 AISchedule 兼容脚本",
                                    providerJs = pJs,
                                    parserJs = parseJs,
                                    timerJs = tJs.takeIf { it.isNotBlank() }
                                )
                                registryStore.saveCustomEntry(entry)
                                allSchools = registryStore.loadAllMerged()
                                activeSchool = entry
                                urlText = entry.portalUrl
                                selectedAdapter = PortalAdapterType.AISCHEDULE
                                providerJs = pJs
                                customJs = parseJs
                                timerJs = tJs
                                showAiScriptDialog = false
                                showWebViewStage = true
                            }) { Text("保存并打开") }
                        }
                    )
                }

                if (showRemoteUrlDialog) {
                    var remoteUrl by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { showRemoteUrlDialog = false },
                        title = { Text("订阅开源脚本注册表 JSON") },
                        text = {
                            OutlinedTextField(
                                value = remoteUrl,
                                onValueChange = { remoteUrl = it },
                                label = { Text("GitHub Raw / HTTPS JSON 地址") },
                                placeholder = { Text("https://raw.githubusercontent.com/.../school_registry.json") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        dismissButton = { TextButton(onClick = { showRemoteUrlDialog = false }) { Text("取消") } },
                        confirmButton = {
                            TextButton(enabled = remoteUrl.startsWith("http"), onClick = {
                                val target = remoteUrl.trim()
                                showRemoteUrlDialog = false
                                CoroutineScope(Dispatchers.IO).launch {
                                    val count = runCatching {
                                        val body = URL(target).readText(Charsets.UTF_8)
                                        registryStore.mergeRemoteEntries(body)
                                    }.getOrDefault(-1)
                                    withContext(Dispatchers.Main) {
                                        if (count > 0) {
                                            allSchools = registryStore.loadAllMerged()
                                            Toast.makeText(this@PortalImportActivity, "已同步 $count 所学校配置", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(this@PortalImportActivity, "拉取或解析失败，请检查链接格式", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }) { Text("同步") }
                        }
                    )
                }

                if (showCustomJsDialog) {
                    AlertDialog(
                        onDismissRequest = { showCustomJsDialog = false },
                        title = { Text("自定义 JS 解析脚本") },
                        text = {
                            OutlinedTextField(
                                value = customJs,
                                onValueChange = { customJs = it },
                                modifier = Modifier.fillMaxWidth().height(200.dp),
                                placeholder = { Text("return { courses: [...], unscheduled: [...] };") }
                            )
                        },
                        confirmButton = { TextButton(onClick = { showCustomJsDialog = false }) { Text("确定") } }
                    )
                }

                previewResult?.let { result ->
                    var syncSectionTimes by remember(result) { mutableStateOf(!result.sectionTimes.isNullOrEmpty()) }
                    var syncCurrentWeek by remember(result) { mutableStateOf(result.currentWeek != null) }
                    AlertDialog(
                        onDismissRequest = { previewResult = null },
                        title = {
                            Text("识别到 ${result.courses.size} 条课表" + if (result.unscheduledCourses.isNotEmpty()) " + ${result.unscheduledCourses.size} 门未排课" else "")
                        },
                        text = {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                                ) {
                                    Text("清空现有课表并覆盖导入", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                                }
                                if (!result.sectionTimes.isNullOrEmpty()) {
                                    val first = WeekMaskUtils.formatMinuteOfDay(result.sectionTimes.first().startMinuteOfDay)
                                    val last = WeekMaskUtils.formatMinuteOfDay(result.sectionTimes.last().endMinuteOfDay)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                                    ) {
                                        Text("同步教务作息（${result.sectionTimes.size}节 $first-$last）", modifier = Modifier.weight(1f), fontSize = 12.sp)
                                        Switch(checked = syncSectionTimes, onCheckedChange = { syncSectionTimes = it })
                                    }
                                }
                                if (result.currentWeek != null) {
                                    val semLabel = result.semesterName?.let { "$it " }.orEmpty()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                                    ) {
                                        Text("校准周次（${semLabel}第${result.currentWeek}周）", modifier = Modifier.weight(1f), fontSize = 12.sp)
                                        Switch(checked = syncCurrentWeek, onCheckedChange = { syncCurrentWeek = it })
                                    }
                                }
                                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                                    itemsIndexed(result.courses) { idx, c ->
                                        val checked = selectedFlags.getOrElse(idx) { true }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { if (idx < selectedFlags.size) selectedFlags[idx] = it }
                                            )
                                            Column {
                                                Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text(
                                                    "${WeekMaskUtils.dayOfWeekLabel(c.dayOfWeek)} 第${c.startSection}-${c.endSection}节 · ${WeekMaskUtils.formatWeeks(c.weeksMask)} · ${c.location}",
                                                    fontSize = 11.sp,
                                                    color = colors.textSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    if (result.unscheduledCourses.isNotEmpty()) {
                                        item {
                                            Text(
                                                "未排时间课程（将自动收入折叠区）：",
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.accent,
                                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                            )
                                        }
                                        items(result.unscheduledCourses) { u ->
                                            Text("• ${u.name}${if (u.teacher.isNotBlank()) "（${u.teacher}）" else ""}", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        },
                        dismissButton = { TextButton(onClick = { previewResult = null }) { Text("取消") } },
                        confirmButton = {
                            TextButton(onClick = {
                                val chosen = result.courses.filterIndexed { idx, _ -> selectedFlags.getOrElse(idx) { false } }
                                val finalResult = result.copy(
                                    courses = chosen,
                                    sectionTimes = if (syncSectionTimes) result.sectionTimes else null,
                                    semesterStartEpochDay = if (syncCurrentWeek) result.semesterStartEpochDay else null,
                                    semesterName = if (syncCurrentWeek) result.semesterName else null
                                )
                                val resultJson = json.encodeToString(finalResult)
                                val outIntent = Intent().apply {
                                    putExtra(EXTRA_IMPORT_RESULT_JSON, resultJson)
                                    putExtra(EXTRA_REPLACE_EXISTING, replaceExisting)
                                }
                                cleanupAndFinish(Activity.RESULT_OK, outIntent)
                            }) {
                                Text("确认导入 (${selectedFlags.count { it } + result.unscheduledCourses.size})")
                            }
                        }
                    )
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createHardenedWebView(
        ctx: android.content.Context,
        initialUrl: String,
        initialDesktop: Boolean,
        onUrlChange: (String) -> Unit,
        onLoadingChange: (Boolean) -> Unit,
        onProgress: (Int) -> Unit,
        onMainError: (String?) -> Unit,
        onSslPrompt: (PendingSslPrompt) -> Unit,
        onJsDialog: (PendingJsDialog) -> Unit,
        onConsoleError: (String) -> Unit
    ): WebView {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        return WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            // Required for HTTPS CAS/WebVPN redirecting into HTTP campus portals or loading HTTP scripts
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            if (initialDesktop) settings.userAgentString = DESKTOP_UA

            // Critical for CAS cross-domain ticket & session cookies (e.g. cas.hbu.edu.cn -> zhjw.hbu.cn)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(JsBridge(), "GlintScheduleBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                        return false // let WebView handle normally (preserving CAS POST/redirect/cookie chain)
                    }
                    // Safely swallow non-http schemes like wxwork://, weixin://, intent:// so CAS never blanks out
                    Toast.makeText(
                        this@PortalImportActivity,
                        "已拦截外部协议跳转（$scheme://），请在网页内使用账号密码登录",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    onLoadingChange(true)
                    if (!url.isNullOrBlank()) onUrlChange(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    onLoadingChange(false)
                    if (!url.isNullOrBlank()) onUrlChange(url)
                    // Persist CAS session cookies immediately across redirects
                    CookieManager.getInstance().flush()
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        val desc = error?.description?.toString().orEmpty()
                        val hint = when {
                            desc.contains("ERR_NAME_NOT_RESOLVED", true) || desc.contains("TIMEOUT", true) || desc.contains("TIMED_OUT", true) ->
                                "连接教务失败（$desc）。若你在校外，请返回切换「WebVPN/校外入口」或尝试点右侧“切HTTP/S”。"
                            desc.contains("ERR_CLEARTEXT", true) ->
                                "系统拦截了 HTTP 明文请求，请点击右侧“切HTTP/S”。"
                            else -> "页面加载失败：$desc"
                        }
                        onMainError(hint)
                    }
                }

                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                    if (request?.isForMainFrame == true) {
                        val code = errorResponse?.statusCode ?: return
                        if (code >= 400) {
                            onMainError("服务器返回 HTTP $code。如刚通过 CAS 登录出现异常，可尝试右上角「清除 Cookie」后重试。")
                        }
                    }
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    if (handler == null) return
                    val host = error?.url?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() } ?: "未知站点"
                    val reason = when (error?.primaryError) {
                        SslError.SSL_UNTRUSTED -> "证书链不受信任"
                        SslError.SSL_EXPIRED -> "证书已过期"
                        SslError.SSL_IDMISMATCH -> "域名不匹配"
                        SslError.SSL_NOTYETVALID -> "证书尚未生效"
                        else -> "SSL 错误"
                    }
                    pendingSslHandler = handler
                    onSslPrompt(PendingSslPrompt(handler, host, reason))
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    onMainError("渲染进程异常重启，请重新打开该学校页面。")
                    destroyWebView()
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onProgress(newProgress)
                }

                // Critical for CAS / WebVPN portals that open timetable via window.open or target="_blank"
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    val mainWv = view ?: return false
                    val transport = WebView(ctx).apply {
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                val target = req?.url?.toString()
                                if (!target.isNullOrBlank() && (target.startsWith("http://") || target.startsWith("https://"))) {
                                    mainWv.loadUrl(target)
                                }
                                v?.destroy()
                                return true
                            }
                        }
                    }
                    val t = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    t.webView = transport
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    onJsDialog(PendingJsDialog(message = message.orEmpty(), jsResult = result))
                    return true
                }

                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    onJsDialog(PendingJsDialog(message = message.orEmpty(), isConfirm = true, jsResult = result))
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?
                ): Boolean {
                    onJsDialog(
                        PendingJsDialog(
                            message = message.orEmpty(),
                            isPrompt = true,
                            defaultValue = defaultValue.orEmpty(),
                            jsPromptResult = result
                        )
                    )
                    return true
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        onConsoleError("[JS] ${consoleMessage.message()} (${consoleMessage.lineNumber()})")
                    }
                    return false
                }
            }

            if (initialUrl.startsWith("http") && initialUrl.length > 10) {
                loadUrl(initialUrl)
            }
            webViewRef = this
        }
    }

    private fun cleanupAndFinish(resultCode: Int, data: Intent? = null) {
        if (data != null) setResult(resultCode, data) else setResult(resultCode)
        destroyWebView()
        finish()
    }

    private fun destroyWebView() {
        pendingSslHandler?.cancel()
        pendingSslHandler = null
        webViewRef?.let { wv ->
            runCatching {
                wv.removeJavascriptInterface("GlintScheduleBridge")
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.clearCache(true)
                wv.removeAllViews()
                wv.destroy()
            }
        }
        webViewRef = null
    }

    override fun onDestroy() {
        destroyWebView()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_IMPORT_RESULT_JSON = "extra_import_result_json"
        const val EXTRA_REPLACE_EXISTING = "extra_replace_existing"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}
