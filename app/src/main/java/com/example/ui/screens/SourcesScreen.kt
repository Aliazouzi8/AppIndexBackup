package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.MainViewModel
import com.example.ui.theme.*

@Composable
fun SourcesScreen(viewModel: MainViewModel) {
    val customSources by viewModel.customSources.collectAsState()
    var showRules by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 110.dp)
    ) {
        Text(
            text = "مصادر التطبيقات",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AppInk
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "اربط تطبيقاتك بالمتجر أو المستودع الذي حصلت عليه منه.",
            fontSize = 12.sp,
            color = AppMuted,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Sources List Panel
        Surface(
            shape = RoundedCornerShape(19.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SourceRowItem("G", "Google Play", "متجر تطبيقات · play.google.com", onDelete = null)
                    HorizontalDivider(color = AppLine)
                    SourceRowItem("F", "F-Droid", "مستودع مفتوح المصدر · f-droid.org", onDelete = null)
                    customSources.forEach { src ->
                        HorizontalDivider(color = AppLine)
                        SourceRowItem(
                            iconLetter = src.name.take(1).uppercase().ifEmpty { "S" },
                            title = src.name,
                            subtitle = "${src.type} · ${src.url}",
                            onDelete = { viewModel.deleteCustomSource(src.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { viewModel.setShowSourceSheet(true) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        text = "＋ إضافة مصدر تطبيق",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF05201A)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Auto Detection Panel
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
                        painter = painterResource(id = R.drawable.ic_search),
                        contentDescription = null,
                        tint = AppAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "الكشف التلقائي عن المصادر والروابط",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppInk
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = buildAnnotatedString {
                        append("يحلل التطبيق ")
                        withStyle(SpanStyle(color = AppInk, fontWeight = FontWeight.Bold)) {
                            append("معرّف الحزمة")
                        }
                        append(" لتحديد المصدر المحتمل وتوليد رابط التحميل المناسب تلقائيًا.")
                    },
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = { viewModel.scanAllSources() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_bolt),
                        contentDescription = null,
                        tint = AppAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("اكتشاف تلقائي لجميع التطبيقات", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showRules = !showRules },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AppAccent,
                        containerColor = AppAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        if (showRules) "إخفاء قواعد الكشف" else "إظهار قواعد الكشف",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (showRules) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AppSurface2, RoundedCornerShape(12.dp))
                            .border(1.dp, AppLine, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        viewModel.detectionRules.forEachIndexed { idx, rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AppSurface,
                                    border = BorderStroke(1.dp, AppLine)
                                ) {
                                    Text(
                                        text = rule.pattern.pattern,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        fontSize = 10.sp,
                                        color = AppAccent,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = rule.source,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppInk
                                )
                            }
                            Text(
                                text = rule.note,
                                fontSize = 10.sp,
                                color = AppMuted
                            )
                            if (idx < viewModel.detectionRules.lastIndex) {
                                HorizontalDivider(color = AppLine)
                            }
                        }
                    }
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
                Text(text = "ملاحظة", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "إضافة المصدر هنا للتوثيق والربط فقط. لا يوجد تنزيل أو تثبيت تلقائي.",
                    fontSize = 12.sp,
                    color = AppMuted,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
fun SourceRowItem(
    iconLetter: String,
    title: String,
    subtitle: String,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1C4D43), Color(0xFF12332B))))
                    .border(1.dp, AppAccent.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = iconLetter,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppAccent
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = AppInk)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AppAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, AppAccent.copy(alpha = 0.15f))
            ) {
                Text(
                    text = "مفعّل",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppAccent
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "حذف المصدر",
                        tint = AppDanger,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
