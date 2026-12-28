package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.AppAccent
import com.example.ui.theme.AppLine
import com.example.ui.theme.AppSurface
import com.example.ui.theme.AppSurface2
import com.example.ui.theme.AppSurface3
import java.io.File
import kotlin.math.abs

@Composable
fun AppIconBadge(
    packageName: String,
    fallbackSymbol: String,
    tone: String,
    iconPath: String? = null,
    boxSize: Dp = 46.dp,
    cornerRadius: Dp = 15.dp,
    iconPaddingSize: Dp = 36.dp,
    fontSize: TextUnit = 18.sp
) {
    val context = LocalContext.current
    val appIconModel = remember(packageName, iconPath) {
        val pmDrawable = try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (_: Exception) {
            null
        }
        pmDrawable ?: iconPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val iconBg = when (tone) {
        "blue" -> Brush.linearGradient(listOf(Color(0xFF24406E), Color(0xFF1A2C4F)))
        "orange" -> Brush.linearGradient(listOf(Color(0xFF5A3F1C), Color(0xFF3A2810)))
        else -> Brush.linearGradient(listOf(Color(0xFF1C4D43), Color(0xFF12332B)))
    }
    val iconBorder = when (tone) {
        "blue" -> Color(0x2E9DB8FF)
        "orange" -> Color(0x2EF3C27A)
        else -> AppAccent.copy(alpha = 0.16f)
    }
    val symbolColor = when (tone) {
        "blue" -> Color(0xFF9DB8FF)
        "orange" -> Color(0xFFF3C27A)
        else -> AppAccent
    }

    Box(
        modifier = Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(cornerRadius))
            .background(iconBg)
            .border(1.dp, iconBorder, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (appIconModel != null) {
            AsyncImage(
                model = appIconModel,
                contentDescription = packageName,
                modifier = Modifier
                    .size(iconPaddingSize)
                    .clip(RoundedCornerShape((cornerRadius.value * 0.68f).dp))
            )
        } else {
            Text(
                text = fallbackSymbol.ifEmpty { "▦" },
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = symbolColor,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun ShimmerSkeletonRow() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(AppSurface2, AppSurface3, AppSurface2),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift, 0f)
    )

    Surface(
        shape = RoundedCornerShape(19.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(shimmerBrush)
            )
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerBrush)
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(shimmerBrush)
                )
            }
        }
    }
}

fun formatRelativeTimeAr(
    timestampMs: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    val diffMs = timestampMs - nowMs
    val absMin = abs(diffMs) / 60_000L
    if (absMin < 1L) return "الآن"
    val isFuture = diffMs > 0
    return when {
        absMin < 60L -> if (isFuture) "بعد $absMin دقيقة" else "منذ $absMin دقيقة"
        absMin < 24L * 60L -> {
            val h = absMin / 60L
            if (isFuture) "بعد $h ساعة" else "منذ $h ساعة"
        }
        else -> {
            val d = absMin / (24L * 60L)
            if (isFuture) "بعد $d يوم" else "منذ $d يوم"
        }
    }
}
