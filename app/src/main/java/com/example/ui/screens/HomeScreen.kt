package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppEntity
import com.example.ui.MainViewModel
import com.example.ui.components.AppIconBadge
import com.example.ui.components.ShimmerSkeletonRow
import com.example.ui.components.formatRelativeTimeAr
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val apps by viewModel.apps.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val filterTab by viewModel.filterTab.collectAsState()
    val selectMode by viewModel.selectMode.collectAsState()
    val selectedPackages by viewModel.selectedPackages.collectAsState()
    val isShowingSkeleton by viewModel.isShowingSkeleton.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val filteredApps = remember(apps, searchQuery, filterTab, prefs.showSystem, prefs.sortBy) {
        val base = apps.filter { a ->
            val systemOk = prefs.showSystem || a.kind != "system"
            val filterOk = when (filterTab) {
                "user" -> a.kind == "user"
                "system" -> a.kind == "system"
                "saved" -> a.saved
                "imported" -> a.imported
                else -> true
            }
            val queryOk = searchQuery.isBlank() ||
                a.name.contains(searchQuery, ignoreCase = true) ||
                a.packageName.contains(searchQuery, ignoreCase = true)
            systemOk && filterOk && queryOk
        }

        when (prefs.sortBy) {
            "name-desc" -> base.sortedByDescending { it.name.lowercase() }
            "version" -> base.sortedBy { it.version }
            "source" -> base.sortedBy { it.source }
            else -> base.sortedBy { it.name.lowercase() }
        }
    }

    var searchFocused by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "heroDotPulse")
    val dotGlowAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Restart),
        label = "dotGlow"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Hero card with refined gradient frame, inner glass stat panel, & radial/diagonal accents
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                border = BorderStroke(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            AppAccent.copy(alpha = 0.65f),
                            Color.White.copy(alpha = 0.18f),
                            AppAccent2.copy(alpha = 0.45f),
                            Color(0x55607CFF)
                        )
                    )
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF0E3932), Color(0xFF145A4E), Color(0xFF0B2C27))
                            )
                        )
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x4D3EE6A8), Color.Transparent),
                                    center = Offset(size.width * 0.18f, 0f),
                                    radius = size.width * 0.55f
                                )
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x2E607CFF), Color.Transparent),
                                    center = Offset(size.width * 0.95f, size.height),
                                    radius = size.width * 0.55f
                                )
                            )
                            // Diagonal subtle stripes matching .hero::after
                            val step = 22.dp.toPx()
                            var x = -size.height
                            while (x < size.width + size.height) {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.035f),
                                    start = Offset(x, 0f),
                                    end = Offset(x + size.height * 0.5f, size.height),
                                    strokeWidth = 1.dp.toPx()
                                )
                                x += step
                            }
                            // Subtle inner specular rim
                            val insetPx = 3.dp.toPx()
                            val cornerPx = 23.dp.toPx()
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.Transparent
                                    )
                                ),
                                topLeft = Offset(insetPx, insetPx),
                                size = Size(size.width - insetPx * 2f, size.height - insetPx * 2f),
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "نظرة عامة",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF9FD8CB)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = "فهرسك في لمحة",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                            ) {
                                Text(
                                    text = "بدون APK",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFD9FFF4)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0x33051613),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatItem(
                                    count = formatDigits(apps.size),
                                    label = "إجمالي السجلات",
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalDivider(
                                    color = Color.White.copy(alpha = 0.12f),
                                    thickness = 1.dp,
                                    modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                                )
                                StatItem(
                                    count = formatDigits(apps.count { it.installed }),
                                    label = "تطبيق مثبت",
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalDivider(
                                    color = Color.White.copy(alpha = 0.12f),
                                    thickness = 1.dp,
                                    modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                                )
                                StatItem(
                                    count = formatDigits(apps.count { it.saved }),
                                    label = "محفوظة",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(AppAccent.copy(alpha = dotGlowAlpha))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(AppAccent)
                                    )
                                }
                                Text(
                                    text = styledNumberText("آخر تحديث محلي · ${formatRelativeTimeAr(prefs.lastSyncTime, nowMs)}"),
                                    fontSize = 11.sp,
                                    color = Color(0xFF9FD8CB)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.refreshDeviceIndex(silent = false) },
                                enabled = !isSyncing
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_refresh),
                                    contentDescription = "تحديث فهرس الجهاز",
                                    tint = Color(0xFFD9FFF4),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search input matching .search in UI_V3.html
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(17.dp),
                color = if (searchFocused) AppSurface2 else AppSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (searchFocused) AppAccent.copy(alpha = 0.55f) else AppLine
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_search),
                        contentDescription = "بحث",
                        tint = AppMuted,
                        modifier = Modifier.size(19.dp)
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = {
                            Text(
                                "ابحث باسم التطبيق أو الحزمة...",
                                color = Color(0xFF6B817C),
                                fontSize = 13.5.sp
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = AppInk,
                            unfocusedTextColor = AppInk,
                            cursorColor = AppAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { searchFocused = it.isFocused }
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(AppSurface3),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "مسح البحث",
                                    tint = AppMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Filter Chips matching .filters in UI_V3.html
        item {
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val chips = listOf(
                    "all" to "الكل",
                    "user" to "تطبيقاتي",
                    "saved" to "محفوظة",
                    "imported" to "مستوردة",
                    "system" to "النظام"
                )
                items(chips) { (key, label) ->
                    val active = filterTab == key
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(30.dp))
                            .background(
                                if (active) Brush.linearGradient(listOf(AppAccent, AppAccent2))
                                else Brush.linearGradient(listOf(AppSurface, AppSurface))
                            )
                            .border(
                                width = 1.dp,
                                color = if (active) Color.Transparent else AppLine,
                                shape = RoundedCornerShape(30.dp)
                            )
                            .clickable { viewModel.setFilterTab(key) }
                            .padding(horizontal = 15.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color(0xFF062019) else Color(0xFF9BB0AB)
                        )
                    }
                }
            }
        }

        // List Header: title, count, sort dropdown, SVG multi-select button
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "التطبيقات",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AppInk
                    )
                    Text(
                        text = styledNumberText(getAppCountText(filteredApps.size)),
                        fontSize = 11.5.sp,
                        color = AppMuted
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = AppInk,
                                containerColor = AppSurface
                            ),
                            border = BorderStroke(1.dp, AppLine),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = when (prefs.sortBy) {
                                    "name-desc" -> "الاسم ي-أ"
                                    "version" -> "الإصدار"
                                    "source" -> "المصدر"
                                    else -> "الاسم أ-ي"
                                },
                                fontSize = 11.sp
                            )
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            containerColor = AppSurface2
                        ) {
                            DropdownMenuItem(
                                text = { Text("الاسم أ-ي", color = AppInk) },
                                onClick = { viewModel.setSortBy("name"); expanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text("الاسم ي-أ", color = AppInk) },
                                onClick = { viewModel.setSortBy("name-desc"); expanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text("الإصدار", color = AppInk) },
                                onClick = { viewModel.setSortBy("version"); expanded = false }
                            )
                            DropdownMenuItem(
                                text = { Text("المصدر", color = AppInk) },
                                onClick = { viewModel.setSortBy("source"); expanded = false }
                            )
                        }
                    }

                    IconButton(onClick = { viewModel.toggleSelectMode() }) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selectMode) AppAccent.copy(alpha = 0.12f) else AppSurface)
                                .border(
                                    1.dp,
                                    if (selectMode) AppAccent.copy(alpha = 0.3f) else AppLine,
                                    RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_select_mode),
                                contentDescription = "تحديد متعدد",
                                tint = if (selectMode) AppAccent else AppMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Content: Skeleton / Contextual Empty States / App Rows
        if (isShowingSkeleton) {
            items(3) {
                ShimmerSkeletonRow()
            }
        } else if (filteredApps.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AppSurface,
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when {
                            searchQuery.isNotBlank() -> {
                                Text(
                                    text = "لا توجد تطبيقات مطابقة لـ \"$searchQuery\"",
                                    color = AppMuted,
                                    fontSize = 12.5.sp
                                )
                                OutlinedButton(
                                    onClick = { viewModel.setSearchQuery("") },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f))
                                ) {
                                    Text("مسح البحث", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            !prefs.showSystem && filterTab == "all" && apps.all { it.kind == "system" } -> {
                                Text(
                                    text = "لا توجد تطبيقات مستخدم بعد",
                                    color = AppMuted,
                                    fontSize = 12.5.sp
                                )
                                Button(
                                    onClick = { viewModel.setShowAddAppSheet(true) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppAccent)
                                ) {
                                    Text(
                                        "＋ إضافة تطبيق",
                                        color = Color(0xFF05201A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                            filterTab == "saved" -> {
                                Text(
                                    text = "لا توجد تطبيقات محفوظة بعد",
                                    color = AppMuted,
                                    fontSize = 12.5.sp
                                )
                                OutlinedButton(
                                    onClick = { viewModel.setFilterTab("all") },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f))
                                ) {
                                    Text("عرض الكل", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            else -> {
                                Text(
                                    text = "لا توجد تطبيقات في هذا التصنيف",
                                    color = AppMuted,
                                    fontSize = 12.5.sp
                                )
                                OutlinedButton(
                                    onClick = { viewModel.setFilterTab("all") },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f))
                                ) {
                                    Text("عرض الكل", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredApps, key = { it.packageName }) { app ->
                val isSelected = selectedPackages.contains(app.packageName)
                AppRowItem(
                    app = app,
                    selectMode = selectMode,
                    isSelected = isSelected,
                    onClick = {
                        if (selectMode) viewModel.toggleSelectPackage(app.packageName)
                        else viewModel.setSelectedAppPkg(app.packageName)
                    }
                )
            }
        }
    }
}

@Composable
fun StatItem(count: String, label: String, modifier: Modifier = Modifier) {
    val numberFont = LocalNumberFontFamily.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = count,
            style = TextStyle(
                fontFamily = numberFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                fontFeatureSettings = "tnum",
                letterSpacing = 0.4.sp
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = Color(0xFFA9D6CB)
        )
    }
}

@Composable
fun AppRowItem(
    app: AppEntity,
    selectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = if (isSelected) AppAccent.copy(alpha = 0.12f) else AppSurface,
        border = BorderStroke(1.dp, if (isSelected) AppAccent.copy(alpha = 0.35f) else AppLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectMode) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isSelected) AppAccent else AppSurface2)
                        .border(
                            1.5.dp,
                            if (isSelected) Color.Transparent else AppLine,
                            RoundedCornerShape(7.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Text("✓", color = Color(0xFF05201A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            AppIconBadge(
                packageName = app.packageName,
                fallbackSymbol = app.icon,
                tone = app.tone,
                iconPath = app.iconPath
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = app.packageName,
                    fontSize = 10.5.sp,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = styledNumberText("${if (app.kind == "system") "تطبيق نظام" else "تطبيق مستخدم"} · ${app.version}${if (app.source.isNotEmpty()) " · ${app.source}" else ""}"),
                    fontSize = 10.sp,
                    color = Color(0xFF6B817C),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val tagText = when {
                app.imported && !app.installed -> "مستورد"
                app.saved -> "محفوظ"
                app.imported -> "مستورد · مثبت"
                !app.installed -> "مؤرشف"
                else -> "مثبت"
            }
            val isGoldTag = app.saved || !app.installed
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isGoldTag) Color(0x22E8B86A) else AppAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, if (isGoldTag) Color(0x33E8B86A) else AppAccent.copy(alpha = 0.15f))
            ) {
                Text(
                    text = tagText,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isGoldTag) AppGold else AppAccent
                )
            }

            if (!selectMode) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = null,
                    tint = Color(0xFF58706B),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

fun getAppCountText(n: Int): String {
    return when (n) {
        0 -> "لا توجد تطبيقات"
        1 -> "تطبيق واحد"
        2 -> "تطبيقان"
        in 3..10 -> "$n تطبيقات"
        else -> "$n تطبيقًا"
    }
}
