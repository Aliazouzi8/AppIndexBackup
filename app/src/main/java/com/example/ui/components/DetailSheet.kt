package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainViewModel
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(viewModel: MainViewModel) {
    val selectedPkg by viewModel.selectedAppPkg.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val app = apps.find { it.packageName == selectedPkg }
    val clipboardManager: ClipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    if (app != null) {
        val detected = remember(app.packageName) { viewModel.detectSource(app.packageName) }
        val canAutoDetect = detected.url != null
        val permissions = remember(app.packageName, app.installed) {
            if (app.installed) viewModel.getAppPermissions(app.packageName) else emptyList()
        }
        var showAllPerms by remember(app.packageName) { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { viewModel.setSelectedAppPkg(null) },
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
                    Text(text = "تفاصيل التطبيق", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setSelectedAppPkg(null) }) {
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

                AppIconBadge(
                    packageName = app.packageName,
                    fallbackSymbol = app.icon,
                    tone = app.tone,
                    iconPath = app.iconPath,
                    boxSize = 64.dp,
                    cornerRadius = 20.dp,
                    iconPaddingSize = 50.dp,
                    fontSize = 26.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(text = app.name, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = app.packageName,
                    fontSize = 11.sp,
                    color = AppMuted,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = "الإصدار", fontSize = 10.sp, color = AppMuted)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = styledNumberText(app.version),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppInk
                            )
                        }
                    }
                    DetailCell(
                        "النوع",
                        if (app.kind == "system") "تطبيق نظام" else "تطبيق مستخدم",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val statusText = when {
                        app.saved && !app.installed -> "محفوظ · غير مثبت"
                        app.saved -> "محفوظ"
                        !app.installed -> "مؤرشف · غير مثبت"
                        else -> "مثبت"
                    }
                    DetailCell("الحالة", statusText, modifier = Modifier.weight(1f))

                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = "المصدر", fontSize = 10.sp, color = AppMuted)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = app.source.ifBlank { "غير معروف" },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (app.sourceAuto) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = AppAccent.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f))
                                    ) {
                                        Text(
                                            text = "تلقائي",
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AppAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Link Box (handles active URL, auto-detectable empty URL, and system app empty URL)
                if (app.downloadUrl != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("رابط التحميل", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9BB0AB))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (app.sourceAuto) AppAccent.copy(alpha = 0.12f) else Color(0x22E8B86A)
                                ) {
                                    Text(
                                        text = if (app.sourceAuto) "مكتشف تلقائيًا" else "مُضاف يدويًا",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (app.sourceAuto) AppAccent else AppGold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = app.downloadUrl!!,
                                fontSize = 11.sp,
                                color = AppInk,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AppSurface2, RoundedCornerShape(10.dp))
                                    .border(1.dp, AppLine, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(app.downloadUrl!!))
                                        viewModel.showToast("تم نسخ الرابط")
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("نسخ", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(app.downloadUrl))
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            viewModel.showToast("تعذر فتح الرابط")
                                        }
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("فتح", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setLinkEditPkg(app.packageName) },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppMuted,
                                        containerColor = Color.Transparent
                                    ),
                                    border = BorderStroke(1.dp, AppLine),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("تعديل", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else if (!canAutoDetect) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("رابط التحميل", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9BB0AB))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "هذا التطبيق من نوع النظام ولا يحتوي عادةً على رابط متجر.",
                                fontSize = 11.5.sp,
                                color = AppMuted
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { viewModel.setLinkEditPkg(app.packageName) },
                                shape = RoundedCornerShape(11.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = AppAccent,
                                    containerColor = AppAccent.copy(alpha = 0.12f)
                                ),
                                border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("إضافة يدويًا", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("رابط التحميل", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF9BB0AB))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("لم يُحفظ رابط بعد.", fontSize = 11.5.sp, color = AppMuted)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.autoDetectAppUrl(app.packageName) },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppAccent,
                                        containerColor = AppAccent.copy(alpha = 0.12f)
                                    ),
                                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("اكتشاف تلقائي", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setLinkEditPkg(app.packageName) },
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = AppMuted,
                                        containerColor = Color.Transparent
                                    ),
                                    border = BorderStroke(1.dp, AppLine),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("إضافة يدويًا", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Real Android Permissions Panel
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
                            Text(styledNumberText("الصلاحيات (${permissions.size})"), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                            if (permissions.size > 4) {
                                TextButton(onClick = { showAllPerms = !showAllPerms }) {
                                    Text(
                                        text = if (showAllPerms) "أقل" else "عرض الكل",
                                        fontSize = 11.sp,
                                        color = AppAccent
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        if (!app.installed) {
                            Text(
                                "التطبيق غير مثبت حاليًا على الجهاز — الصلاحيات غير متاحة.",
                                fontSize = 12.sp,
                                color = AppMuted
                            )
                        } else if (permissions.isEmpty()) {
                            Text(
                                "لا يطلب هذا التطبيق أي صلاحيات مسجلة في النظام.",
                                fontSize = 12.sp,
                                color = AppMuted
                            )
                        } else {
                            val displayed = if (showAllPerms) permissions else permissions.take(4)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                displayed.forEach { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(AppSurface2, RoundedCornerShape(10.dp))
                                            .border(1.dp, AppLine, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = p.shortName,
                                            fontSize = 10.5.sp,
                                            color = AppInk,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (p.granted) AppAccent.copy(alpha = 0.12f) else Color(0x22E8B86A)
                                        ) {
                                            Text(
                                                text = if (p.granted) "ممنوحة" else "غير ممنوحة",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (p.granted) AppAccent else AppGold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = {
                                if (!app.installed) {
                                    viewModel.showToast("التطبيق غير مثبت على هذا الجهاز")
                                } else {
                                    try {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", app.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        viewModel.showToast("تعذر فتح إعدادات التطبيق")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = AppAccent,
                                containerColor = AppAccent.copy(alpha = 0.12f)
                            ),
                            border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("إدارة الصلاحيات", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        viewModel.toggleAppSaved(app.packageName)
                        viewModel.setSelectedAppPkg(null)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        if (app.saved) "إزالة من المحفوظة" else "حفظ في الفهرس",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        viewModel.setSelectedAppPkg(null)
                        viewModel.setEditingAppPkg(app.packageName)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppMuted,
                        containerColor = Color.Transparent
                    ),
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("تعديل التطبيق", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun DetailCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, fontSize = 10.sp, color = AppMuted)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
        }
    }
}
