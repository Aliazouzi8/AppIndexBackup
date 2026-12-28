package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainViewModel
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(viewModel: MainViewModel) {
    val showPreview by viewModel.showPreviewSheet.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val clipboardManager = LocalClipboardManager.current

    if (showPreview) {
        val exportApps = remember(apps, showPreview) { viewModel.getExportCandidates() }
        val previewJson = remember(exportApps) { viewModel.buildPreviewJson(exportApps) }
        val byteLen = remember(previewJson) { previewJson.toByteArray(Charsets.UTF_8).size }
        val sizeStr = remember(byteLen) {
            if (byteLen < 1024) "$byteLen بايت" else String.format(Locale.US, "%.1f KB", byteLen / 1024.0)
        }

        ModalBottomSheet(
            onDismissRequest = { viewModel.setShowPreviewSheet(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF12211F),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                    Text(text = "معاينة محتوى النسخة", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setShowPreviewSheet(false) }) {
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

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(styledNumberText("${exportApps.size} تطبيق"), fontSize = 11.sp, color = AppMuted)
                    Text(styledNumberText("~$sizeStr (بدون APK)"), fontSize = 11.sp, color = AppMuted)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AppSurface,
                    border = BorderStroke(1.dp, AppLine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                text = previewJson,
                                fontSize = 11.sp,
                                color = AppInk,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(previewJson))
                        viewModel.showToast("تم نسخ محتوى JSON")
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("نسخ JSON", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
