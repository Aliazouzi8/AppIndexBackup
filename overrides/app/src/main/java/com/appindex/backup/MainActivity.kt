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
        window.statusBarColor = COLOR_BACKGROUND
        window.navigationBarColor = COLOR_BACKGROUND
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        buildScreen()
        refreshSummary()
        loadApps(reset = true)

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

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(COLOR_BACKGROUND)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, 0, 0, dp(14))
        }
        val mark = TextView(this).apply {
            text = "▦"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(COLOR_PRIMARY, dp(16))
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(12) })
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(textView("فهرس التطبيقات", 21f, COLOR_TEXT, true), matchWrap())
        heading.addView(textView("نسخ ومتابعة منظمة لتطبيقاتك", 12f, COLOR_MUTED), matchWrap())
        header.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val localBadge = TextView(this).apply {
            text = "محلي"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(COLOR_PRIMARY)
            setPadding(dp(11), dp(6), dp(11), dp(6))
            background = rounded(COLOR_TINT, dp(20))
        }
        header.addView(localBadge)
        root.addView(header, matchWrap())

        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(15), dp(17), dp(15))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(COLOR_PRIMARY_DARK, COLOR_PRIMARY)
            ).apply { cornerRadius = dp(20).toFloat() }
        }
        val summaryHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        summaryHeader.addView(textView("ملخص الفهرس", 13f, Color.rgb(218, 234, 232), true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        summaryHeader.addView(textView("بيانات وأيقونات فقط · دون APK", 10.5f, Color.rgb(205, 224, 220)))
        summaryCard.addView(summaryHeader, matchWrap())

        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, 0)
        }
        totalValue = statBlock(stats, "كل السجلات")
        statDivider(stats)
        installedValue = statBlock(stats, "مثبتة الآن")
        statDivider(stats)
        savedValue = statBlock(stats, "محفوظة")
        summaryCard.addView(stats, matchWrap())
        root.addView(summaryCard, LinearMatchWrap().apply { bottomMargin = dp(10) })

        statusText = textView("يتم تجهيز الفهرس…", 11.5f, COLOR_MUTED)
        statusText.setPadding(dp(2), 0, dp(2), dp(10))
        root.addView(statusText, matchWrap())

        val search = FrameLayout(this).apply {
            background = rounded(Color.WHITE, dp(14))
            elevation = dp(1).toFloat()
        }
        val searchIcon = TextView(this).apply {
            text = "⌕"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(COLOR_MUTED)
        }
        search.addView(searchIcon, FrameLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT or Gravity.CENTER_VERTICAL))
        searchInput = EditText(this).apply {
            textSize = 14f
            setSingleLine(true)
            hint = "ابحث باسم التطبيق أو اسم الحزمة"
            setHintTextColor(COLOR_HINT)
            setTextColor(COLOR_TEXT)
            setPadding(dp(42), 0, dp(42), 0)
            background = null
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        search.addView(searchInput, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)))
        root.addView(search, LinearMatchWrap().apply { bottomMargin = dp(10) })

        val filters = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        addFilterChip(filters, "الكل", FILTER_ALL)
        addFilterChip(filters, "مثبتة", FILTER_INSTALLED)
        addFilterChip(filters, "محفوظة", FILTER_SAVED)
        addFilterChip(filters, "النظام", FILTER_SYSTEM)
        root.addView(filters, LinearMatchWrap().apply { bottomMargin = dp(12) })

        val listHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(1), 0, dp(1), dp(8))
        }
        listHeader.addView(textView("التطبيقات", 16f, COLOR_TEXT, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        resultText = textView("—", 11f, COLOR_MUTED)
        listHeader.addView(resultText, wrapParams())
        root.addView(listHeader, matchWrap())

        val listFrame = FrameLayout(this)
        listView = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight = dp(7)
            cacheColorHint = Color.TRANSPARENT
            clipToPadding = false
            setPadding(0, 0, 0, dp(4))
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
        }
        listAdapter = AppsAdapter()
        listView.adapter = listAdapter

        val emptyState = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        val emptyIcon = TextView(this).apply {
            text = "▤"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(COLOR_PRIMARY)
            background = rounded(COLOR_TINT, dp(18))
        }
        emptyState.addView(emptyIcon, LinearLayout.LayoutParams(dp(64), dp(64)).apply { bottomMargin = dp(12) })
        emptyState.addView(textView("لا توجد نتائج", 15f, COLOR_TEXT, true), matchWrap())
        emptyState.addView(textView("جرّب تغيير البحث أو الفلتر المحدد.", 11.5f, COLOR_MUTED),
            LinearMatchWrap().apply { topMargin = dp(4) })
        listFrame.addView(listView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        listFrame.addView(emptyState, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        listView.emptyView = emptyState
        root.addView(listFrame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        footerText = textView("", 10.5f, COLOR_MUTED)
        footerText.gravity = Gravity.CENTER
        footerText.setPadding(0, dp(5), 0, dp(8))
        root.addView(footerText, matchWrap())

        val actionDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.WHITE, dp(18))
            setPadding(dp(7), dp(7), dp(7), dp(7))
            elevation = dp(3).toFloat()
        }
        scanButton = actionButton("فحص الآن", COLOR_PRIMARY, Color.WHITE) { scanNow() }
        importButton = actionButton("استيراد", COLOR_SOFT, COLOR_TEXT) { chooseImportFile() }
        exportButton = actionButton("تصدير", COLOR_SOFT, COLOR_TEXT) { chooseExportFile() }
        actionDock.addView(scanButton, LinearLayout.LayoutParams(0, dp(48), 1.25f).apply { marginStart = dp(5) })
        actionDock.addView(importButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5) })
        actionDock.addView(exportButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(actionDock, matchWrap())

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(dp(18) + bars.left, dp(10) + bars.top, dp(18) + bars.right, dp(8) + bars.bottom)
            insets
        }
        setContentView(root)

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchRunnable?.let(mainHandler::removeCallbacks)
                val value = s?.toString().orEmpty()
                val task = Runnable {
                    currentQuery = value
                    loadApps(reset = true)
                }
                searchRunnable = task
                mainHandler.postDelayed(task, SEARCH_DEBOUNCE_MS)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchRunnable?.let(mainHandler::removeCallbacks)
                currentQuery = searchInput.text.toString()
                loadApps(reset = true)
                true
            } else false
        }
        listView.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, scrollState: Int) = Unit
            override fun onScroll(view: android.widget.AbsListView?, firstVisibleItem: Int, visibleItemCount: Int, totalItemCount: Int) {
                if (visibleItemCount > 0 && firstVisibleItem + visibleItemCount >= totalItemCount - 6) {
                    loadApps(reset = false)
                }
            }
        })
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
        val filter = activeFilter
        queryExecutor.execute {
            val total = database.countAppsPage(query, filter)
            val page = database.listAppsPage(query, filter, PAGE_SIZE, offset)
            runOnUiThread {
                if (isFinishing || isDestroyed || generation != listGeneration) return@runOnUiThread
                if (reset) listAdapter.submit(page) else listAdapter.append(page)
                totalMatches = total
                currentOffset = offset + page.size
                hasMore = currentOffset < totalMatches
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
        scanButton.isEnabled = !busy
        importButton.isEnabled = !busy
        exportButton.isEnabled = !busy
        scanButton.text = if (busy) "جارٍ الفحص…" else "فحص الآن"
        scanButton.alpha = if (busy) 0.72f else 1f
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
                            statusText.text = "استيراد مكتمل · " + result.imported + " جديد · " + result.duplicates + " موجود · " + result.icons + " أيقونة"
                            toast("تم استيراد الأرشيف")
                        }
                    }
                    REQUEST_EXPORT -> {
                        val count = BackupArchiveExporter(applicationContext).exportTo(uri)
                        runOnUiThread {
                            setBusy(false)
                            statusText.text = "تم تصدير " + count + " سجلًا مع الأيقونات المتاحة، دون ملفات APK."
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
        val details = app.packageName + "\n\n" +
            "الإصدار: " + app.versionName.ifBlank { "غير معروف" } + " (" + app.versionCode.ifBlank { "—" } + ")\n" +
            "النوع: " + (if (app.isSystemApp) "تطبيق نظام" else "تطبيق مستخدم") + "\n" +
            "الحالة: " + (if (app.isPresent) "مثبت على الجهاز" else "محفوظ في الفهرس فقط") + "\n" +
            "أول ظهور: " + formatDate(app.firstSeenAt) + "\n" +
            "آخر تحديث: " + formatDate(app.lastUpdatedAt) + "\n\n" +
            "يتم حفظ المعلومات والأيقونة فقط، ولا يتم حفظ ملف APK."
        AlertDialog.Builder(this)
            .setTitle(app.appName)
            .setMessage(details)
            .setPositiveButton("إغلاق", null)
            .show()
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
                    background = rounded(Color.WHITE, dp(15))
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
            holder.badge.text = if (app.isPresent) "مثبت" else "محفوظ"
            holder.badge.setTextColor(if (app.isPresent) COLOR_SUCCESS else COLOR_WARNING)
            holder.badge.background = rounded(if (app.isPresent) COLOR_SUCCESS_BG else COLOR_WARNING_BG, dp(10))
            bindIcon(holder.icon, app)
            row.setOnClickListener { showAppDetails(app) }
            return row
        }
    }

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
        private const val SEARCH_DEBOUNCE_MS = 280L
        private const val PROGRESS_STEP = 24
        private const val ICON_TARGET_PX = 128

        private const val FILTER_ALL = "all"
        private const val FILTER_INSTALLED = "installed"
        private const val FILTER_SAVED = "saved"
        private const val FILTER_SYSTEM = "system"

        private const val COLOR_BACKGROUND = 0xFFF4F6F8.toInt()
        private const val COLOR_PRIMARY = 0xFF17665F.toInt()
        private const val COLOR_PRIMARY_DARK = 0xFF123E43.toInt()
        private const val COLOR_TINT = 0xFFE0EFEB.toInt()
        private const val COLOR_SOFT = 0xFFF0F4F3.toInt()
        private const val COLOR_TEXT = 0xFF1B2A37.toInt()
        private const val COLOR_MUTED = 0xFF71808C.toInt()
        private const val COLOR_HINT = 0xFF9AA6AF.toInt()
        private const val COLOR_SUCCESS = 0xFF24785A.toInt()
        private const val COLOR_SUCCESS_BG = 0xFFE6F3EC.toInt()
        private const val COLOR_WARNING = 0xFF9A6A23.toInt()
        private const val COLOR_WARNING_BG = 0xFFFBF1DF.toInt()
    }
}
