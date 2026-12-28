package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.components.*
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mainViewModel: MainViewModel = viewModel()
            MyApplicationTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MainAppScreen(viewModel = mainViewModel)
                }
            }
        }
    }
}

@Composable
fun MainAppScreen(viewModel: MainViewModel = viewModel()) {
    var currentTab by remember { mutableIntStateOf(0) }
    val selectMode by viewModel.selectMode.collectAsState()
    val selectedPackages by viewModel.selectedPackages.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val isUploadingSync by viewModel.isUploadingSync.collectAsState()
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = selectMode || currentTab != 0) {
        if (selectMode) {
            viewModel.clearSelection()
        } else if (currentTab != 0) {
            currentTab = 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // Multi-spot ambient background matching .bg-decor in UI_V3.html
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x243EE6A8), Color.Transparent),
                        center = Offset(900f, -80f),
                        radius = 950f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x1A607CFF), Color.Transparent),
                        center = Offset(-80f, 520f),
                        radius = 850f
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(Brush.linearGradient(listOf(AppAccent, AppAccent2, Color(0xFF0F5C4C))))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(17.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_logo_grid),
                                contentDescription = "شعار فهرس التطبيقات",
                                tint = Color(0xFF05201A),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column {
                            Text(text = "فهرس التطبيقات", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                            Text(text = "إدارة تطبيقاتك ونسخ بياناتها", fontSize = 11.5.sp, color = AppMuted)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(
                            visible = isUploadingSync,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            SyncIndicatorPill()
                        }

                        Surface(
                            shape = RoundedCornerShape(30.dp),
                            color = AppAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "محلي",
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppAccent
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    if (selectMode && selectedPackages.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xEB111E1C),
                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.25f)),
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = AppAccent.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.2f))
                                ) {
                                    Text(
                                        text = styledNumberText("${selectedPackages.size} محدد"),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppAccent
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BulkButton("حفظ", isDanger = false, isGhost = false) { viewModel.bulkSave() }
                                    BulkButton("نسخ", isDanger = false, isGhost = false) { viewModel.bulkBackup() }
                                    BulkButton("حذف", isDanger = true, isGhost = false) { showBulkDeleteConfirm = true }
                                    BulkButton("إلغاء", isDanger = false, isGhost = true) { viewModel.clearSelection() }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Color(0xDC111E1C),
                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.12f)),
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BottomNavItem("التطبيقات", R.drawable.ic_nav_apps, currentTab == 0) {
                                    currentTab = 0
                                    if (selectMode) viewModel.clearSelection()
                                    viewModel.triggerSkeletonBriefly()
                                }
                                BottomNavItem("النسخ", R.drawable.ic_nav_backup, currentTab == 1) {
                                    currentTab = 1
                                    if (selectMode) viewModel.clearSelection()
                                }
                                BottomNavItem("المصادر", R.drawable.ic_nav_sources, currentTab == 2) {
                                    currentTab = 2
                                    if (selectMode) viewModel.clearSelection()
                                }
                                BottomNavItem("الإعدادات", R.drawable.ic_nav_settings, currentTab == 3) {
                                    currentTab = 3
                                    if (selectMode) viewModel.clearSelection()
                                }
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab == 0 && !selectMode) {
                    FloatingActionButton(
                        onClick = { viewModel.setShowAddAppSheet(true) },
                        containerColor = AppAccent,
                        contentColor = Color(0xFF05201A),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_add_plus),
                            contentDescription = "إضافة تطبيق",
                            tint = Color(0xFF05201A),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                when (currentTab) {
                    0 -> HomeScreen(viewModel)
                    1 -> BackupScreen(viewModel)
                    2 -> SourcesScreen(viewModel)
                    3 -> SettingsScreen(viewModel)
                }
            }
        }

        DetailSheet(viewModel)
        AddAppSheet(viewModel)
        EditAppSheet(viewModel)
        LinkSheet(viewModel)
        PreviewSheet(viewModel)
        SourceSheet(viewModel)
        TransferSheet(viewModel)

        if (showBulkDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirm = false },
                containerColor = AppSurface,
                title = { Text("تأكيد الحذف", color = AppInk, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        styledNumberText("حذف ${selectedPackages.size} تطبيق من الفهرس؟"),
                        color = AppMuted,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showBulkDeleteConfirm = false
                            viewModel.bulkDelete()
                        }
                    ) {
                        Text("حذف", color = AppDanger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirm = false }) {
                        Text("إلغاء", color = AppMuted)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 104.dp)
        ) {
            toastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = AppAccent,
                    shadowElevation = 10.dp
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF05201A)
                    )
                }
            }
        }
    }
}

@Composable
fun SyncIndicatorPill() {
    val pulse = rememberInfiniteTransition(label = "syncPulse")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "syncDot"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x21E8B86A),
        border = BorderStroke(1.dp, Color(0x33E8B86A))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(AppGold)
            )
            Text(
                text = "جارٍ المعالجة...",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppGold
            )
        }
    }
}

@Composable
fun RowScope.BottomNavItem(label: String, iconResId: Int, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(19.dp),
        color = if (active) AppAccent.copy(alpha = 0.12f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, AppAccent.copy(alpha = 0.14f)) else null,
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = label,
                tint = if (active) AppAccent else Color(0xFF7D9690),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) AppAccent else Color(0xFF7D9690)
            )
        }
    }
}

@Composable
fun BulkButton(label: String, isDanger: Boolean, isGhost: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = when {
                isDanger -> AppDanger
                isGhost -> AppMuted
                else -> AppAccent
            },
            containerColor = when {
                isDanger -> Color(0x14FF7A7A)
                isGhost -> Color.Transparent
                else -> AppAccent.copy(alpha = 0.12f)
            }
        ),
        border = BorderStroke(
            1.dp,
            when {
                isDanger -> Color(0x33FF7A7A)
                isGhost -> AppLine
                else -> AppAccent.copy(alpha = 0.18f)
            }
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
