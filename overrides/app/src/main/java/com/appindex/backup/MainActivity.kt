package com.appindex.backup

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.appindex.backup.core.AppScanner
import com.appindex.backup.core.BackupArchiveExporter
import com.appindex.backup.core.LcAppsImporter
import com.appindex.backup.data.AppDatabase
import com.appindex.backup.data.AppRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var database: AppDatabase
    private lateinit var statusText: TextView
    private lateinit var totalValue: TextView
    private lateinit var installedValue: TextView
    private lateinit var savedValue: TextView
    private lateinit var resultText: TextView
    private lateinit var footerText: TextView
    private lateinit var searchInput: EditText
    private lateinit var scanButton: Button
    private lateinit var importButton: Button
    private lateinit var exportButton: Button
    private lateinit var listView: ListView
    private lateinit var listAdapter: AppsAdapter

    private val queryExecutor = Executors.newSingleThreadExecutor()
    private val scanExecutor = Executors.newSingleThreadExecutor()
    private val iconExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconCache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private var activeFilter = FILTER_ALL
    private var currentQuery = ""
    private var favoritePackageNames: Set<String> = emptySet()
    private var lastBackupInfo: TextView? = null
    private var currentOffset = 0
    private var totalMatches = 0
    private var hasMore = false
    private var pageLoading = false
    private var isScanning = false
    private var listGeneration = 0
    private var searchRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = AppDatabase(this)
        window.statusBarColor = 0xFF0B1513.toInt()
        window.navigationBarColor = 0xFF0B1513.toInt()
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = 0
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        buildScreen()

        // Existing inventories are refreshed by package broadcasts and WorkManager.
        // A full scan on every launch made the previous version unnecessarily slow.
        queryExecutor.execute {
            if (database.counts().first == 0) {
                runOnUiThread { scanNow(showInitialMessage = true) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::database.isInitialized && ::listAdapter.isInitialized) {
            refreshSummary()
            loadApps(reset = true)
        }
    }

    private lateinit var screenHost: FrameLayout
    private lateinit var bottomNavigation: LinearLayout
    private var currentPage = "home"
    private var showSystemApps = false

    private fun buildScreen() {
        setContentView(R.layout.activity_main)
        screenHost = findViewById(R.id.screenHost)
        bottomNavigation = findViewById(R.id.bottomNavigation)
        showSystemApps = getSharedPreferences("app_ui", MODE_PRIVATE).getBoolean("show_system_apps", false)
        buildBottomNavigation()
        showPage("home")
    }

    private fun buildBottomNavigation() {
        bottomNavigation.removeAllViews()
        val items = listOf(
            Triple("home", "▦", "التطبيقات"),
            Triple("backup", "⬡", "النسخ"),
            Triple("sources", "⌁", "المصادر"),
            Triple("settings", "⚙", "الإعدادات")
        )
        items.forEach { (page, symbol, label) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(5), dp(3), dp(5))
                isClickable = true
                isFocusable = true
                setOnClickListener { showPage(page) }
            }
            val icon = textView(symbol, 19f, if (page == currentPage) COLOR_PRIMARY else COLOR_MUTED, true)
            icon.gravity = Gravity.CENTER
            val caption = textView(label, 9f, if (page == currentPage) COLOR_PRIMARY else COLOR_MUTED, page == currentPage)
            caption.gravity = Gravity.CENTER
            item.addView(icon, matchWrap())
            item.addView(caption, LinearMatchWrap().apply { topMargin = dp(2) })
            bottomNavigation.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun showPage(page: String) {
        currentPage = page
        screenHost.removeAllViews()
        val view = when (page) {
            "apps" -> buildHomePage()
            "sources" -> buildSourcesPage()
            "backup" -> buildBackupPage()
            "settings" -> buildSettingsPage()
            "analyze" -> buildHomePage()
            else -> buildHomePage()
        }
        screenHost.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        buildBottomNavigation()
        if (page == "apps" || page == "home") loadApps(reset = true)
        if (page == "home" || page == "backup") refreshSummary()
    }

    private fun pageColumn(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(17), dp(7), dp(17), dp(10))
        setBackgroundColor(COLOR_BACKGROUND)
    }

    private fun scrollPage(content: View): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun heading(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(textView(title, 21f, COLOR_TEXT, true), matchWrap())
            addView(textView(subtitle, 11f, COLOR_MUTED), LinearMatchWrap().apply { topMargin = dp(4) })
            setPadding(dp(2), dp(8), dp(2), dp(14))
        }

    private fun panel(title: String, description: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(COLOR_SURFACE, dp(19))
            elevation = dp(1).toFloat()
            addView(textView(title, 13f, COLOR_TEXT, true), matchWrap())
            addView(textView(description, 11f, COLOR_MUTED).apply {
                setLineSpacing(dp(3).toFloat(), 1f)
            }, LinearMatchWrap().apply { topMargin = dp(6) })
        }

    private fun buildHomePage(): View {
        activeFilter = FILTER_ALL
        currentQuery = ""
        val content = pageColumn()
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(17))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF104F49.toInt(), 0xFF18776C.toInt())
            ).apply { cornerRadius = dp(25).toFloat() }
        }
        hero.addView(textView("●  ملخص الفهرس", 11f, 0xFFD1E7E1.toInt(), true), matchWrap())
        hero.addView(textView("كل تطبيقاتك في مكان واحد.", 22f, Color.WHITE, true),
            LinearMatchWrap().apply { topMargin = dp(9) })
        hero.addView(textView("بيانات وأيقونات فقط · دون ملفات APK", 10f, 0xFFD3E8E3.toInt()),
            LinearMatchWrap().apply { topMargin = dp(5) })
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(17), 0, 0)
        }
        totalValue = homeMetric(stats, "كل السجلات")
        installedValue = homeMetric(stats, "مثبتة الآن")
        savedValue = homeMetric(stats, "مفضلة")
        hero.addView(stats, matchWrap())
        val heroAction = actionButton("تحليل رابط التطبيق  ←", Color.WHITE, COLOR_PRIMARY_DARK) {
            showPage("analyze")
        }
        heroAction.textSize = 11f
        hero.addView(heroAction, LinearMatchWrap().apply { topMargin = dp(14) })
        content.addView(hero, LinearMatchWrap().apply { bottomMargin = dp(13) })

        content.addView(textView("اختصارات", 16f, COLOR_TEXT, true),
            LinearMatchWrap().apply { bottomMargin = dp(9); topMargin = dp(7) })
        val shortcuts = listOf(
            Triple("تحديد مصدر تطبيق", "ألصق رابط التطبيق", "analyze"),
            Triple("النسخ الاحتياطي", "حفظ أو استيراد الفهرس", "backup")
        )
        val shortcutRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        shortcuts.forEach { (title, desc, target) ->
            val card = panel(title, desc).apply {
                isClickable = true
                setOnClickListener { showPage(target) }
            }
            shortcutRow.addView(card, LinearLayout.LayoutParams(0, dp(100), 1f).apply {
                marginStart = dp(5); marginEnd = dp(5)
            })
        }
        content.addView(shortcutRow, LinearMatchWrap().apply { bottomMargin = dp(12) })

        val recentHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        recentHeader.addView(textView("التطبيقات الأخيرة", 16f, COLOR_TEXT, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val viewAll = TextView(this).apply {
            text = "عرض الكل"
            textSize = 11f
            setTextColor(COLOR_PRIMARY)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setOnClickListener { showPage("apps") }
        }
        recentHeader.addView(viewAll, wrapParams())
        content.addView(recentHeader, LinearMatchWrap().apply { bottomMargin = dp(9) })

        searchInput = EditText(this).apply {
            textSize = 13f
            setSingleLine(true)
            hint = "ابحث عن تطبيق أو حزمة..."
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_HINT)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = rounded(COLOR_SURFACE_2, dp(15))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        content.addView(searchInput, LinearMatchWrap().apply { bottomMargin = dp(7) })
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        addFilterChip(filters, "الكل", FILTER_ALL)
        addFilterChip(filters, "تطبيقاتي", FILTER_USER)
        addFilterChip(filters, "محفوظة", FILTER_SAVED)
        addFilterChip(filters, "النظام", FILTER_SYSTEM)
        content.addView(filters, LinearMatchWrap().apply { bottomMargin = dp(8) })
        resultText = textView("— نتيجة", 10f, COLOR_MUTED)
        content.addView(resultText, LinearMatchWrap().apply { bottomMargin = dp(6) })
        listView = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(8)
            cacheColorHint = Color.TRANSPARENT
            isVerticalScrollBarEnabled = false
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            isNestedScrollingEnabled = false
        }
        listAdapter = AppsAdapter()
        listView.adapter = listAdapter
        content.addView(listView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(430)))
        footerText = textView(" ", 10f, COLOR_MUTED)
        footerText.gravity = Gravity.CENTER
        content.addView(footerText, matchWrap())
        statusText = textView("الفهرس المحلي جاهز.", 10f, COLOR_MUTED)
        content.addView(statusText, LinearMatchWrap().apply { topMargin = dp(5) })
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchRunnable?.let(mainHandler::removeCallbacks)
                val task = Runnable { currentQuery = s?.toString().orEmpty(); loadApps(true) }
                searchRunnable = task
                mainHandler.postDelayed(task, SEARCH_DEBOUNCE_MS)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        scroll.addView(content)
        return scroll
    }
    private fun homeMetric(parent: LinearLayout, label: String): TextView {
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val value = textView("—", 22f, Color.WHITE, true)
        block.addView(value, matchWrap())
        block.addView(textView(label, 10f, 0xFFD2E6E2.toInt()), LinearMatchWrap().apply { topMargin = dp(4) })
        parent.addView(block, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return value
    }

    private fun buildAppsPage(): View {
        val root = pageColumn()
        root.addView(heading("فهرس التطبيقات", "استعرض التطبيقات وابحث عنها وافتح تفاصيل كل تطبيق."), matchWrap())
        val search = EditText(this).apply {
            textSize = 13f
            setSingleLine(true)
            hint = "اسم التطبيق أو اسم الحزمة..."
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_HINT)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(COLOR_SURFACE_2, dp(15))
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(search, LinearMatchWrap().apply { bottomMargin = dp(9) })
        searchInput = search
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        activeFilter = FILTER_ALL
        currentQuery = ""
        addFilterChip(filters, "تطبيقاتي", FILTER_USER)
        addFilterChip(filters, "الكل", FILTER_ALL)
        addFilterChip(filters, "المحفوظة", FILTER_SAVED)
        addFilterChip(filters, "النظام", FILTER_SYSTEM)
        root.addView(filters, LinearMatchWrap().apply { bottomMargin = dp(11) })
        val listHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        listHeader.addView(textView("قائمة التطبيقات", 15f, COLOR_TEXT, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        resultText = textView("—", 10f, COLOR_MUTED)
        listHeader.addView(resultText, wrapParams())
        root.addView(listHeader, LinearMatchWrap().apply { bottomMargin = dp(7) })
        listView = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(8)
            cacheColorHint = Color.TRANSPARENT
            isVerticalScrollBarEnabled = false
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        listAdapter = AppsAdapter()
        listView.adapter = listAdapter
        root.addView(listView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        footerText = textView(" ", 10f, COLOR_MUTED)
        footerText.gravity = Gravity.CENTER
        root.addView(footerText, matchWrap())
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchRunnable?.let(mainHandler::removeCallbacks)
                val task = Runnable { currentQuery = s?.toString().orEmpty(); loadApps(reset = true) }
                searchRunnable = task
                mainHandler.postDelayed(task, SEARCH_DEBOUNCE_MS)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { currentQuery = search.text.toString(); loadApps(true); true } else false
        }
        listView.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, scrollState: Int) = Unit
            override fun onScroll(view: android.widget.AbsListView?, firstVisibleItem: Int, visibleItemCount: Int, totalItemCount: Int) {
                if (visibleItemCount > 0 && firstVisibleItem + visibleItemCount >= totalItemCount - 6) loadApps(false)
            }
        })
        return root
    }

    private fun buildBackupPage(): View {
        val content = pageColumn()
        content.addView(heading("النسخ الاحتياطي", "حماية بيانات الفهرس ونقلها بين الأجهزة."), matchWrap())
        content.addView(panel("نسخة الفهرس", "تتضمن النسخة معلومات التطبيقات وأيقوناتها فقط، ولا تتضمن ملفات APK."),
            LinearMatchWrap().apply { bottomMargin = dp(11) })
        val create = actionButton("إنشاء نسخة احتياطية", COLOR_PRIMARY, Color.WHITE) { chooseExportFile() }
        exportButton = create
        content.addView(create, LinearMatchWrap().apply { bottomMargin = dp(9) })
        val importExport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val import = actionButton("استيراد نسخة", COLOR_SOFT, COLOR_PRIMARY) { chooseImportFile() }
        importButton = import
        val exportAgain = actionButton("تصدير نسخة", COLOR_SOFT, COLOR_PRIMARY) { chooseExportFile() }
        importExport.addView(import, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5) })
        importExport.addView(exportAgain, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5) })
        content.addView(importExport, LinearMatchWrap().apply { bottomMargin = dp(12) })
        content.addView(panel("فحص التطبيقات", "قارن التطبيقات المثبتة مع الفهرس واكتشف التطبيقات الجديدة أو التي تغير إصدارها."),
            LinearMatchWrap().apply { bottomMargin = dp(9) })
        val scan = actionButton("فحص التطبيقات الآن", COLOR_SOFT, COLOR_PRIMARY) { scanNow() }
        scanButton = scan
        content.addView(scan, LinearMatchWrap().apply { bottomMargin = dp(13) })
        content.addView(textView("آخر نسخة احتياطية", 13f, COLOR_TEXT, true),
            LinearMatchWrap().apply { bottomMargin = dp(6) })
        lastBackupInfo = textView("", 11f, COLOR_MUTED)
        lastBackupInfo?.setPadding(dp(13), dp(13), dp(13), dp(13))
        lastBackupInfo?.background = rounded(COLOR_SURFACE, dp(15))
        content.addView(lastBackupInfo, matchWrap())
        refreshBackupStatus()
        statusText = textView("جاهز لإدارة النسخ الاحتياطية.", 10.5f, COLOR_MUTED)
        content.addView(statusText, LinearMatchWrap().apply { topMargin = dp(11) })
        return scrollPage(content)
    }

    private fun refreshBackupStatus() {
        val time = getSharedPreferences("backup_history", MODE_PRIVATE).getLong("last_backup_at", 0L)
        val count = getSharedPreferences("backup_history", MODE_PRIVATE).getInt("last_backup_count", 0)
        lastBackupInfo?.text = if (time <= 0L) {
            "لا توجد نسخة احتياطية منشأة بعد."
        } else {
            "آخر تصدير: " + SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(time)) +
                "\nالسجلات: " + count + "\nالمحتوى: بيانات وأيقونات فقط"
        }
    }

    private fun buildSourcesPage(): View {
        val content = pageColumn()
        content.addView(heading("مصادر التطبيقات", "المتاجر والمواقع التي يمكن ربط التطبيقات بها وتوثيق مصدرها."), matchWrap())
        content.addView(panel("مصادر التطبيقات", "يمكنك تفعيل المصدر أو تعطيله، أو ربطه بتطبيق من الفهرس. حفظ المصدر لا يعني تنزيل التطبيق أو تثبيته."),
            LinearMatchWrap().apply { bottomMargin = dp(11) })
        val sourceList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(14), dp(4))
            background = rounded(Color.WHITE, dp(18))
            elevation = dp(1).toFloat()
        }
        val entries = readSourceEntries()
        if (entries.isEmpty()) {
            sourceList.addView(textView("لا توجد مصادر بعد.", 11f, COLOR_MUTED).apply {
                setPadding(dp(8), dp(15), dp(8), dp(15))
            }, matchWrap())
        } else {
            entries.forEachIndexed { index, source ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(3), dp(10), dp(3), dp(10))
                    isClickable = true
                    setOnClickListener { showSourceActions(source) }
                }
                val logo = TextView(this).apply {
                    text = source.name.firstOrNull()?.uppercaseChar()?.toString() ?: "↗"
                    textSize = 15f
                    gravity = Gravity.CENTER
                    setTextColor(COLOR_PRIMARY)
                    background = rounded(COLOR_TINT, dp(12))
                }
                row.addView(logo, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(10) })
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                details.addView(textView(source.name, 12.5f, COLOR_TEXT, true), matchWrap())
                details.addView(textView(Uri.parse(source.url).host.orEmpty(), 9.5f, COLOR_MUTED),
                    LinearMatchWrap().apply { topMargin = dp(3) })
                row.addView(details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val state = textView(if (source.enabled) "مفعّل" else "متوقف", 9f,
                    if (source.enabled) COLOR_PRIMARY else COLOR_MUTED, true)
                state.setPadding(dp(8), dp(5), dp(8), dp(5))
                state.background = rounded(if (source.enabled) COLOR_TINT else 0xFFF0F1F2.toInt(), dp(9))
                row.addView(state, wrapParams())
                sourceList.addView(row, matchWrap())
                if (index != entries.lastIndex) {
                    sourceList.addView(View(this).apply { setBackgroundColor(0xFFE7EEEB.toInt()) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
                }
            }
        }
        content.addView(sourceList, matchWrap())
        val add = actionButton("＋ إضافة مصدر يدويًا", COLOR_PRIMARY, Color.WHITE) { showAddSourceDialog() }
        content.addView(add, LinearMatchWrap().apply { topMargin = dp(12) })
        content.addView(panel("مصادر مكتشفة من الروابط", "عند تحليل رابط معروف يمكنك ربطه بتطبيق من الفهرس. ويمكنك تسجيل موقع غير معروف يدويًا ثم ربطه."),
            LinearMatchWrap().apply { topMargin = dp(13) })
        return scrollPage(content)
    }

    private fun defaultSourceEntries(): List<SourceEntry> = listOf(
        SourceEntry("Google Play", "https://play.google.com", "متجر تطبيقات", true, true),
        SourceEntry("F-Droid", "https://f-droid.org", "مستودع مفتوح المصدر", true, true),
        SourceEntry("GitHub", "https://github.com", "مستودع برمجي / صفحة إصدار", true, true),
        SourceEntry("APKMirror", "https://apkmirror.com", "موقع تطبيقات", true, true),
        SourceEntry("APKPure", "https://apkpure.com", "موقع تطبيقات", true, true),
        SourceEntry("Uptodown", "https://uptodown.com", "متجر تطبيقات", true, true),
        SourceEntry("Huawei AppGallery", "https://appgallery.huawei.com", "متجر تطبيقات", true, true),
        SourceEntry("Samsung Galaxy Store", "https://galaxystore.samsung.com", "متجر تطبيقات", true, true),
        SourceEntry("Amazon Appstore", "https://amazon.com", "متجر تطبيقات", true, true)
    )

    private fun readSourceEntries(): MutableList<SourceEntry> {
        val prefs = getSharedPreferences("app_sources", MODE_PRIVATE)
        val raw = prefs.getString("sources_json", null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultSourceEntries().toMutableList()
            saveSourceEntries(defaults)
            return defaults
        }
        return runCatching {
            val array = org.json.JSONArray(raw)
            MutableList(array.length()) { index ->
                val item = array.getJSONObject(index)
                SourceEntry(
                    name = item.optString("name"),
                    url = item.optString("url"),
                    type = item.optString("type", "مصدر آخر"),
                    enabled = item.optBoolean("enabled", true),
                    builtIn = item.optBoolean("builtIn", false)
                )
            }.filter { it.name.isNotBlank() && it.url.isNotBlank() }.toMutableList()
        }.getOrElse { defaultSourceEntries().toMutableList() }
    }

    private fun saveSourceEntries(entries: List<SourceEntry>) {
        val array = org.json.JSONArray()
        entries.forEach { source ->
            array.put(org.json.JSONObject().apply {
                put("name", source.name)
                put("url", source.url)
                put("type", source.type)
                put("enabled", source.enabled)
                put("builtIn", source.builtIn)
            })
        }
        getSharedPreferences("app_sources", MODE_PRIVATE).edit()
            .putString("sources_json", array.toString()).apply()
    }

    private fun showSourceActions(source: SourceEntry) {
        val actions = mutableListOf(
            "ربط تطبيق بهذا المصدر",
            if (source.enabled) "تعطيل المصدر" else "تفعيل المصدر",
            "تعديل بيانات المصدر"
        )
        if (!source.builtIn) actions += "حذف المصدر"
        AlertDialog.Builder(this)
            .setTitle(source.name)
            .setItems(actions.toTypedArray()) { _, which ->
                when (actions[which]) {
                    "ربط تطبيق بهذا المصدر" -> associateSourceWithApp(source.name)
                    "تعطيل المصدر", "تفعيل المصدر" -> {
                        val entries = readSourceEntries()
                        val index = entries.indexOfFirst { it.url == source.url && it.name == source.name }
                        if (index >= 0) {
                            entries[index] = entries[index].copy(enabled = !entries[index].enabled)
                            saveSourceEntries(entries)
                            showPage("sources")
                        }
                    }
                    "تعديل بيانات المصدر" -> showAddSourceDialog(source)
                    "حذف المصدر" -> AlertDialog.Builder(this)
                        .setMessage("حذف المصدر من القائمة؟ لن يتم حذف سجل التطبيقات المرتبط به.")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف") { _, _ ->
                            saveSourceEntries(readSourceEntries().filterNot { it.name == source.name && it.url == source.url })
                            showPage("sources")
                        }.show()
                }
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun showAddSourceDialog(existing: SourceEntry? = null, detected: LinkAnalysis? = null) {
        val name = EditText(this).apply {
            hint = "مثال: متجري الخاص"
            setText(existing?.name ?: (detected?.sourceName ?: detected?.host).orEmpty())
        }
        val url = EditText(this).apply {
            hint = "https://example.com"
            setText(existing?.url ?: detected?.let { "https://" + it.host }.orEmpty())
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val typeOptions = mutableListOf(
            "متجر تطبيقات",
            "مستودع مفتوح المصدر",
            "موقع المطور الرسمي",
            "موقع تحميل تطبيقات",
            "مصدر آخر"
        )
        val selectedType = existing?.type ?: detected?.sourceType.orEmpty()
        if (selectedType.isNotBlank() && selectedType !in typeOptions) typeOptions.add(0, selectedType)
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, typeOptions).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            setSelection(typeOptions.indexOf(selectedType).coerceAtLeast(0))
            background = rounded(Color.WHITE, dp(12))
            setPadding(dp(9), dp(4), dp(9), dp(4))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(2))
            addView(name)
            addView(url)
            addView(textView("نوع المصدر", 10f, COLOR_MUTED), LinearMatchWrap().apply { topMargin = dp(8) })
            addView(type, LinearMatchWrap().apply { topMargin = dp(4) })
        }
        val dialog = AlertDialog.Builder(this).setTitle(if (existing == null) "إضافة مصدر" else "تعديل المصدر")
            .setView(box)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newName = name.text.toString().trim()
                val rawUrl = url.text.toString().trim()
                val parsed = runCatching { Uri.parse(if (rawUrl.contains("://")) rawUrl else "https://$rawUrl") }.getOrNull()
                val host = parsed?.host?.lowercase(Locale.ROOT)
                if (newName.isBlank() || host.isNullOrBlank() || parsed?.scheme !in listOf("http", "https")) {
                    toast("أدخل اسمًا ورابط HTTP أو HTTPS صالحًا")
                    return@setOnClickListener
                }
                val entries = readSourceEntries()
                if (entries.any { it.url != existing?.url && Uri.parse(it.url).host.equals(host, true) }) {
                    toast("هذا النطاق مسجل بالفعل")
                    return@setOnClickListener
                }
                val item = SourceEntry(newName, parsed.toString(), type.selectedItem?.toString()?.ifBlank { "مصدر آخر" } ?: "مصدر آخر", true, existing?.builtIn ?: false)
                if (existing == null) entries.add(item)
                else {
                    val index = entries.indexOfFirst { it.url == existing.url && it.name == existing.name }
                    if (index >= 0) entries[index] = item
                }
                saveSourceEntries(entries)
                if (existing != null && existing.name != item.name) {
                    queryExecutor.execute { database.renameSource(existing.name, item.name) }
                }
                dialog.dismiss()
                showPage("sources")
                if (detected != null) associateSourceWithApp(item.name)
            }
        }
        dialog.show()
    }

    private fun associateSourceWithApp(sourceName: String) {
        queryExecutor.execute {
            val apps = database.listApps().filter { it.isPresent && !it.isSystemApp }
            mainHandler.post {
                if (apps.isEmpty()) {
                    toast("افحص التطبيقات أولًا")
                    return@post
                }
                val labels = apps.map { it.appName + "  ·  " + it.packageName }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("ربط $sourceName بتطبيق")
                    .setItems(labels) { _, which ->
                        val selected = apps[which]
                        queryExecutor.execute {
                            val changed = database.updateSource(selected.packageName, sourceName)
                            mainHandler.post {
                                toast(if (changed) "تم ربط المصدر بـ${selected.appName}" else "تعذر تحديث مصدر التطبيق")
                                if (currentPage == "apps" || currentPage == "home") loadApps(true)
                            }
                        }
                    }.setNegativeButton("إلغاء", null).show()
            }
        }
    }

    private fun buildAnalyzePage(): View {
        val content = pageColumn()
        content.addView(heading("تحديد مصدر التطبيق", "ضع رابط صفحة التطبيق أو رابط التحميل لمعرفة المتجر أو الموقع."), matchWrap())
        content.addView(panel("حلّل رابط التطبيق", "يدعم التعرف على المتاجر والمواقع المعروفة. التحليل يقرأ النطاق فقط ولا يفتح الرابط أو يثبت التطبيق."),
            LinearMatchWrap().apply { bottomMargin = dp(12) })
        val url = EditText(this).apply {
            hint = "https://play.google.com/store/apps/details?id=..."
            textSize = 12.5f
            setSingleLine(true)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(Color.WHITE, dp(14))
            setText(intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty())
        }
        val label = EditText(this).apply {
            hint = "اسم التطبيق (اختياري)"
            textSize = 12.5f
            setSingleLine(true)
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(Color.WHITE, dp(14))
        }
        content.addView(textView("رابط التطبيق", 11f, COLOR_TEXT, true), LinearMatchWrap().apply { bottomMargin = dp(5) })
        content.addView(url, LinearMatchWrap().apply { bottomMargin = dp(9) })
        content.addView(textView("اسم التطبيق (اختياري)", 11f, COLOR_TEXT, true), LinearMatchWrap().apply { bottomMargin = dp(5) })
        content.addView(label, LinearMatchWrap().apply { bottomMargin = dp(8) })
        val paste = actionButton("لصق الرابط من الحافظة", COLOR_SOFT, COLOR_PRIMARY) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val value = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (value.isBlank()) toast("الحافظة لا تحتوي على نص")
            else url.setText(value.trim())
        }
        content.addView(paste, LinearMatchWrap().apply { bottomMargin = dp(8) })
        val resultPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(Color.WHITE, dp(18))
        }
        val result = textView("الصق رابطًا ثم اضغط تحليل لتحديد المصدر.", 11.5f, COLOR_MUTED)
        result.setLineSpacing(dp(3).toFloat(), 1f)
        resultPanel.addView(result, matchWrap())
        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultPanel.addView(actions, LinearMatchWrap().apply { topMargin = dp(10) })
        val analyze = actionButton("تحليل الرابط وتحديد المصدر", COLOR_PRIMARY, Color.WHITE) {
            val analysis = analyzeAppLink(url.text.toString(), readSourceEntries())
            if (analysis == null) {
                result.text = "الرابط غير صالح. استخدم رابط HTTP أو HTTPS كاملًا يحتوي على نطاق صحيح."
                actions.removeAllViews()
                return@actionButton
            }
            val appName = label.text.toString().trim()
            result.text = buildString {
                append(if (analysis.isKnown) "المصدر المعروف: " + analysis.sourceName else "مصدر غير معروف")
                append("\nالنطاق: ").append(analysis.host)
                append("\nنوع المصدر: ").append(analysis.sourceType)
                append("\nمعرّف التطبيق: ").append(analysis.packageName.ifBlank { "غير متاح في الرابط" })
                if (analysis.repository.isNotBlank()) append("\nمستودع GitHub: ").append(analysis.repository)
                if (appName.isNotBlank()) append("\nاسم التطبيق: ").append(appName)
                if (analysis.isShort) append("\n\nهذا رابط مختصر؛ لم يتم تتبع وجهته النهائية.")
                append("\n\nتنبيه: تحديد النطاق لا يتحقق من سلامة الملف أو موثوقية التطبيق.")
            }
            actions.removeAllViews()
            val copy = actionButton("نسخ النتيجة", COLOR_SOFT, COLOR_PRIMARY) {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("تحليل مصدر التطبيق", result.text))
                toast("تم نسخ النتيجة")
            }
            actions.addView(copy, LinearMatchWrap().apply { bottomMargin = dp(7) })
            val next = if (analysis.isKnown) {
                actionButton("ربط النتيجة بتطبيق", COLOR_PRIMARY, Color.WHITE) {
                    associateSourceWithApp(analysis.sourceName ?: analysis.host)
                }
            } else {
                actionButton("تسجيل هذا المصدر", COLOR_SOFT, COLOR_PRIMARY) {
                    showAddSourceDialog(detected = analysis)
                }
            }
            actions.addView(next, matchWrap())
        }
        content.addView(analyze, LinearMatchWrap().apply { topMargin = dp(10); bottomMargin = dp(10) })
        content.addView(resultPanel, matchWrap())
        content.addView(panel("كيف يتم تحديد المصدر؟", "يقرأ التطبيق اسم النطاق ويقارنه بقائمة المصادر المحفوظة. لا يقوم بتنزيل التطبيق أو تثبيته ولا يفتح الرابط تلقائيًا."),
            LinearMatchWrap().apply { topMargin = dp(12) })
        return scrollPage(content)
    }

    private fun analyzeAppLink(raw: String, sources: List<SourceEntry>): LinkAnalysis? {
        val parsed = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT)
        val host = parsed.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        if (scheme !in listOf("http", "https") || host.isBlank()) return null
        val source = sources.firstOrNull { entry ->
            if (!entry.enabled) false else {
                val sourceHost = Uri.parse(entry.url).host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
                sourceHost.isNotBlank() && (host == sourceHost || host.endsWith(".$sourceHost"))
            }
        }
        val officialHosts = listOf(
            "mozilla.org", "videolan.org", "telegram.org", "signal.org",
            "whatsapp.com", "adguard.com", "termux.dev"
        )
        val official = officialHosts.firstOrNull { host == it || host.endsWith(".$it") }
        val sourceName = source?.name ?: official?.let {
            when (it) {
                "mozilla.org" -> "موقع Mozilla الرسمي"
                "videolan.org" -> "موقع VideoLAN الرسمي"
                "telegram.org" -> "موقع Telegram الرسمي"
                "signal.org" -> "موقع Signal الرسمي"
                "whatsapp.com" -> "موقع WhatsApp الرسمي"
                "adguard.com" -> "موقع AdGuard الرسمي"
                else -> "موقع Termux الرسمي"
            }
        }
        val sourceType = source?.type ?: if (official != null) "موقع المطور الرسمي" else "مصدر غير معروف"
        var packageName = parsed.getQueryParameter("id").orEmpty()
        if (packageName.isBlank() && host == "f-droid.org") {
            val parts = parsed.pathSegments
            val index = parts.indexOf("packages")
            if (index >= 0 && index + 1 < parts.size) packageName = parts[index + 1]
        }
        if (packageName.isBlank() && host.endsWith("apkpure.com")) {
            packageName = parsed.pathSegments.lastOrNull().orEmpty()
        }
        var repository = ""
        if (host == "github.com") {
            val parts = parsed.pathSegments
            if (parts.size >= 2) repository = parts[0] + "/" + parts[1].removeSuffix(".git")
        }
        val shortHosts = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "shorturl.at")
        return LinkAnalysis(
            url = parsed.toString(),
            host = host,
            sourceName = sourceName,
            sourceType = sourceType,
            packageName = packageName,
            repository = repository,
            isKnown = sourceName != null,
            isShort = host in shortHosts
        )
    }

    private fun buildSettingsPage(): View {
        val content = pageColumn()
        content.addView(heading("الإعدادات", "خيارات عرض الفهرس وسلوك التطبيق."), matchWrap())
        val system = android.widget.Switch(this).apply {
            text = "إظهار تطبيقات النظام"
            textSize = 13f
            isChecked = showSystemApps
            setTextColor(COLOR_TEXT)
            setPadding(dp(4), dp(10), dp(4), dp(10))
            setOnCheckedChangeListener { _, checked ->
                showSystemApps = checked
                getSharedPreferences("app_ui", MODE_PRIVATE).edit().putBoolean("show_system_apps", checked).apply()
                activeFilter = if (checked) FILTER_ALL else FILTER_USER
                if (currentPage == "apps" || currentPage == "home") loadApps(true)
            }
        }
        val card = panel("عرض التطبيقات", "تُخفى تطبيقات النظام افتراضيًا لتسهيل تصفح تطبيقات المستخدم.")
        card.addView(system, LinearMatchWrap().apply { topMargin = dp(8) })
        content.addView(card, LinearMatchWrap().apply { bottomMargin = dp(10) })
        content.addView(panel("الخصوصية", "الفهرس محلي. لا يتم رفع قائمة التطبيقات إلى خادم خارجي من خلال وظائف النسخ الأساسية."),
            LinearMatchWrap().apply { bottomMargin = dp(10) })
        content.addView(panel("الصلاحيات", "يعرض التطبيق الصلاحيات المطلوبة وحالتها قدر الإمكان، ثم يفتح شاشة إعدادات Android لتغييرها. لا يستطيع منح أو سحب صلاحيات تطبيق آخر مباشرة."),
            LinearMatchWrap().apply { bottomMargin = dp(10) })
        val version = runCatching {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        content.addView(panel("حول AppIndexBackup", "تطبيق Android أصلي لإدارة فهرس التطبيقات محليًا.\nالإصدار: " + version.ifBlank { "غير معروف" } + "\nالنسخ الاحتياطية لا تحتوي على ملفات APK."),
            matchWrap())
        return scrollPage(content)
    }

    private fun statBlock(parent: LinearLayout, caption: String): TextView {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val value = textView("—", 23f, Color.WHITE, true)
        column.addView(value, matchWrap())
        column.addView(textView(caption, 10.5f, Color.rgb(210, 228, 224)),
            LinearMatchWrap().apply { topMargin = dp(2) })
        parent.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return value
    }

    private fun statDivider(parent: LinearLayout) {
        parent.addView(View(this).apply { setBackgroundColor(Color.argb(80, 230, 245, 240)) },
            LinearLayout.LayoutParams(dp(1), dp(34)).apply { marginStart = dp(8); marginEnd = dp(8) })
    }

    private fun addFilterChip(parent: LinearLayout, title: String, filter: String) {
        val chip = TextView(this).apply {
            text = title
            textSize = 11.5f
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(8), dp(13), dp(8))
            isClickable = true
            isFocusable = true
            background = rounded(if (activeFilter == filter) COLOR_PRIMARY else Color.WHITE, dp(18))
            setTextColor(if (activeFilter == filter) Color.WHITE else COLOR_MUTED)
            tag = filter
            setOnClickListener {
                if (filter == FILTER_SYSTEM && !showSystemApps) {
                    toast("فعّل إظهار تطبيقات النظام من الإعدادات أولًا")
                    showPage("settings")
                    return@setOnClickListener
                }
                if (activeFilter != filter) {
                    activeFilter = filter
                    refreshFilterChips(parent)
                    loadApps(reset = true)
                }
            }
        }
        parent.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply {
            marginStart = dp(6)
        })
    }

    private fun refreshFilterChips(parent: LinearLayout) {
        for (i in 0 until parent.childCount) {
            val chip = parent.getChildAt(i) as? TextView ?: continue
            val selected = chip.tag == activeFilter
            chip.background = rounded(if (selected) COLOR_PRIMARY else Color.WHITE, dp(18))
            chip.setTextColor(if (selected) Color.WHITE else COLOR_MUTED)
        }
    }

    private fun actionButton(title: String, bg: Int, fg: Int, action: () -> Unit): Button =
        Button(this).apply {
            text = title
            textSize = 12f
            isAllCaps = false
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(5), 0, dp(5), 0)
            setTextColor(fg)
            background = rounded(bg, dp(13))
            stateListAnimator = null
            setOnClickListener { action() }
        }

    private fun refreshSummary() {
        queryExecutor.execute {
            val counts = database.counts()
            val events = database.eventCount()
            favoritePackageNames = database.favoritePackages()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                totalValue.text = counts.first.toString()
                installedValue.text = counts.second.toString()
                savedValue.text = counts.third.toString()
                if (!isScanning) statusText.text = "آخر تحديث محلي · " + events + " تغيير مسجل"
            }
        }
    }

    private fun loadApps(reset: Boolean) {
        if (!::listAdapter.isInitialized) return
        if (reset) {
            listGeneration++
            currentOffset = 0
            totalMatches = 0
            hasMore = false
            pageLoading = false
            listAdapter.submit(emptyList())
            footerText.text = "جارٍ تحميل النتائج…"
            resultText.text = "…"
        } else if (pageLoading || !hasMore) return

        val generation = listGeneration
        val offset = if (reset) 0 else currentOffset
        pageLoading = true
        val query = currentQuery
        val filter = when {
            activeFilter == FILTER_SYSTEM && !showSystemApps -> FILTER_USER
            activeFilter == FILTER_SAVED && !showSystemApps -> "saved_user"
            activeFilter == FILTER_ALL && !showSystemApps -> FILTER_USER
            else -> activeFilter
        }
        val pageLimit = if (currentPage == "home") HOME_PAGE_SIZE else PAGE_SIZE
        queryExecutor.execute {
            val total = database.countAppsPage(query, filter)
            val page = database.listAppsPage(query, filter, pageLimit, offset)
            val favorites = database.favoritePackages()
            runOnUiThread {
                if (isFinishing || isDestroyed || generation != listGeneration) return@runOnUiThread
                favoritePackageNames = favorites
                if (reset) listAdapter.submit(page) else listAdapter.append(page)
                totalMatches = total
                currentOffset = offset + page.size
                hasMore = currentPage != "home" && currentOffset < totalMatches
                pageLoading = false
                resultText.text = totalMatches.toString() + " نتيجة"
                footerText.text = when {
                    totalMatches == 0 -> " "
                    hasMore -> "تم عرض " + currentOffset + " من " + totalMatches + " · مرّر لتحميل المزيد"
                    else -> "تم عرض جميع النتائج · " + totalMatches + " تطبيق"
                }
            }
        }
    }

    private fun scanNow(showInitialMessage: Boolean = false) {
        if (isScanning) return
        isScanning = true
        setBusy(true)
        if (showInitialMessage) statusText.text = "يتم إنشاء الفهرس الأول…"
        scanExecutor.execute {
            try {
                val summary = AppScanner(applicationContext).scanAll { processed, total ->
                    if (processed == total || processed % PROGRESS_STEP == 0) {
                        runOnUiThread {
                            if (!isDestroyed) {
                                statusText.text = "يفحص التطبيقات… " + processed + " من " + total
                                if (processed == total || processed % (PROGRESS_STEP * 2) == 0) {
                                    refreshSummary()
                                    loadApps(reset = true)
                                }
                            }
                        }
                    }
                }
                runOnUiThread {
                    isScanning = false
                    setBusy(false)
                    refreshSummary()
                    loadApps(reset = true)
                    statusText.text = "اكتمل الفحص · " + summary.installed + " مثبت · " + summary.added + " جديد · " + summary.updated + " تغيّر · " + summary.removed + " أزيل"
                    toast("اكتمل فحص التطبيقات")
                }
            } catch (error: Exception) {
                runOnUiThread {
                    isScanning = false
                    setBusy(false)
                    refreshSummary()
                    statusText.text = "تعذر إكمال الفحص: " + (error.message ?: "خطأ غير معروف")
                    toast("تعذر إكمال الفحص")
                }
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        if (::scanButton.isInitialized) {
            scanButton.isEnabled = !busy
            scanButton.text = if (busy) "جارٍ الفحص…" else "فحص الآن"
            scanButton.alpha = if (busy) 0.72f else 1f
        }
        if (::importButton.isInitialized) importButton.isEnabled = !busy
        if (::exportButton.isInitialized) exportButton.isEnabled = !busy
    }

    private fun chooseImportFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    private fun chooseExportFile() {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "AppIndex-Backup-" + stamp + ".lcapps")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    @Deprecated("Uses the platform document picker for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        setBusy(true)
        scanExecutor.execute {
            try {
                when (requestCode) {
                    REQUEST_IMPORT -> {
                        val result = LcAppsImporter(applicationContext).importFrom(uri)
                        runOnUiThread {
                            setBusy(false)
                            refreshSummary()
                            loadApps(reset = true)
                            getSharedPreferences("backup_history", MODE_PRIVATE).edit()
                                .putLong("last_import_at", System.currentTimeMillis()).apply()
                            statusText.text = "استيراد مكتمل · " + result.imported + " جديد · " + result.duplicates + " موجود · " + result.icons + " أيقونة"
                            refreshBackupStatus()
                            toast("تم استيراد الأرشيف")
                        }
                    }
                    REQUEST_EXPORT -> {
                        val count = BackupArchiveExporter(applicationContext).exportTo(uri)
                        runOnUiThread {
                            setBusy(false)
                            getSharedPreferences("backup_history", MODE_PRIVATE).edit()
                                .putLong("last_backup_at", System.currentTimeMillis())
                                .putInt("last_backup_count", count).apply()
                            statusText.text = "تم تصدير " + count + " سجلًا مع الأيقونات المتاحة، دون ملفات APK."
                            refreshBackupStatus()
                            toast("اكتمل التصدير")
                        }
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    setBusy(false)
                    statusText.text = "فشلت العملية: " + (error.message ?: "خطأ غير معروف")
                    toast("تعذر إكمال العملية")
                }
            }
        }
    }

    private fun showAppDetails(app: AppRecord) {
        val favorite = database.isFavorite(app.packageName)
        val source = app.source.takeIf { it.isNotBlank() && it != "local" && it != "lcapps" } ?: "غير معروف"
        val dialog = android.app.Dialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(12), dp(18), dp(22))
            background = GradientDrawable().apply {
                setColor(COLOR_BACKGROUND)
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(),
                    0f, 0f, 0f, 0f)
            }
        }
        val handle = View(this).apply { background = rounded(0xFFD5DFDB.toInt(), dp(5)) }
        sheet.addView(handle, LinearLayout.LayoutParams(dp(42), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(15)
        })
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = rounded(COLOR_TINT, dp(16))
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        header.addView(icon, LinearLayout.LayoutParams(dp(58), dp(58)).apply { marginStart = dp(12) })
        bindIcon(icon, app)
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(textView(app.appName, 17f, COLOR_TEXT, true), matchWrap())
        titleBox.addView(textView(if (app.isPresent) "مثبت على الجهاز" else "محفوظ في الفهرس", 10f, COLOR_MUTED),
            LinearMatchWrap().apply { topMargin = dp(4) })
        header.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sheet.addView(header, matchWrap())
        val packageText = textView(app.packageName, 10f, COLOR_MUTED)
        packageText.textDirection = View.TEXT_DIRECTION_LTR
        packageText.setPadding(dp(3), dp(10), dp(3), dp(10))
        sheet.addView(packageText, matchWrap())

        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }
        fun detailCell(caption: String, value: String): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(COLOR_SURFACE_2, dp(13))
            addView(textView(caption, 9f, COLOR_MUTED), matchWrap())
            addView(textView(value, 11f, COLOR_TEXT, true), LinearMatchWrap().apply { topMargin = dp(5) })
        }
        val firstRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        firstRow.addView(detailCell("الإصدار", app.versionName.ifBlank { "غير معروف" }),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5) })
        firstRow.addView(detailCell("النوع", if (app.isSystemApp) "تطبيق نظام" else "تطبيق مستخدم"),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        grid.addView(firstRow, matchWrap())
        val secondRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        secondRow.addView(detailCell("المصدر", source),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5) })
        secondRow.addView(detailCell("آخر تحديث", formatDate(app.lastUpdatedAt)),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        grid.addView(secondRow, LinearMatchWrap().apply { topMargin = dp(6) })
        sheet.addView(grid, matchWrap())
        sheet.addView(textView("تُحفظ معلومات التطبيق وأيقونته فقط، ولا يتم حفظ ملف APK.", 10f, COLOR_MUTED),
            LinearMatchWrap().apply { topMargin = dp(8); bottomMargin = dp(9) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        val favoriteButton = actionButton(if (favorite) "★ إزالة" else "☆ مفضلة", COLOR_SOFT, COLOR_PRIMARY) {
            queryExecutor.execute {
                database.setFavorite(app.packageName, !favorite)
                favoritePackageNames = database.favoritePackages()
                mainHandler.post {
                    refreshSummary()
                    if (currentPage == "apps" || currentPage == "home") loadApps(true)
                    dialog.dismiss()
                    toast(if (favorite) "تمت الإزالة من المفضلة" else "أضيف التطبيق إلى المفضلة")
                }
            }
        }
        val permissionsButton = actionButton("الصلاحيات", COLOR_SOFT, COLOR_PRIMARY) {
            dialog.dismiss()
            showAppPermissions(app)
        }
        val settingsButton = actionButton("إدارة", COLOR_PRIMARY, Color.WHITE) {
            dialog.dismiss()
            openAppSystemSettings(app.packageName)
        }
        listOf(favoriteButton, permissionsButton, settingsButton).forEachIndexed { index, button ->
            actions.addView(button, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                if (index < 2) marginStart = dp(6)
            })
        }
        sheet.addView(actions, LinearMatchWrap().apply { topMargin = dp(6) })
        dialog.setContentView(sheet)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun openAppSystemSettings(packageName: String) {
        val settings = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(settings) }.onFailure { toast("تعذر فتح إعدادات هذا التطبيق") }
    }

    private fun showAppPermissions(app: AppRecord) {
        val requested = linkedSetOf<String>()
        runCatching {
            val array = org.json.JSONObject(app.extraJson).optJSONArray("permissions")
            if (array != null) for (i in 0 until array.length()) {
                val permission = array.optString(i)
                if (permission.startsWith("android.permission.")) requested += permission
            }
        }
        val common = listOf(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.READ_CALENDAR",
            "android.permission.READ_SMS",
            "android.permission.READ_PHONE_STATE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_AUDIO",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.WRITE_SETTINGS",
            "android.permission.PACKAGE_USAGE_STATS"
        )
        val all = (common + requested).distinct()
        val lines = all.map { permission ->
            val label = permissionLabelArabic(permission)
            val state = when {
                permission !in requested -> "لم يطلبها التطبيق"
                !app.isPresent -> "غير قابل للتحقق؛ التطبيق غير مثبت"
                permission in SPECIAL_PERMISSIONS -> "وصول خاص؛ راجع إعدادات Android"
                runCatching { packageManager.checkPermission(permission, app.packageName) == android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false) -> "ممنوحة"
                else -> "غير ممنوحة أو لم يوافق عليها المستخدم"
            }
            "$label\n$state"
        }
        val body = if (lines.isEmpty()) "لا توجد معلومات صلاحيات محفوظة لهذا التطبيق."
            else lines.joinToString("\n\n")
        AlertDialog.Builder(this)
            .setTitle("صلاحيات " + app.appName)
            .setMessage(body + "\n\nقد تختلف تفاصيل بعض الصلاحيات الخاصة حسب إصدار Android والشركة المصنّعة. افتح إعدادات التطبيق للتغيير.")
            .setPositiveButton("إدارة الصلاحيات") { _, _ -> openAppSystemSettings(app.packageName) }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun permissionLabelArabic(permission: String): String {
        val key = permission.removePrefix("android.permission.")
        return when {
            key.contains("CAMERA") -> "الكاميرا"
            key.contains("RECORD_AUDIO") -> "الميكروفون"
            key.contains("LOCATION") -> "الموقع"
            key.contains("CONTACTS") -> "جهات الاتصال"
            key.contains("CALENDAR") -> "التقويم"
            key.contains("SMS") -> "الرسائل"
            key.contains("PHONE") || key.contains("CALL") -> "الهاتف والمكالمات"
            key.contains("MEDIA_IMAGES") || key.contains("READ_IMAGES") -> "الصور"
            key.contains("MEDIA_VIDEO") || key.contains("READ_VIDEO") -> "الفيديو"
            key.contains("MEDIA_AUDIO") || key.contains("READ_AUDIO") -> "الملفات الصوتية"
            key.contains("STORAGE") -> "الملفات والتخزين"
            key.contains("NOTIFICATION") -> "الإشعارات"
            key.contains("OVERLAY") -> "الظهور فوق التطبيقات"
            key.contains("WRITE_SETTINGS") -> "تعديل إعدادات النظام"
            key.contains("USAGE_STATS") -> "الوصول إلى إحصاءات الاستخدام"
            key.contains("INSTALL_PACKAGES") -> "طلب تثبيت تطبيقات"
            else -> key.replace('_', ' ').lowercase(Locale.ROOT)
        }
    }


    private fun formatDate(value: Long): String =
        if (value <= 0L) "—" else SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(value))

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private inner class AppsAdapter : BaseAdapter() {
        private val items = ArrayList<AppRecord>()

        fun submit(value: List<AppRecord>) {
            items.clear()
            items.addAll(value)
            notifyDataSetChanged()
        }

        fun append(value: List<AppRecord>) {
            if (value.isEmpty()) return
            items.addAll(value)
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): AppRecord = items[position]
        override fun getItemId(position: Int): Long = items[position].packageName.hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row: LinearLayout
            val holder: RowHolder
            if (convertView == null) {
                row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(11), dp(10), dp(11), dp(10))
                    background = rounded(COLOR_SURFACE, dp(15))
                }
                val icon = ImageView(this@MainActivity).apply {
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    background = rounded(COLOR_SOFT, dp(12))
                    setPadding(dp(5), dp(5), dp(5), dp(5))
                }
                row.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(11) })
                val column = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                val name = textView("", 13.5f, COLOR_TEXT, true).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                val packageName = textView("", 10f, COLOR_MUTED).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                }
                val version = textView("", 10f, COLOR_MUTED)
                column.addView(name, matchWrap())
                column.addView(packageName, LinearMatchWrap().apply { topMargin = dp(2) })
                column.addView(version, LinearMatchWrap().apply { topMargin = dp(3) })
                row.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val badge = TextView(this@MainActivity).apply {
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(5), dp(8), dp(5))
                }
                row.addView(badge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(7)
                })
                holder = RowHolder(icon, name, packageName, version, badge)
                row.tag = holder
            } else {
                row = convertView as LinearLayout
                holder = row.tag as RowHolder
            }

            val app = getItem(position)
            holder.name.text = app.appName.ifBlank { app.packageName }
            holder.packageName.text = app.packageName
            holder.version.text = app.versionName.ifBlank { "إصدار غير محدد" } + " · " + (if (app.isSystemApp) "نظام" else "مستخدم")
            val favorite = favoritePackageNames.contains(app.packageName)
            holder.badge.text = if (favorite) "مفضّل" else if (app.isPresent) "مثبت" else "مؤرشف"
            holder.badge.setTextColor(if (favorite || app.isPresent) COLOR_SUCCESS else COLOR_WARNING)
            holder.badge.background = rounded(if (favorite || app.isPresent) COLOR_SUCCESS_BG else COLOR_WARNING_BG, dp(10))
            bindIcon(holder.icon, app)
            row.setOnClickListener { showAppDetails(app) }
            return row
        }
    }

    private data class SourceEntry(
        val name: String,
        val url: String,
        val type: String,
        val enabled: Boolean = true,
        val builtIn: Boolean = false
    )

    private data class LinkAnalysis(
        val url: String,
        val host: String,
        val sourceName: String?,
        val sourceType: String,
        val packageName: String,
        val repository: String,
        val isKnown: Boolean,
        val isShort: Boolean
    )

    private data class RowHolder(
        val icon: ImageView,
        val name: TextView,
        val packageName: TextView,
        val version: TextView,
        val badge: TextView
    )

    private fun bindIcon(view: ImageView, app: AppRecord) {
        val path = app.iconFile?.takeIf { it.isNotBlank() }
        val key = app.iconSha256?.takeIf { it.isNotBlank() } ?: path
        if (path == null || key == null || !File(path).isFile) {
            view.tag = null
            view.setImageResource(android.R.drawable.sym_def_app_icon)
            return
        }
        view.tag = key
        val cached = iconCache.get(key)
        if (cached != null && !cached.isRecycled) {
            view.setImageBitmap(cached)
            return
        }
        view.setImageResource(android.R.drawable.sym_def_app_icon)
        iconExecutor.execute {
            val bitmap = runCatching { decodeIcon(path) }.getOrNull()
            if (bitmap != null && !bitmap.isRecycled) iconCache.put(key, bitmap)
            mainHandler.post {
                if (!isDestroyed && view.tag == key && bitmap != null && !bitmap.isRecycled) {
                    view.setImageBitmap(bitmap)
                }
            }
        }
    }

    private fun decodeIcon(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > ICON_TARGET_PX * 2 || bounds.outHeight / sample > ICON_TARGET_PX * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        })
    }

    private fun textView(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
    private fun LinearMatchWrap() = matchWrap()
    private fun wrapParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        searchRunnable?.let(mainHandler::removeCallbacks)
        queryExecutor.shutdownNow()
        scanExecutor.shutdownNow()
        iconExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_IMPORT = 401
        private const val REQUEST_EXPORT = 402
        private const val PAGE_SIZE = 36
        private const val HOME_PAGE_SIZE = 6
        private const val SEARCH_DEBOUNCE_MS = 280L
        private const val PROGRESS_STEP = 24
        private const val ICON_TARGET_PX = 128

        private const val FILTER_ALL = "all"
        private const val FILTER_USER = "user"
        private const val FILTER_INSTALLED = "installed"
        private const val FILTER_SAVED = "saved"
        private const val FILTER_SYSTEM = "system"
        private val SPECIAL_PERMISSIONS = setOf(
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.WRITE_SETTINGS",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.REQUEST_INSTALL_PACKAGES"
        )

        private const val COLOR_BACKGROUND = 0xFF0B1513.toInt()
        private const val COLOR_SURFACE = 0xFF13211F.toInt()
        private const val COLOR_SURFACE_2 = 0xFF192A26.toInt()
        private const val COLOR_PRIMARY = 0xFF3EE6A8.toInt()
        private const val COLOR_PRIMARY_DARK = 0xFF062019.toInt()
        private const val COLOR_TINT = 0xFF1C4D43.toInt()
        private const val COLOR_SOFT = 0xFF1A302B.toInt()
        private const val COLOR_TEXT = 0xFFE8F3EF.toInt()
        private const val COLOR_MUTED = 0xFF8AA39D.toInt()
        private const val COLOR_HINT = 0xFF6B817C.toInt()
        private const val COLOR_SUCCESS = 0xFF3EE6A8.toInt()
        private const val COLOR_SUCCESS_BG = 0xFF173B31.toInt()
        private const val COLOR_WARNING = 0xFFE8B86A.toInt()
        private const val COLOR_WARNING_BG = 0xFF3A2D1A.toInt()
    }
}
