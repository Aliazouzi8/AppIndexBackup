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

private val EDIT_PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAppSheet(viewModel: MainViewModel) {
    val editingPkg by viewModel.editingAppPkg.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val app = apps.find { it.packageName == editingPkg }

    var name by remember(app) { mutableStateOf(app?.name ?: "") }
    var pkg by remember(app) { mutableStateOf(app?.packageName ?: "") }
    var version by remember(app) { mutableStateOf(app?.version ?: "1.0.0") }
    var kind by remember(app) { mutableStateOf(app?.kind ?: "user") }
    var icon by remember(app) { mutableStateOf(app?.icon ?: "▦") }
    var tone by remember(app) { mutableStateOf(app?.tone ?: "") }
    var showDeleteConfirm by remember(app) { mutableStateOf(false) }

    if (app != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setEditingAppPkg(null) },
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
                    Text(text = "تعديل التطبيق", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setEditingAppPkg(null) }) {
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
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم التطبيق") },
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

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("معرّف الحزمة") },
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

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = version,
                        onValueChange = { version = it },
                        label = { Text("الإصدار") },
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
                            Text(if (kind == "system") "نظام" else "مستخدم")
                        }
                        DropdownMenu(
                            expanded = kindExpanded,
                            onDismissRequest = { kindExpanded = false },
                            containerColor = AppSurface2
                        ) {
                            DropdownMenuItem(text = { Text("مستخدم", color = AppInk) }, onClick = { kind = "user"; kindExpanded = false })
                            DropdownMenuItem(text = { Text("نظام", color = AppInk) }, onClick = { kind = "system"; kindExpanded = false })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = icon,
                        onValueChange = { if (it.length <= 4) icon = it },
                        label = { Text("الأيقونة (رمز)") },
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

                    var toneExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { toneExpanded = true },
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                            border = BorderStroke(1.dp, AppLine),
                            modifier = Modifier.fillMaxWidth().height(56.dp)
                        ) {
                            Text(
                                when (tone) {
                                    "blue" -> "أزرق"
                                    "orange" -> "برتقالي"
                                    else -> "أخضر"
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = toneExpanded,
                            onDismissRequest = { toneExpanded = false },
                            containerColor = AppSurface2
                        ) {
                            DropdownMenuItem(text = { Text("أخضر", color = AppInk) }, onClick = { tone = ""; toneExpanded = false })
                            DropdownMenuItem(text = { Text("أزرق", color = AppInk) }, onClick = { tone = "blue"; toneExpanded = false })
                            DropdownMenuItem(text = { Text("برتقالي", color = AppInk) }, onClick = { tone = "orange"; toneExpanded = false })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val trimmedPkg = pkg.trim()
                        if (trimmedName.isBlank()) {
                            viewModel.showToast("أدخل اسم التطبيق")
                            return@Button
                        }
                        if (trimmedPkg.isBlank() || !EDIT_PKG_REGEX.matches(trimmedPkg)) {
                            viewModel.showToast("معرّف الحزمة غير صالح")
                            return@Button
                        }
                        viewModel.updateApp(
                            oldPkg = app.packageName,
                            newPkg = trimmedPkg,
                            name = trimmedName,
                            version = version.trim().ifBlank { "1.0.0" },
                            kind = kind,
                            icon = icon.trim(),
                            tone = tone
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("حفظ التغييرات", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF05201A))
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AppDanger, containerColor = Color(0x14FF7A7A)),
                    border = BorderStroke(1.dp, Color(0x33FF7A7A)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("حذف التطبيق", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDeleteConfirm && app != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = AppSurface,
            title = { Text("تأكيد الحذف", color = AppInk, fontWeight = FontWeight.Bold) },
            text = { Text("حذف هذا التطبيق من الفهرس؟", color = AppMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteApp(app.packageName)
                    }
                ) {
                    Text("حذف", color = AppDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء", color = AppMuted)
                }
            }
        )
    }
}
