package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.MainViewModel
import com.example.ui.theme.*

private val PKG_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

data class ParsedStoreLink(
    val pkg: String?,
    val source: String?,
    val hint: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppSheet(viewModel: MainViewModel) {
    val showAddSheet by viewModel.showAddAppSheet.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val deviceCandidates by viewModel.deviceCandidates.collectAsState()

    var activeTab by remember { mutableStateOf("search") }
    var searchQuery by remember { mutableStateOf("") }
    var linkInput by remember { mutableStateOf("") }

    var manualPkg by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var manualVersion by remember { mutableStateOf("1.0.0") }
    var manualKind by remember { mutableStateOf("user") }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setShowAddAppSheet(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF12211F),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = 36.dp)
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
                    Text(text = "إضافة تطبيق", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setShowAddAppSheet(false) }) {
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

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AppSurface2,
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AddTabButton("بحث", R.drawable.ic_search, activeTab == "search") {
                            activeTab = "search"
                            searchQuery = ""
                        }
                        AddTabButton("المثبتة", R.drawable.ic_smartphone, activeTab == "installed") {
                            activeTab = "installed"
                        }
                        AddTabButton("رابط", R.drawable.ic_nav_sources, activeTab == "link") {
                            activeTab = "link"
                            linkInput = ""
                        }
                        AddTabButton("يدوي", R.drawable.ic_nav_settings, activeTab == "manual") {
                            activeTab = "manual"
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when (activeTab) {
                    "search" -> {
                        Column {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("ابحث باسم التطبيق") },
                                placeholder = { Text("مثال: Firefox") },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppAccent,
                                    unfocusedBorderColor = AppLine,
                                    focusedTextColor = AppInk,
                                    unfocusedTextColor = AppInk
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "ابحث في تطبيقات الجهاز الفعلية — معرّف الحزمة يُملأ تلقائيًا",
                                fontSize = 10.5.sp,
                                color = AppMuted
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            val results = remember(deviceCandidates, searchQuery) {
                                deviceCandidates.filter {
                                    searchQuery.isBlank() ||
                                        it.name.contains(searchQuery, ignoreCase = true) ||
                                        it.packageName.contains(searchQuery, ignoreCase = true)
                                }
                            }

                            if (results.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(13.dp),
                                    color = AppSurface,
                                    border = BorderStroke(1.dp, AppLine),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "لا نتائج مطابقة لـ \"$searchQuery\" على الجهاز",
                                            fontSize = 12.sp,
                                            color = AppMuted
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "يمكنك إضافته يدويًا إن كنت تعرف معرّف الحزمة",
                                            fontSize = 11.sp,
                                            color = AppMuted
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = { activeTab = "manual" },
                                            shape = RoundedCornerShape(11.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppAccent),
                                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.2f))
                                        ) {
                                            Text("الإدخال اليدوي")
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    results.forEach { item ->
                                        val isAdded = apps.any { it.packageName == item.packageName }
                                        CatalogItemRow(
                                            name = item.name,
                                            pkg = item.packageName,
                                            icon = item.iconSymbol,
                                            tone = item.tone,
                                            isAdded = isAdded,
                                            onClick = {
                                                if (!isAdded) {
                                                    val detected = viewModel.detectSource(item.packageName)
                                                    viewModel.addApp(
                                                        name = item.name,
                                                        pkg = item.packageName,
                                                        version = item.version,
                                                        kind = item.kind,
                                                        icon = item.iconSymbol,
                                                        tone = item.tone,
                                                        source = detected.source,
                                                        downloadUrl = detected.url,
                                                        sourceAuto = true
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "installed" -> {
                        Column {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AppSurface2,
                                border = BorderStroke(1.dp, AppLine),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "تطبيقات المستخدم الفعلية المستخرجة من PackageManager على جهازك.",
                                    modifier = Modifier.padding(11.dp),
                                    fontSize = 10.5.sp,
                                    color = AppMuted,
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            val realInstalledList = remember(deviceCandidates) {
                                deviceCandidates.filter { it.kind == "user" }
                            }
                            if (realInstalledList.isEmpty()) {
                                Text("لا توجد تطبيقات مستخدم مثبتة", color = AppMuted, fontSize = 12.sp)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    realInstalledList.forEach { item ->
                                        val isAdded = apps.any { it.packageName == item.packageName }
                                        CatalogItemRow(
                                            name = item.name,
                                            pkg = item.packageName,
                                            icon = item.iconSymbol,
                                            tone = item.tone,
                                            isAdded = isAdded,
                                            onClick = {
                                                if (!isAdded) {
                                                    val detected = viewModel.detectSource(item.packageName)
                                                    viewModel.addApp(
                                                        name = item.name,
                                                        pkg = item.packageName,
                                                        version = item.version,
                                                        kind = item.kind,
                                                        icon = item.iconSymbol,
                                                        tone = item.tone,
                                                        source = detected.source,
                                                        downloadUrl = detected.url,
                                                        sourceAuto = true
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "link" -> {
                        Column {
                            OutlinedTextField(
                                value = linkInput,
                                onValueChange = { linkInput = it },
                                label = { Text("الصق رابط المتجر") },
                                placeholder = { Text("https://play.google.com/store/apps/details?id=...") },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppAccent,
                                    unfocusedBorderColor = AppLine,
                                    focusedTextColor = AppInk,
                                    unfocusedTextColor = AppInk
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("يدعم Google Play · F-Droid · GitHub — نستخرج الحزمة تلقائيًا", fontSize = 10.5.sp, color = AppMuted)

                            if (linkInput.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                val parsed = parseStoreUrl(linkInput.trim())
                                val parsedPkg = parsed.pkg
                                if (parsedPkg != null) {
                                    val alreadyAdded = apps.any { it.packageName == parsedPkg }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = AppSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (alreadyAdded) Color(0x33E8B86A) else AppAccent.copy(alpha = 0.3f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            if (alreadyAdded) {
                                                Text(
                                                    "هذا التطبيق مضاف بالفعل إلى الفهرس",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AppGold
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    parsedPkg,
                                                    fontSize = 10.5.sp,
                                                    color = AppMuted,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            } else {
                                                val deviceMatch = remember(parsedPkg) {
                                                    viewModel.getDeviceAppMetadata(parsedPkg)
                                                }
                                                val appName = deviceMatch?.name ?: "تطبيق من رابط"
                                                val appVersion = deviceMatch?.version ?: "1.0.0"
                                                val appIcon = deviceMatch?.iconSymbol ?: "▦"
                                                val appTone = deviceMatch?.tone ?: ""
                                                val detected = viewModel.detectSource(parsedPkg)
                                                val resolvedSource = parsed.source ?: detected.source

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    AppIconBadge(
                                                        packageName = parsedPkg,
                                                        fallbackSymbol = appIcon,
                                                        tone = appTone,
                                                        boxSize = 42.dp,
                                                        cornerRadius = 13.dp,
                                                        iconPaddingSize = 32.dp
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(appName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppInk)
                                                        Text(parsedPkg, fontSize = 10.5.sp, color = AppMuted, fontFamily = FontFamily.Monospace)
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = AppAccent.copy(alpha = 0.12f)
                                                    ) {
                                                        Text(
                                                            text = resolvedSource,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = AppAccent
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Button(
                                                    onClick = {
                                                        viewModel.addApp(
                                                            name = appName,
                                                            pkg = parsedPkg,
                                                            version = appVersion,
                                                            kind = deviceMatch?.kind ?: "user",
                                                            icon = appIcon,
                                                            tone = appTone,
                                                            source = resolvedSource,
                                                            downloadUrl = linkInput.trim(),
                                                            sourceAuto = true
                                                        )
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                                ) {
                                                    Text(
                                                        "إضافة إلى الفهرس",
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF05201A)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = AppSurface,
                                        border = BorderStroke(1.dp, AppDanger.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = parsed.hint ?: "تعذر استخراج معرّف الحزمة من الرابط",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AppDanger
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("روابط مدعومة: Google Play، F-Droid", fontSize = 11.sp, color = AppMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "manual" -> {
                        val trimmedPkg = manualPkg.trim()
                        val isValidPkg = trimmedPkg.isNotEmpty() && PKG_NAME_REGEX.matches(trimmedPkg)
                        val deviceMatch = remember(trimmedPkg) {
                            if (isValidPkg) viewModel.getDeviceAppMetadata(trimmedPkg) else null
                        }

                        Column {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AppSurface2,
                                border = BorderStroke(1.dp, AppLine),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "للمستخدم المتقدم فقط. إن كنت لا تعرف معرّف الحزمة، استخدم تبويب «بحث» بدلاً من هذا.",
                                    modifier = Modifier.padding(11.dp),
                                    fontSize = 10.5.sp,
                                    color = AppMuted,
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = manualPkg,
                                onValueChange = { next ->
                                    manualPkg = next
                                    val candidate = viewModel.getDeviceAppMetadata(next.trim())
                                    if (candidate != null) {
                                        if (manualName.isBlank()) manualName = candidate.name
                                        manualVersion = candidate.version
                                    }
                                },
                                label = { Text("معرّف الحزمة") },
                                placeholder = { Text("com.example.app") },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppAccent,
                                    unfocusedBorderColor = AppLine,
                                    focusedTextColor = AppInk,
                                    unfocusedTextColor = AppInk
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val hintText: String
                            val hintColor: Color
                            when {
                                trimmedPkg.isEmpty() -> {
                                    hintText = "يُستخدم لتعريف التطبيق بشكل فريد"
                                    hintColor = AppMuted
                                }
                                !isValidPkg -> {
                                    hintText = "معرّف غير صالح — يجب أن يكون مثل com.example.app"
                                    hintColor = AppDanger
                                }
                                deviceMatch != null -> {
                                    hintText = "✓ وجدنا على الجهاز: ${deviceMatch.name}"
                                    hintColor = AppAccent
                                }
                                else -> {
                                    hintText = "غير مثبت على الجهاز — أدخل الاسم يدويًا"
                                    hintColor = AppMuted
                                }
                            }
                            Text(hintText, fontSize = 10.5.sp, color = hintColor)

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = manualName,
                                onValueChange = { manualName = it },
                                label = { Text("اسم التطبيق") },
                                placeholder = { Text("اختياري — يُملأ تلقائيًا إن وُجد") },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AppAccent,
                                    unfocusedBorderColor = AppLine,
                                    focusedTextColor = AppInk,
                                    unfocusedTextColor = AppInk
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = manualVersion,
                                    onValueChange = { manualVersion = it },
                                    label = { Text("الإصدار") },
                                    placeholder = { Text("1.0.0") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AppAccent,
                                        unfocusedBorderColor = AppLine,
                                        focusedTextColor = AppInk,
                                        unfocusedTextColor = AppInk
                                    ),
                                    modifier = Modifier.weight(1f)
                                )

                                var kindExpanded by remember { mutableStateOf(false) }
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = { kindExpanded = true },
                                        shape = RoundedCornerShape(13.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                                        border = BorderStroke(1.dp, AppLine),
                                        modifier = Modifier.fillMaxWidth().height(56.dp)
                                    ) {
                                        Text(if (manualKind == "system") "نظام" else "مستخدم")
                                    }
                                    DropdownMenu(
                                        expanded = kindExpanded,
                                        onDismissRequest = { kindExpanded = false },
                                        containerColor = AppSurface2
                                    ) {
                                        DropdownMenuItem(text = { Text("مستخدم", color = AppInk) }, onClick = { manualKind = "user"; kindExpanded = false })
                                        DropdownMenuItem(text = { Text("نظام", color = AppInk) }, onClick = { manualKind = "system"; kindExpanded = false })
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    if (trimmedPkg.isBlank()) {
                                        viewModel.showToast("أدخل معرّف الحزمة")
                                        return@Button
                                    }
                                    if (!PKG_NAME_REGEX.matches(trimmedPkg)) {
                                        viewModel.showToast("معرّف الحزمة غير صالح (مثال: com.example.app)")
                                        return@Button
                                    }
                                    val detected = viewModel.detectSource(trimmedPkg)
                                    viewModel.addApp(
                                        name = manualName.ifBlank { deviceMatch?.name ?: "تطبيق مجهول" },
                                        pkg = trimmedPkg,
                                        version = manualVersion.ifBlank { "1.0.0" },
                                        kind = manualKind,
                                        icon = deviceMatch?.iconSymbol ?: "▦",
                                        tone = deviceMatch?.tone ?: "",
                                        source = detected.source,
                                        downloadUrl = detected.url,
                                        sourceAuto = true
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("إضافة التطبيق", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF05201A))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RowScope.AddTabButton(title: String, iconResId: Int, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) AppAccent.copy(alpha = 0.12f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, AppAccent.copy(alpha = 0.14f)) else null,
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = null,
                tint = if (active) AppAccent else AppMuted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) AppAccent else AppMuted
            )
        }
    }
}

@Composable
fun CatalogItemRow(
    name: String,
    pkg: String,
    icon: String,
    tone: String,
    isAdded: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isAdded) { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            AppIconBadge(
                packageName = pkg,
                fallbackSymbol = icon,
                tone = tone,
                boxSize = 40.dp,
                cornerRadius = 13.dp,
                iconPaddingSize = 30.dp,
                fontSize = 16.sp
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pkg,
                    fontSize = 10.sp,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (isAdded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0x22E8B86A),
                    border = BorderStroke(1.dp, Color(0x33E8B86A))
                ) {
                    Text(
                        text = "مضاف",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppGold
                    )
                }
            } else {
                Text("‹", fontSize = 18.sp, color = Color(0xFF58706B))
            }
        }
    }
}

fun parseStoreUrl(url: String): ParsedStoreLink {
    return try {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return ParsedStoreLink(null, null)
        when {
            host.contains("play.google.com") -> {
                val id = uri.getQueryParameter("id")?.takeIf { it.isNotBlank() }
                ParsedStoreLink(pkg = id, source = "Google Play")
            }
            host.contains("f-droid.org") -> {
                val segments = uri.pathSegments
                val idx = segments.indexOf("packages")
                val pkg = if (idx != -1 && segments.size > idx + 1) segments[idx + 1] else null
                ParsedStoreLink(pkg = pkg, source = "F-Droid")
            }
            host.contains("github.com") -> {
                ParsedStoreLink(
                    pkg = null,
                    source = "GitHub",
                    hint = "لا يمكن استخراج معرّف الحزمة من رابط GitHub — استخدم البحث أو الإدخال اليدوي"
                )
            }
            else -> ParsedStoreLink(null, null)
        }
    } catch (_: Exception) {
        ParsedStoreLink(null, null)
    }
}
