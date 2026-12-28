package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainViewModel
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkSheet(viewModel: MainViewModel) {
    val linkPkg by viewModel.linkEditPkg.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val app = apps.find { it.packageName == linkPkg }

    if (app != null) {
        val detected = remember(app.packageName) { viewModel.detectSource(app.packageName) }
        var urlInput by remember(app) { mutableStateOf(app.downloadUrl ?: detected.url ?: "") }
        var sourceInput by remember(app) { mutableStateOf(app.source.ifBlank { detected.source }) }

        ModalBottomSheet(
            onDismissRequest = { viewModel.setLinkEditPkg(null) },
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
                    Text(text = "رابط التحميل", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setLinkEditPkg(null) }) {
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

                OutlinedTextField(
                    value = app.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("التطبيق") },
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledBorderColor = AppLine,
                        disabledTextColor = AppMuted,
                        disabledLabelColor = AppMuted
                    ),
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("الرابط") },
                    placeholder = { Text("https://example.com/app") },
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
                Text(
                    text = if (detected.url != null) "مقترح تلقائيًا: ${detected.source} — ${detected.note}" else "لا يوجد اقتراح تلقائي",
                    fontSize = 10.5.sp,
                    color = AppMuted
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = sourceInput,
                    onValueChange = { sourceInput = it },
                    label = { Text("المصدر") },
                    placeholder = { Text("مثال: Google Play") },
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

                Spacer(modifier = Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val trimmedUrl = urlInput.trim()
                            if (trimmedUrl.isBlank()) {
                                viewModel.showToast("أدخل الرابط أولًا")
                                return@Button
                            }
                            if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
                                !trimmedUrl.startsWith("https://", ignoreCase = true)
                            ) {
                                viewModel.showToast("الرابط يجب أن يبدأ بـ http:// أو https://")
                                return@Button
                            }
                            viewModel.updateAppDownloadUrl(app.packageName, trimmedUrl, sourceInput.trim())
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                        modifier = Modifier.weight(2f).height(48.dp)
                    ) {
                        Text("حفظ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF05201A))
                    }

                    OutlinedButton(
                        onClick = { viewModel.clearAppDownloadUrl(app.packageName) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppDanger, containerColor = Color(0x14FF7A7A)),
                        border = BorderStroke(1.dp, Color(0x33FF7A7A)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("مسح", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
