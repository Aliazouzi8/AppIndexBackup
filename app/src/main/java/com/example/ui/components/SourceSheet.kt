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
fun SourceSheet(viewModel: MainViewModel) {
    val showSourceSheet by viewModel.showSourceSheet.collectAsState()

    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var typeInput by remember { mutableStateOf("متجر تطبيقات") }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setShowSourceSheet(false) },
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
                    Text(text = "إضافة مصدر", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AppInk)
                    IconButton(onClick = { viewModel.setShowSourceSheet(false) }) {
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
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("اسم المتجر أو المستودع") },
                    placeholder = { Text("مثال: Aurora Store") },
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
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("الرابط") },
                    placeholder = { Text("https://example.com") },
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

                Text("نوع المصدر", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = AppMuted)
                Spacer(modifier = Modifier.height(6.dp))
                var typeExpanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(
                        onClick = { typeExpanded = true },
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppInk, containerColor = AppSurface),
                        border = BorderStroke(1.dp, AppLine),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text(typeInput, modifier = Modifier.weight(1f))
                    }
                    DropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false },
                        containerColor = AppSurface2
                    ) {
                        DropdownMenuItem(
                            text = { Text("متجر تطبيقات", color = AppInk) },
                            onClick = { typeInput = "متجر تطبيقات"; typeExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("مستودع مفتوح المصدر", color = AppInk) },
                            onClick = { typeInput = "مستودع مفتوح المصدر"; typeExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("مصدر خاص", color = AppInk) },
                            onClick = { typeInput = "مصدر خاص"; typeExpanded = false }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        if (nameInput.isBlank() || urlInput.isBlank()) {
                            viewModel.showToast("أدخل الاسم والرابط أولًا")
                            return@Button
                        }
                        viewModel.addCustomSource(nameInput.trim(), urlInput.trim(), typeInput)
                        nameInput = ""
                        urlInput = ""
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("حفظ المصدر", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF05201A))
                }
            }
        }
    }
}
