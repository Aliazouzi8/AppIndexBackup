package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.MainViewModel
import com.example.ui.theme.*

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val prefs by viewModel.prefs.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 110.dp)
    ) {
        Text(
            text = "الإعدادات",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AppInk
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "تحكم في طريقة عرض الفهرس والمزامنة وتفضيلات التصدير والاستيراد.",
            fontSize = 12.sp,
            color = AppMuted,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "عرض تطبيقات النظام",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppInk,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = "تُخفى تطبيقات النظام افتراضيًا، مع الاحتفاظ بسجلاتها.",
                        fontSize = 12.sp,
                        color = AppMuted,
                        lineHeight = 18.sp
                    )
                }
                Switch(
                    checked = prefs.showSystem,
                    onCheckedChange = { viewModel.toggleShowSystem() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF05201A),
                        checkedTrackColor = AppAccent,
                        uncheckedThumbColor = AppMuted,
                        uncheckedTrackColor = AppSurface3
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Persistent System App Preferences across sync cycles
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "تفضيلات النظام في النقل",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk
                )
                Text(
                    text = "تُحفظ هذه الخيارات دائمًا وتبقى ثابتة بعد كل دورة مزامنة تلقائية أو يدوية.",
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 18.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("تصدير تطبيقات النظام", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppInk)
                        Text(
                            "تضمين تطبيقات النظام في النسخ والتصدير",
                            fontSize = 11.sp,
                            color = AppMuted
                        )
                    }
                    Switch(
                        checked = prefs.exportIncludeSystem,
                        onCheckedChange = { viewModel.toggleExportIncludeSystem() },
                        modifier = Modifier.testTag("settings_export_system_switch"),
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
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("استيراد تطبيقات النظام", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppInk)
                        Text(
                            "قبول تطبيقات النظام عند استيراد ملف .lcapps",
                            fontSize = 11.sp,
                            color = AppMuted
                        )
                    }
                    Switch(
                        checked = prefs.importIncludeSystem,
                        onCheckedChange = { viewModel.toggleImportIncludeSystem() },
                        modifier = Modifier.testTag("settings_import_system_switch"),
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

        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "مزامنة تطبيقات الجهاز",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Text(
                    text = "فحص التغييرات التفاضلية لاكتشاف التطبيقات المثبتة أو المحدثة أو المحذوفة دون مسح السجلات أو تغيير تفضيلاتك.",
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { viewModel.refreshDeviceIndex(silent = false) },
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_refresh),
                        contentDescription = null,
                        tint = AppAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSyncing) "جاري الفحص..." else "مزامنة الفهرس الآن",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "حول التطبيق",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppInk,
                    modifier = Modifier.padding(bottom = 7.dp)
                )
                Text(
                    text = styledNumberText("AppIndexBackup · تطبيق أندرويد أصلي\nيحفظ بيانات التطبيقات وأيقوناتها في قاعدة بيانات Room وأرشيفات .lcapps دون نسخ ملفات APK."),
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 20.sp
                )
            }
        }
    }
}
