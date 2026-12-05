package com.startinsnow.healthtracker.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.startinsnow.healthtracker.data.db.RecordType

/** 品牌色：深海藍、臨床青綠、血滴紅（柔和醫療級色系，參考 Material 3 表面層級）。 */
val BrandBlue = Color(0xFF0A4A63)
val BrandTeal = Color(0xFF0E7C8F)
val BrandAqua = Color(0xFF1598A3)
val BrandRed = Color(0xFFD63846)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B7C), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFF5), onPrimaryContainer = Color(0xFF002026),
    secondary = Color(0xFF47606A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAF0), onSecondaryContainer = Color(0xFF0E252D),
    tertiary = Color(0xFF2B59C3), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDBE4FF), onTertiaryContainer = Color(0xFF081D54),
    background = Color(0xFFF3F7F9), onBackground = Color(0xFF141D22),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF141D22),
    surfaceVariant = Color(0xFFE4EDF1), onSurfaceVariant = Color(0xFF45555E),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFF70828B), outlineVariant = Color(0xFFDCE6EC),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF64D6E8), onPrimary = Color(0xFF003640),
    primaryContainer = Color(0xFF0A4E5B), onPrimaryContainer = Color(0xFFCDEFF5),
    secondary = Color(0xFFB3CBD5), onSecondary = Color(0xFF1D333C),
    secondaryContainer = Color(0xFF314A54), onSecondaryContainer = Color(0xFFDBEAF0),
    tertiary = Color(0xFFA9C2FF), onTertiary = Color(0xFF0E2C74),
    tertiaryContainer = Color(0xFF1F4296), onTertiaryContainer = Color(0xFFDBE4FF),
    background = Color(0xFF0D1418), onBackground = Color(0xFFE1EAEF),
    surface = Color(0xFF152027), onSurface = Color(0xFFE1EAEF),
    surfaceVariant = Color(0xFF202F38), onSurfaceVariant = Color(0xFFB5C7D0),
    surfaceContainerHighest = Color(0xFF1A2730),
    outline = Color(0xFF81949E), outlineVariant = Color(0xFF283842),
    error = Color(0xFFFFB4AB),
)

private val AppTypography = Typography().let {
    it.copy(
        displayLarge = it.displayLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        displayMedium = it.displayMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        headlineMedium = it.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        titleSmall = it.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = it.labelLarge.copy(fontWeight = FontWeight.Medium),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun HealthTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/** 統一的卡片：柔和表面、細邊框、圓角 20dp，有 onClick 就可點。 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = containerColor)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val shape = MaterialTheme.shapes.medium
    if (onClick == null) {
        Card(modifier, shape = shape, colors = colors, border = border, elevation = elevation, content = content)
    } else {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, border = border, elevation = elevation, content = content)
    }
}

/** 帶柔和底色的類型圖示徽章。 */
@Composable
fun MetricIconBadge(type: RecordType, size: Dp = 40.dp, iconSize: Dp = 20.dp) {
    val accent = recordAccent(type)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(recordIcon(type), contentDescription = type.label, tint = accent, modifier = Modifier.size(iconSize))
    }
}

/** 柔和圓角狀態標籤（用於判定、情境或數量徽章）。 */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.12f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** 各類型的代表色與圖示（只用來幫助掃讀，不代表數值好壞）。 */
@Composable
fun recordAccent(type: RecordType): Color = when (type) {
    RecordType.WEIGHT -> MaterialTheme.colorScheme.primary
    RecordType.BODY_FAT -> MaterialTheme.colorScheme.tertiary
    RecordType.BLOOD_GLUCOSE -> if (isSystemInDarkTheme()) Color(0xFFFF8A8A) else BrandRed
    RecordType.BLOOD_PRESSURE -> if (isSystemInDarkTheme()) Color(0xFFD0A8FF) else Color(0xFF7B42BC)
}

fun recordIcon(type: RecordType): ImageVector = when (type) {
    RecordType.WEIGHT -> Icons.Filled.MonitorWeight
    RecordType.BODY_FAT -> Icons.Filled.Percent
    RecordType.BLOOD_GLUCOSE -> Icons.Filled.WaterDrop
    RecordType.BLOOD_PRESSURE -> Icons.Filled.Favorite
}
