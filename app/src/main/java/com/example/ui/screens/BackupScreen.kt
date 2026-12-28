package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.ui.MainViewModel
import com.example.ui.components.formatRelativeTimeAr
import com.example.ui.theme.*
import com.example.worker.AutoBackupWorker
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsState()
    val backupHistory by viewModel.backupHistory.collectAsState()
    val isBackupRunning by viewModel.isBackupRunning.collectAsState()
    val currentStepIndex by viewModel.backupStepIndex.collectAsState()
    val backupProgress by viewModel.backupProgress.collectAsState()
    val driveBackups by viewModel.driveBackups.collectAsState()
    val isDriveBusy by viewModel.isDriveBusy.collectAsState()
    val driveAuthIntentSender by viewModel.driveAuthIntentSender.collectAsState()

    val targetProgress = when {
        isBackupRunning -> backupProgress
        prefs.backedUp -> 1.0f
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(targetValue = targetProgress, label = "backupRing")
    val strokeWidth = with(LocalDensity.current) { 9.dp.toPx() }

    val steps = listOf(
        "جمع بيانات الفهرس والأيقونات",
        "ضغط أرشيف .lcapps (بدون APK)",
        "حفظ النسخة في الوجهة المحددة",
        "التحقق من السلامة"
    )

    var showTimePicker by remember { mutableStateOf(false) }

    // Real SAF launchers (zero broad storage permissions needed!)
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

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.setBackupFolderUri(uri)
        }
    }

    val jsonLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectJsonLinksFromSafUri(uri)
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveConsentResult(result.data)
    }

    LaunchedEffect(driveAuthIntentSender) {
        val sender = driveAuthIntentSender ?: return@LaunchedEffect
        viewModel.clearDriveAuthIntentSender()
        try {
            driveConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } catch (_: Exception) {
            viewModel.showToast("تعذر فتح نافذة موافقة Google Drive")
        }
    }

    LaunchedEffect(prefs.driveConnected) {
        if (prefs.driveConnected && driveBackups.isEmpty()) {
            viewModel.refreshDriveBackups()
        }
    }

    var notificationsGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
        viewModel.showToast(if (granted) "تم تفعيل إشعارات النسخ الاحتياطي" else "تم رفض إذن الإشعارات")
    }

    val batteryIgnoring = remember(prefs.autoBackupEnabled) {
        try {
            val pm = context.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun openAppSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.showToast("تعذر فتح إعدادات التطبيق")
        }
    }

    fun shareBackupFile(filePath: String?) {
        if (filePath.isNullOrBlank()) {
            viewModel.showToast("الملف غير متوفر محليًا")
            return
        }
        val file = File(filePath)
        if (!file.exists()) {
            viewModel.showToast("ملف النسخة غير موجود")
            return
        }
        try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "مشاركة نسخة .lcapps"))
        } catch (_: Exception) {
            viewModel.showToast("تعذر مشاركة الملف")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 110.dp)
    ) {
        Text(
            text = "النسخ الاحتياطي",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AppInk
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "احفظ بيانات الفهرس وأيقونات التطبيقات في ملف .lcapps، دون ملفات APK.",
            fontSize = 12.sp,
            color = AppMuted,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Main Backup Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = AppSurface),
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x1E3EE6A8), Color.Transparent),
                            radius = 420f
                        )
                    )
                    .padding(22.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(132.dp)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().rotate(-90f)) {
                            drawArc(
                                color = AppSurface3,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.linearGradient(listOf(AppAccent, AppAccent2)),
                                startAngle = 0f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${(animatedProgress * 100).toInt()}%",
                                style = TextStyle(
                                    fontFamily = LocalNumberFontFamily.current,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AppInk,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            Text(
                                text = when {
                                    isBackupRunning -> "جاري..."
                                    prefs.backedUp -> "مكتملة"
                                    else -> "لا نسخة"
                                },
                                fontSize = 10.sp,
                                color = AppMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = when {
                            isBackupRunning -> "جاري إنشاء النسخة..."
                            prefs.backedUp -> "تم إنشاء النسخة بنجاح"
                            else -> "لم تُنشئ نسخة بعد"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppInk
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (prefs.backedUp)
                            "حُفظت بيانات الفهرس والأيقونات في أرشيف .lcapps قابل للنقل."
                        else
                            "النسخة الحقيقية تحفظ بيانات التطبيقات والأيقونات في ملف قابل للنقل.",
                        fontSize = 12.sp,
                        color = AppMuted,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )

                    if (isBackupRunning) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = AppSurface2,
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                steps.forEachIndexed { index, stepLabel ->
                                    val isDone = currentStepIndex > index
                                    val isActive = currentStepIndex == index
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(vertical = 5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(if (isDone) AppAccent else Color.Transparent)
                                                .border(
                                                    2.dp,
                                                    if (isDone || isActive) AppAccent else AppLine,
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isDone) {
                                                Text(
                                                    "✓",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF05201A)
                                                )
                                            }
                                        }
                                        Text(
                                            text = stepLabel,
                                            fontSize = 11.5.sp,
                                            color = when {
                                                isDone -> AppAccent
                                                isActive -> AppInk
                                                else -> AppMuted
                                            },
                                            fontWeight = if (isActive || isDone) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppSurface2,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ما يُحفظ في النسخة",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppMuted
                            )
                            SavedItemRow(included = true, text = "أسماء التطبيقات والإصدارات والأيقونات")
                            SavedItemRow(included = true, text = "معرّفات الحزم (package names)")
                            SavedItemRow(included = true, text = "روابط التحميل والمصادر")
                            SavedItemRow(included = false, text = "ملفات APK")
                            SavedItemRow(included = false, text = "الصلاحيات الفعلية")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { viewModel.runRealBackup(isAuto = false) },
                        enabled = !isBackupRunning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = when {
                                isBackupRunning -> "جاري الإنشاء..."
                                prefs.backedUp -> "تحديث النسخة"
                                else -> "إنشاء نسخة الآن"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF05201A)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { viewModel.setShowPreviewSheet(true) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AppAccent,
                            containerColor = AppAccent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_eye),
                            contentDescription = null,
                            tint = AppAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "معاينة محتوى النسخة", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Google Drive Account Linking & Cloud Backups Card
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(
                1.dp,
                if (prefs.driveConnected) AppAccent.copy(alpha = 0.35f) else AppLine
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_cloud),
                            contentDescription = null,
                            tint = if (prefs.driveConnected) AppAccent else AppGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "حساب Google Drive",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppInk
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (prefs.driveConnected) AppAccent.copy(alpha = 0.14f) else AppSurface3,
                        border = BorderStroke(
                            1.dp,
                            if (prefs.driveConnected) AppAccent.copy(alpha = 0.3f) else AppLine
                        )
                    ) {
                        Text(
                            text = if (prefs.driveConnected) "متصل ✓" else "غير مرتبط",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (prefs.driveConnected) AppAccent else AppMuted,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (prefs.driveConnected) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = AppSurface2,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = prefs.driveAccountName?.takeIf { it.isNotBlank() } ?: "حساب Google",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = prefs.driveAccountEmail.orEmpty(),
                                fontSize = 11.sp,
                                color = AppMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = styledNumberText(
                                    "المجلد: AppIndexBackup · " + (prefs.lastDriveSyncTime?.let {
                                        "آخر رفع ${formatRelativeTimeAr(it)}"
                                    } ?: "جاهز للرفع التلقائي")
                                ),
                                fontSize = 10.5.sp,
                                color = AppAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.refreshDriveBackups() },
                            enabled = !isDriveBusy,
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = AppAccent,
                                containerColor = AppAccent.copy(alpha = 0.12f)
                            ),
                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.2f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(
                                text = if (isDriveBusy) "جاري التحديث..." else "تحديث النسخ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.disconnectGoogleDrive() },
                            enabled = !isDriveBusy,
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = AppDanger,
                                containerColor = AppDanger.copy(alpha = 0.08f)
                            ),
                            border = BorderStroke(1.dp, AppDanger.copy(alpha = 0.24f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("فك الربط", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (driveBackups.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = AppSurface2,
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = styledNumberText("نسخك السحابية في Drive (${driveBackups.size})"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppMuted
                                )
                                driveBackups.take(5).forEachIndexed { idx, file ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = file.name,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AppInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = styledNumberText(formatDriveSize(file.sizeBytes)),
                                                fontSize = 10.sp,
                                                color = AppMuted
                                            )
                                        }
                                        TextButton(
                                            onClick = { viewModel.restoreFromDriveBackup(file) },
                                            enabled = !isDriveBusy,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = "استعادة",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AppAccent
                                            )
                                        }
                                    }
                                    if (idx < driveBackups.take(5).lastIndex) {
                                        HorizontalDivider(color = AppLine)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "اربط حساب Google لرفع نسخ .lcapps تلقائيًا إلى مجلد AppIndexBackup في Drive واستعادتها على أي جهاز.",
                        fontSize = 12.sp,
                        color = AppMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val activity = context.findActivity()
                            if (activity != null) {
                                viewModel.startDriveConnect(activity)
                            } else {
                                viewModel.showToast("تعذر العثور على شاشة التطبيق النشطة")
                            }
                        },
                        enabled = !isDriveBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("connect_google_drive_button")
                    ) {
                        if (isDriveBusy) {
                            CircularProgressIndicator(
                                color = Color(0xFF05201A),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "جاري الربط...",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF05201A)
                            )
                        } else {
                            Text(
                                text = "ربط حساب Google Drive",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF05201A)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scheduled Auto Backup Panel
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_cloud),
                                contentDescription = null,
                                tint = AppAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "النسخ التلقائي المجدول",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "نسخ دورية مجدولة عبر WorkManager إلى مجلد الجهاز أو Google Drive.",
                            fontSize = 12.sp,
                            color = AppMuted,
                            lineHeight = 18.sp
                        )
                    }
                    Switch(
                        checked = prefs.autoBackupEnabled,
                        onCheckedChange = { viewModel.toggleAutoBackup() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF05201A),
                            checkedTrackColor = AppAccent,
                            uncheckedThumbColor = AppMuted,
                            uncheckedTrackColor = AppSurface3
                        )
                    )
                }

                if (prefs.autoBackupEnabled) {
                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("الوجهة", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = AppMuted)
                        var destExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(
                                onClick = { destExpanded = true },
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                                border = BorderStroke(1.dp, AppLine),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when (prefs.autoBackupDest) {
                                        "drive" -> if (prefs.driveConnected) "Google Drive" else "Google Drive (يتطلب الربط)"
                                        "both" -> "مجلد محلي + Google Drive"
                                        else -> "مجلد محلي على الجهاز"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            DropdownMenu(
                                expanded = destExpanded,
                                onDismissRequest = { destExpanded = false },
                                containerColor = AppSurface2
                            ) {
                                DropdownMenuItem(
                                    text = { Text("مجلد محلي على الجهاز", color = AppInk) },
                                    onClick = { viewModel.setAutoBackupDest("folder"); destExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Google Drive", color = AppInk) },
                                    onClick = { viewModel.setAutoBackupDest("drive"); destExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("مجلد محلي + Google Drive", color = AppInk) },
                                    onClick = { viewModel.setAutoBackupDest("both"); destExpanded = false }
                                )
                            }
                        }
                    }

                    if (prefs.autoBackupDest == "folder" || prefs.autoBackupDest == "both") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AppSurface2,
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_folder),
                                        contentDescription = null,
                                        tint = AppAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text("مجلد الحفظ الخارجي", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppInk)
                                        Text(
                                            text = if (prefs.backupFolderUri != null) "مجلد محدد وجاهز" else "اختياري — يُحفظ داخليًا افتراضيًا",
                                            fontSize = 10.5.sp,
                                            color = AppMuted
                                        )
                                    }
                                }
                                Button(
                                    onClick = { folderLauncher.launch(null) },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (prefs.backupFolderUri != null) AppAccent else AppAccent.copy(alpha = 0.12f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = if (prefs.backupFolderUri != null) "محدد ✓" else "اختيار",
                                        fontSize = 11.sp,
                                        color = if (prefs.backupFolderUri != null) Color(0xFF05201A) else AppAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("وقت التكرار", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = AppMuted)
                        var freqExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(
                                onClick = { freqExpanded = true },
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                                border = BorderStroke(1.dp, AppLine),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when (prefs.autoBackupFreq) {
                                        "6h" -> "كل 6 ساعات"
                                        "12h" -> "كل 12 ساعة"
                                        "weekly" -> "أسبوعيًا"
                                        else -> "يوميًا"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            DropdownMenu(
                                expanded = freqExpanded,
                                onDismissRequest = { freqExpanded = false },
                                containerColor = AppSurface2
                            ) {
                                DropdownMenuItem(
                                    text = { Text(styledNumberText("كل 6 ساعات"), color = AppInk) },
                                    onClick = { viewModel.setAutoBackupFreq("6h"); freqExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(styledNumberText("كل 12 ساعة"), color = AppInk) },
                                    onClick = { viewModel.setAutoBackupFreq("12h"); freqExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("يوميًا", color = AppInk) },
                                    onClick = { viewModel.setAutoBackupFreq("daily"); freqExpanded = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("أسبوعيًا", color = AppInk) },
                                    onClick = { viewModel.setAutoBackupFreq("weekly"); freqExpanded = false }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("الوقت المفضل", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = AppMuted)
                        OutlinedButton(
                            onClick = { showTimePicker = true },
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(
                                text = prefs.autoBackupTime.toStandardDigits(),
                                style = TextStyle(
                                    fontFamily = LocalNumberFontFamily.current,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text("تغيير", color = AppAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("على Android، فعّل استثناء تحسين البطارية لضمان دقة الجدولة.", fontSize = 10.5.sp, color = AppMuted)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val pendingNewCount = viewModel.getNewAppsPendingCount()
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = AppSurface2,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = "التعرّف على التطبيقات الجديدة فقط",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppInk
                                    )
                                    Text(
                                        text = styledNumberText(
                                            if (prefs.cloudBackupNewOnly)
                                                "يُصدّر الجديد والمحدّث فقط ($pendingNewCount بانتظار التصدير)"
                                            else
                                                "يشمل كامل الفهرس في كل دورة نسخ"
                                        ),
                                        fontSize = 10.5.sp,
                                        color = AppMuted
                                    )
                                }
                                Switch(
                                    checked = prefs.cloudBackupNewOnly,
                                    onCheckedChange = { viewModel.toggleCloudBackupNewOnly() },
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
                                        text = "تصدير تطبيقات النظام في النسخ السحابي",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppInk
                                    )
                                    Text(
                                        text = "يُحفظ هذا الخيار دائمًا بعد كل مزامنة",
                                        fontSize = 10.5.sp,
                                        color = AppMuted
                                    )
                                }
                                Switch(
                                    checked = prefs.exportIncludeSystem,
                                    onCheckedChange = { viewModel.toggleExportIncludeSystem() },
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

                    Spacer(modifier = Modifier.height(12.dp))

                    val nextRunMillis = remember(prefs.autoBackupFreq, prefs.autoBackupTime) {
                        AutoBackupWorker.computeNextRunEpoch(prefs.autoBackupFreq, prefs.autoBackupTime)
                    }

                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = AppSurface2,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("آخر نسخة تلقائية", fontSize = 11.5.sp, color = AppMuted)
                                Text(
                                    text = prefs.lastAutoBackupTime?.let {
                                        styledNumberText(formatRelativeTimeAr(it))
                                    } ?: androidx.compose.ui.text.AnnotatedString("لم تتم بعد"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                            }
                            HorizontalDivider(color = AppLine)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("النسخة القادمة", fontSize = 11.5.sp, color = AppMuted)
                                Text(
                                    text = styledNumberText(formatRelativeTimeAr(nextRunMillis)),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppAccent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = { viewModel.runRealBackup(isAuto = true) },
                        enabled = !isBackupRunning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AppAccent,
                            containerColor = AppAccent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_play),
                            contentDescription = null,
                            tint = AppAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تشغيل نسخة الآن", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Required Permissions Panel (Real system state + real intent)
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_shield_lock),
                        contentDescription = null,
                        tint = AppAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(text = "تصاريح Android وحالة النظام", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "الحالة الفعلية للأذونات المستخدمة لجدولة النسخ والإشعارات.",
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    PermStatusRow(
                        title = "POST_NOTIFICATIONS",
                        subtitle = "لإظهار إشعار عند اكتمال النسخة (Android 13+)",
                        checked = notificationsGranted,
                        onToggle = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAppSettings()
                            }
                        }
                    )
                    PermStatusRow(
                        title = "WORK_MANAGER_SCHEDULE",
                        subtitle = "لتشغيل النسخ التلقائي دوريًا في الخلفية",
                        checked = prefs.autoBackupEnabled,
                        onToggle = { viewModel.toggleAutoBackup() }
                    )
                    PermStatusRow(
                        title = "STORAGE_ACCESS_FRAMEWORK",
                        subtitle = "حفظ واستيراد ملفات .lcapps بأمان بدون إذن تخزين عام",
                        checked = true,
                        onToggle = { exportLauncher.launch("appindex_backup.lcapps") }
                    )
                    PermStatusRow(
                        title = "BATTERY_OPTIMIZATION",
                        subtitle = if (batteryIgnoring) "مستثنى من توفير البطارية" else "اضغط لفتح الإعدادات للاستثناء",
                        checked = batteryIgnoring,
                        onToggle = { openAppSettings() }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = { openAppSettings() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("فتح إعدادات الصلاحيات", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (backupHistory.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(19.dp),
                color = AppSurface,
                border = BorderStroke(1.dp, AppLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_history),
                            contentDescription = null,
                            tint = AppAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(text = "سجل النسخ الاحتياطية", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        backupHistory.take(8).forEachIndexed { idx, h ->
                            val timeStr = remember(h.timestamp) {
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale("ar"))
                                    .format(Date(h.timestamp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = styledNumberText("${h.size} · ${h.appCount} تطبيق"),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppInk
                                    )
                                    Text(
                                        text = styledNumberText("${destLabelAr(h.destination)} · $timeStr"),
                                        fontSize = 10.5.sp,
                                        color = AppMuted
                                    )
                                }
                                if (h.filePath != null) {
                                    IconButton(onClick = { shareBackupFile(h.filePath) }) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = "مشاركة ملف النسخة",
                                            tint = AppAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < backupHistory.take(8).lastIndex) {
                                HorizontalDivider(color = AppLine)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Import / Export SAF Panel
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "نقل البيانات (.lcapps و JSON)", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "استيراد وتصدير فهرسك أو ربط ملف روابط JSON بالتعرّف التلقائي عبر اسم الحزمة.",
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = AppSurface2,
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = styledNumberText(
                                        if (prefs.exportIncludeSystem)
                                            "مشمولة في التصدير (${viewModel.getExportCandidates().size} تطبيق)"
                                        else
                                            "مستخدم فقط (${viewModel.getExportCandidates().size} تطبيق)"
                                    ),
                                    fontSize = 10.5.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = prefs.exportIncludeSystem,
                                onCheckedChange = { viewModel.toggleExportIncludeSystem() },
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
                                    text = "استيراد تطبيقات النظام",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                                Text(
                                    text = if (prefs.importIncludeSystem)
                                        "مسموح باستيرادها — يُحفظ دائمًا بعد كل مزامنة"
                                    else
                                        "مستبعدة عند الاستيراد — يُحفظ دائمًا بعد كل مزامنة",
                                    fontSize = 10.5.sp,
                                    color = AppMuted
                                )
                            }
                            Switch(
                                checked = prefs.importIncludeSystem,
                                onCheckedChange = { viewModel.toggleImportIncludeSystem() },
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

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AppAccent,
                            containerColor = AppAccent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_download),
                            contentDescription = null,
                            tint = AppAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استيراد", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.openTransferSheet(tab = "export") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AppAccent,
                            containerColor = AppAccent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_upload),
                            contentDescription = null,
                            tint = AppAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تصدير", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { jsonLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppGold,
                        containerColor = AppGold.copy(alpha = 0.10f)
                    ),
                    border = BorderStroke(1.dp, AppGold.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_sources),
                        contentDescription = null,
                        tint = AppGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("استيراد روابط JSON (تعرّف تلقائي بالحزمة)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { viewModel.openTransferSheet(tab = "import") },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppInk,
                        containerColor = AppSurface2
                    ),
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_eye),
                        contentDescription = null,
                        tint = AppAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("عرض التطبيقات المصدّرة والمستوردة", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showTimePicker) {
        val parts = prefs.autoBackupTime.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 3
        val initMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val timePickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = AppSurface,
            title = { Text("اختر وقت النسخ التلقائي", color = AppInk, fontWeight = FontWeight.Bold) },
            text = {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = AppSurface2,
                        selectorColor = AppAccent,
                        clockDialSelectedContentColor = Color(0xFF05201A),
                        clockDialUnselectedContentColor = AppInk
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = String.format(Locale.US, "%02d:%02d", timePickerState.hour, timePickerState.minute)
                        viewModel.setAutoBackupTime(formatted)
                        showTimePicker = false
                    }
                ) {
                    Text("حفظ", color = AppAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("إلغاء", color = AppMuted)
                }
            }
        )
    }
}

private fun destLabelAr(d: String): String {
    return when (d) {
        "drive" -> "Google Drive"
        "both" -> "مجلد + Drive"
        else -> "مجلد محلي"
    }
}

private fun formatDriveSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SavedItemRow(included: Boolean, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (included) AppAccent.copy(alpha = 0.12f) else AppDanger.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (included) "✓" else "✗",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (included) AppAccent else AppDanger
            )
        }
        Text(
            text = text,
            fontSize = 11.5.sp,
            color = if (included) AppInk else AppMuted
        )
    }
}

@Composable
fun PermStatusRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppInk,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, fontSize = 10.5.sp, color = AppMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF05201A),
                checkedTrackColor = AppAccent,
                uncheckedThumbColor = AppMuted,
                uncheckedTrackColor = AppSurface3
            )
        )
    }
}
