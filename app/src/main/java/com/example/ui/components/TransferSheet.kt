package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppEntity
import com.example.data.JsonLinkImportItem
import com.example.data.JsonLinkMatchStatus
import com.example.ui.MainViewModel
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheet(viewModel: MainViewModel) {
    val showSheet by viewModel.showTransferSheet.collectAsState()
    val activeTab by viewModel.transferSheetTab.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val pendingImport by viewModel.pendingImportPreview.collectAsState()
    val pendingJsonLinks by viewModel.pendingJsonLinksPreview.collectAsState()
    val jsonAddUnmatched by viewModel.jsonAddUnmatched.collectAsState()
    val lastExportSummary by viewModel.lastExportSummary.collectAsState()

    var searchQuery by remember(showSheet, activeTab) { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToSafUri(uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectImportFromSafUri(uri)
        }
    }

    val jsonLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectJsonLinksFromSafUri(uri)
        }
    }

    if (!showSheet) return

    val exportList = remember(
        apps,
        prefs.exportIncludeSystem,
        prefs.cloudBackupNewOnly,
        prefs.cloudExportedSnapshot
    ) {
        val base = if (prefs.exportIncludeSystem) apps else apps.filter { it.kind != "system" }
        if (prefs.cloudBackupNewOnly) {
            base.filter { !prefs.cloudExportedSnapshot.contains("${it.packageName}:${it.versionCode}") }
        } else {
            base
        }
    }
    val importedApps = remember(apps) {
        apps.filter { it.imported }.sortedBy { it.name.lowercase() }
    }
    val linkedApps = remember(apps) {
        apps.filter { !it.downloadUrl.isNullOrBlank() }.sortedBy { it.name.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.closeTransferSheet() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF101E1C),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp, bottom = 28.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF2B4540))
                    .align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "التطبيقات المصدّرة والمستوردة",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AppInk
                    )
                    Text(
                        text = "معاينة دقيقة وإدارة كاملة لعمليات النقل بصيغة .lcapps",
                        fontSize = 11.5.sp,
                        color = AppMuted
                    )
                }
                IconButton(onClick = { viewModel.closeTransferSheet() }) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AppSurface3),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("×", fontSize = 19.sp, color = Color(0xFF9BB0AB))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Flagship Segmented Switcher
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = AppSurface2,
                border = BorderStroke(1.dp, AppLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TransferTabPill(
                        label = "المصدّرة",
                        count = exportList.size,
                        active = activeTab == "export",
                        iconRes = R.drawable.ic_upload,
                        testTag = "transfer_tab_export",
                        onClick = { viewModel.setTransferSheetTab("export") }
                    )
                    TransferTabPill(
                        label = "المستوردة",
                        count = pendingImport?.items?.size ?: importedApps.size,
                        active = activeTab == "import",
                        iconRes = R.drawable.ic_download,
                        testTag = "transfer_tab_import",
                        onClick = { viewModel.setTransferSheetTab("import") }
                    )
                    TransferTabPill(
                        label = "روابط JSON",
                        count = pendingJsonLinks?.items?.size ?: linkedApps.size,
                        active = activeTab == "links",
                        iconRes = R.drawable.ic_nav_sources,
                        testTag = "transfer_tab_links",
                        onClick = { viewModel.setTransferSheetTab("links") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (activeTab == "export") {
                val userCount = exportList.count { it.kind != "system" }
                val systemCount = exportList.count { it.kind == "system" }

                // Summary Strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(listOf(AppAccent.copy(alpha = 0.4f), AppLine))
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0E332C), Color(0xFF132724))
                                )
                            )
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransferStatCell("للتصدير", exportList.size, AppAccent, Modifier.weight(1f))
                        VerticalDivider(
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.height(28.dp)
                        )
                        TransferStatCell("تطبيقاتي", userCount, AppInk, Modifier.weight(1f))
                        VerticalDivider(
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.height(28.dp)
                        )
                        TransferStatCell(
                            "النظام",
                            systemCount,
                            if (prefs.exportIncludeSystem) AppGold else AppMuted,
                            Modifier.weight(1f)
                        )
                    }
                }

                if (lastExportSummary != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = AppAccent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = styledNumberText("آخر تصدير مكتمل: $lastExportSummary"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Persistent System & New-Only Export Toggles
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = AppSurface,
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "تصدير تطبيقات النظام",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = if (prefs.exportIncludeSystem)
                                        "مشمولة — محفوظ دائمًا بعد كل مزامنة"
                                    else
                                        "تطبيقات المستخدم فقط — محفوظ دائمًا",
                                    fontSize = 10.5.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = prefs.exportIncludeSystem,
                                onCheckedChange = { viewModel.toggleExportIncludeSystem() },
                                modifier = Modifier.testTag("sheet_export_system_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF05201A),
                                    checkedTrackColor = AppAccent,
                                    uncheckedThumbColor = AppMuted,
                                    uncheckedTrackColor = AppSurface3
                                )
                            )
                        }
                        HorizontalDivider(color = AppLine)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "الجديدة والمحدّثة فقط",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = if (prefs.cloudBackupNewOnly)
                                        "يتجاهل التطبيقات المصدّرة مسبقًا"
                                    else
                                        "يُصدّر جميع التطبيقات المتاحة",
                                    fontSize = 10.5.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = prefs.cloudBackupNewOnly,
                                onCheckedChange = { viewModel.toggleCloudBackupNewOnly() },
                                modifier = Modifier.testTag("sheet_export_new_only_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF05201A),
                                    checkedTrackColor = AppAccent,
                                    uncheckedThumbColor = AppMuted,
                                    uncheckedTrackColor = AppSurface3
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TransferSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "ابحث في التطبيقات المصدّرة..."
                )

                Spacer(modifier = Modifier.height(10.dp))

                val filteredExport = remember(exportList, searchQuery) {
                    exportList.filter {
                        searchQuery.isBlank() ||
                            it.name.contains(searchQuery, ignoreCase = true) ||
                            it.packageName.contains(searchQuery, ignoreCase = true)
                    }
                }

                if (filteredExport.isEmpty()) {
                    TransferEmptyBox(
                        message = if (exportList.isEmpty())
                            "لا توجد تطبيقات متاحة للتصدير حاليًا."
                        else
                            "لا توجد نتائج مطابقة للبحث."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 270.dp)
                    ) {
                        items(filteredExport, key = { it.packageName }) { app ->
                            TransferAppRow(
                                app = app,
                                statusLabel = if (app.kind == "system") "نظام" else "مستخدم",
                                isAccentStatus = app.kind != "system",
                                onClick = {
                                    viewModel.closeTransferSheet()
                                    viewModel.setSelectedAppPkg(app.packageName)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportLauncher.launch("appindex_$stamp.lcapps")
                        },
                        enabled = exportList.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier
                            .weight(2f)
                            .height(48.dp)
                            .testTag("confirm_export_saf_button")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_upload),
                            contentDescription = null,
                            tint = Color(0xFF05201A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = styledNumberText("تصدير (${exportList.size})"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF05201A)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.closeTransferSheet()
                            viewModel.setShowPreviewSheet(true)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AppAccent,
                            containerColor = AppAccent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("JSON", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else if (activeTab == "import") {
                // IMPORT TAB
                val pending = pendingImport
                if (pending != null) {
                    val displayedPending = remember(pending, prefs.importIncludeSystem, searchQuery) {
                        pending.items
                            .filter { prefs.importIncludeSystem || it.app.kind != "system" }
                            .filter {
                                searchQuery.isBlank() ||
                                    it.app.name.contains(searchQuery, ignoreCase = true) ||
                                    it.app.packageName.contains(searchQuery, ignoreCase = true)
                            }
                    }
                    val totalMatching = pending.items.count { prefs.importIncludeSystem || it.app.kind != "system" }
                    val newCount = pending.items.count { (prefs.importIncludeSystem || it.app.kind != "system") && it.isNew }
                    val existingCount = totalMatching - newCount

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(listOf(AppAccent.copy(alpha = 0.45f), AppLine))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF0E332C), Color(0xFF132724))
                                    )
                                )
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pending.fileName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AppAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = styledNumberText("${pending.iconsRestored} أيقونة"),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TransferStatCell("للاستيراد", totalMatching, AppAccent, Modifier.weight(1f))
                                VerticalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.height(26.dp))
                                TransferStatCell("جديد", newCount, AppInk, Modifier.weight(1f))
                                VerticalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.height(26.dp))
                                TransferStatCell("محدّث", existingCount, AppGold, Modifier.weight(1f))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "استيراد تطبيقات النظام",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = "خيار دائم يُحفظ تلقائيًا بعد كل مزامنة (Sync)",
                                    fontSize = 11.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = prefs.importIncludeSystem,
                                onCheckedChange = { viewModel.toggleImportIncludeSystem() },
                                modifier = Modifier.testTag("sheet_import_system_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF05201A),
                                    checkedTrackColor = AppAccent,
                                    uncheckedThumbColor = AppMuted,
                                    uncheckedTrackColor = AppSurface3
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TransferSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث داخل الأرشيف..."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (displayedPending.isEmpty()) {
                        TransferEmptyBox("لا توجد تطبيقات مطابقة داخل الأرشيف.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 250.dp)
                        ) {
                            items(displayedPending, key = { it.app.packageName }) { item ->
                                TransferAppRow(
                                    app = item.app,
                                    statusLabel = when {
                                        item.app.kind == "system" -> "نظام"
                                        item.isNew -> "جديد"
                                        else -> "تحديث"
                                    },
                                    isAccentStatus = item.isNew && item.app.kind != "system",
                                    onClick = {}
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.confirmPendingImport() },
                            enabled = totalMatching > 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                            modifier = Modifier
                                .weight(2f)
                                .height(48.dp)
                                .testTag("confirm_import_button")
                        ) {
                            Text(
                                text = styledNumberText("تأكيد استيراد ($totalMatching)"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF05201A)
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.cancelPendingImport() },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppMuted),
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("إلغاء", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // Already imported apps list
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "سجل التطبيقات المستوردة",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = styledNumberText("${importedApps.size} تطبيق مستورد في الفهرس"),
                                    fontSize = 11.sp,
                                    color = AppMuted
                                )
                            }
                            Text(
                                text = formatDigits(importedApps.size),
                                style = TextStyle(
                                    fontFamily = LocalNumberFontFamily.current,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AppAccent,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TransferSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث في التطبيقات المستوردة..."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val filteredImported = remember(importedApps, searchQuery) {
                        importedApps.filter {
                            searchQuery.isBlank() ||
                                it.name.contains(searchQuery, ignoreCase = true) ||
                                it.packageName.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    if (filteredImported.isEmpty()) {
                        TransferEmptyBox(
                            message = if (importedApps.isEmpty())
                                "لم يتم استيراد أي تطبيقات بعد.\nاختر ملف .lcapps لاستعراض تطبيقاته واستيرادها."
                            else
                                "لا توجد نتائج مطابقة للبحث."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 270.dp)
                        ) {
                            items(filteredImported, key = { it.packageName }) { app ->
                                TransferAppRow(
                                    app = app,
                                    statusLabel = if (app.installed) "مستورد · مثبت" else "مستورد",
                                    isAccentStatus = true,
                                    onClick = {
                                        viewModel.closeTransferSheet()
                                        viewModel.setSelectedAppPkg(app.packageName)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_import_archive_button")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_download),
                            contentDescription = null,
                            tint = Color(0xFF05201A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "اختيار ملف .lcapps للاستيراد",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF05201A)
                        )
                    }
                }
            } else {
                // JSON LINKS IMPORT TAB
                val linksPreview = pendingJsonLinks
                if (linksPreview != null) {
                    val matchedIndexCount = linksPreview.items.count { it.matchStatus == JsonLinkMatchStatus.MATCHED_INDEX }
                    val deviceCount = linksPreview.items.count { it.matchStatus == JsonLinkMatchStatus.INSTALLED_DEVICE }
                    val unmatchedCount = linksPreview.items.count { it.matchStatus == JsonLinkMatchStatus.UNMATCHED_NEW }
                    val targetCount = if (jsonAddUnmatched) {
                        linksPreview.items.size
                    } else {
                        matchedIndexCount + deviceCount
                    }
                    val filteredLinks = remember(linksPreview, searchQuery) {
                        linksPreview.items.filter {
                            searchQuery.isBlank() ||
                                it.displayName.contains(searchQuery, ignoreCase = true) ||
                                it.packageName.contains(searchQuery, ignoreCase = true) ||
                                it.source.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(listOf(AppGold.copy(alpha = 0.45f), AppLine))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF1F2719), Color(0xFF132724))
                                    )
                                )
                                .padding(14.dp)
                        ) {
                            Text(
                                text = linksPreview.fileName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TransferStatCell("في الفهرس", matchedIndexCount, AppAccent, Modifier.weight(1f))
                                VerticalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.height(26.dp))
                                TransferStatCell("على الجهاز", deviceCount, AppInk, Modifier.weight(1f))
                                VerticalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.height(26.dp))
                                TransferStatCell("جديد", unmatchedCount, AppGold, Modifier.weight(1f))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "إضافة الروابط غير المثبتة في الفهرس",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = "يتم التعرّف التلقائي على التطبيقات عبر اسم الحزمة",
                                    fontSize = 10.5.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = jsonAddUnmatched,
                                onCheckedChange = { viewModel.setJsonAddUnmatched(it) },
                                modifier = Modifier.testTag("json_add_unmatched_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF05201A),
                                    checkedTrackColor = AppAccent,
                                    uncheckedThumbColor = AppMuted,
                                    uncheckedTrackColor = AppSurface3
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TransferSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث بالاسم أو الحزمة أو المصدر..."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 240.dp)
                    ) {
                        items(filteredLinks, key = { it.packageName }) { item ->
                            JsonLinkPreviewRow(item = item)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.confirmJsonLinksImport() },
                            enabled = targetCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                            modifier = Modifier
                                .weight(2f)
                                .height(48.dp)
                                .testTag("confirm_json_links_button")
                        ) {
                            Text(
                                text = styledNumberText("تطبيق وحفظ ($targetCount)"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF05201A)
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.cancelJsonLinksImport() },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppMuted),
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("إلغاء", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "استيراد ملف روابط JSON",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppInk
                            )
                            Text(
                                text = "يقرأ الروابط وأسماء التطبيقات ومصادر التحميل، ويتعرّف تلقائيًا على كل تطبيق عبر اسم الحزمة (packageName).",
                                fontSize = 11.5.sp,
                                color = AppMuted,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TransferSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ابحث في التطبيقات ذات الروابط (${linkedApps.size})..."
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val filteredLinked = remember(linkedApps, searchQuery) {
                        linkedApps.filter {
                            searchQuery.isBlank() ||
                                it.name.contains(searchQuery, ignoreCase = true) ||
                                it.packageName.contains(searchQuery, ignoreCase = true) ||
                                it.source.contains(searchQuery, ignoreCase = true)
                        }
                    }

                    if (filteredLinked.isEmpty()) {
                        TransferEmptyBox("لا توجد تطبيقات مرتبطة بروابط تحميل بعد.")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 240.dp)
                        ) {
                            items(filteredLinked, key = { it.packageName }) { app ->
                                TransferAppRow(
                                    app = app,
                                    statusLabel = app.source.ifBlank { "رابط" },
                                    isAccentStatus = true,
                                    onClick = {
                                        viewModel.closeTransferSheet()
                                        viewModel.setSelectedAppPkg(app.packageName)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { jsonLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_json_links_button")
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_nav_sources),
                            contentDescription = null,
                            tint = Color(0xFF05201A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "اختيار ملف روابط JSON",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF05201A)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.TransferTabPill(
    label: String,
    count: Int,
    active: Boolean,
    iconRes: Int,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) AppAccent.copy(alpha = 0.14f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, AppAccent.copy(alpha = 0.28f)) else null,
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = if (active) AppAccent else AppMuted,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) AppAccent else AppMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (active) AppAccent.copy(alpha = 0.2f) else AppSurface3
            ) {
                Text(
                    text = formatDigits(count),
                    style = TextStyle(
                        fontFamily = LocalNumberFontFamily.current,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) AppAccent else AppMuted,
                        fontFeatureSettings = "tnum"
                    ),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun JsonLinkPreviewRow(item: JsonLinkImportItem) {
    val (statusLabel, statusColor) = when (item.matchStatus) {
        JsonLinkMatchStatus.MATCHED_INDEX -> "مطابق بالفهرس" to AppAccent
        JsonLinkMatchStatus.INSTALLED_DEVICE -> "مثبت بالجهاز" to AppInk
        JsonLinkMatchStatus.UNMATCHED_NEW -> "رابط جديد" to AppGold
    }
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppIconBadge(
                packageName = item.packageName,
                fallbackSymbol = item.existingApp?.icon ?: item.displayName.take(2).uppercase(),
                tone = item.existingApp?.tone.orEmpty(),
                iconPath = item.existingApp?.iconPath,
                boxSize = 42.dp,
                cornerRadius = 13.dp,
                iconPaddingSize = 32.dp,
                fontSize = 15.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.packageName,
                    fontSize = 10.sp,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${item.source} · ${item.downloadUrl}",
                    fontSize = 10.sp,
                    color = Color(0xFF6B817C),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = statusColor.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.24f))
            ) {
                Text(
                    text = statusLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TransferStatCell(label: String, count: Int, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = formatDigits(count),
            style = TextStyle(
                fontFamily = LocalNumberFontFamily.current,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                fontFeatureSettings = "tnum"
            )
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = Color(0xFFA9D6CB)
        )
    }
}

@Composable
private fun TransferSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, fontSize = 12.sp, color = AppMuted) },
        leadingIcon = {
            Icon(
                painter = painterResource(id = R.drawable.ic_search),
                contentDescription = null,
                tint = AppMuted,
                modifier = Modifier.size(17.dp)
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(13.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AppAccent.copy(alpha = 0.6f),
            unfocusedBorderColor = AppLine,
            focusedContainerColor = AppSurface,
            unfocusedContainerColor = AppSurface,
            focusedTextColor = AppInk,
            unfocusedTextColor = AppInk
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TransferAppRow(
    app: AppEntity,
    statusLabel: String,
    isAccentStatus: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppIconBadge(
                packageName = app.packageName,
                fallbackSymbol = app.icon,
                tone = app.tone,
                iconPath = app.iconPath,
                boxSize = 42.dp,
                cornerRadius = 13.dp,
                iconPaddingSize = 32.dp,
                fontSize = 16.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    fontSize = 10.sp,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = styledNumberText("${app.version} · ${app.source.ifBlank { "محلي" }}"),
                    fontSize = 10.sp,
                    color = Color(0xFF6B817C),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (isAccentStatus) AppAccent.copy(alpha = 0.12f) else Color(0x22E8B86A),
                border = BorderStroke(
                    1.dp,
                    if (isAccentStatus) AppAccent.copy(alpha = 0.2f) else Color(0x33E8B86A)
                )
            ) {
                Text(
                    text = statusLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isAccentStatus) AppAccent else AppGold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronLeft,
                contentDescription = null,
                tint = Color(0xFF58706B),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TransferEmptyBox(message: String) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = message,
                fontSize = 12.sp,
                color = AppMuted,
                lineHeight = 19.sp
            )
        }
    }
}
