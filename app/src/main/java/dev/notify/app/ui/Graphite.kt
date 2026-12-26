package dev.notify.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ru = Locale.forLanguageTag("ru")
fun pretty(day: Long, pattern: String = "d MMMM yyyy") =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(pattern, ru)).replaceFirstChar { it.uppercase() }

enum class Mark(val path: String) {
    Today("M8 3H6Q3 3 3 6V18Q3 21 6 21H18Q21 21 21 18V6Q21 3 18 3H8 M7.5 12L10.5 15L16.5 9"),
    Goals("M20.5 9A9 9 0 1 1 15 3.5 M16 12A4 4 0 1 1 12 8 M12 12L20 4 M17 7V4L20 1V4H23L20 7Z"),
    Month("M6 5H18Q21 5 21 8V18Q21 21 18 21H6Q3 21 3 18V8Q3 5 6 5 M8 3V7 M16 3V7 M3 10H21 M8 15H9 M14 15H15"),
    Stats("M4 20V13 M12 20V4 M20 20V9"),
    Settings("M3 6H6 M10 6H21 M3 12H14 M18 12H21 M3 18H6 M10 18H21 M6 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M14 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M6 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"),
    Add("M5 12H19 M12 5V19"), Next("M9 5L16 12L9 19"), Prev("M15 5L8 12L15 19"),
    Down("M6 9L12 15L18 9"), Up("M6 15L12 9L18 15"), Check("M4 12L10 18L20 6"),
    Clock("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M12 7V12L15 14")
}

@Composable
fun Symbol(mark: Mark, label: String? = null, size: Int = 24, tint: Color = LocalContentColor.current) {
    val path = remember(mark) { PathParser().parsePathString(mark.path).toPath() }
    Canvas(Modifier.size(size.dp).semantics { if (label != null) contentDescription = label }) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(if (mark == Mark.Stats) 3f else 1.8f,
                cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Graphite(night: Boolean, accent: Color, content: @Composable () -> Unit) {
    @Composable fun tone(light: Long, dark: Long) =
        animateColorAsState(Color(if (night) dark else light), tween(200)).value
    val primary by animateColorAsState(accent, tween(200))
    val bg = tone(0xFFF5F6F7, 0xFF121416)
    val paper = tone(0xFFFFFFFF, 0xFF1C1F22)
    val ink = tone(0xFF191C20, 0xFFECEEF0)
    val soft = tone(0xFF626971, 0xFFA1A8B0)
    val edge = tone(0xFFE3E6E9, 0xFF303438)
    val scheme = if (night) darkColorScheme() else lightColorScheme()
    val wash = primary.copy(alpha = .14f).compositeOver(paper)
    val type = Typography()
    MaterialTheme(
        colorScheme = scheme.copy(primary = primary, onPrimary = tone(0xFFFFFFFF, 0xFF121416),
            onPrimaryContainer = primary, primaryContainer = wash, secondary = primary,
            secondaryContainer = wash, onSecondaryContainer = primary, surfaceTint = Color.Transparent,
            background = bg, surface = paper, onBackground = ink, onSurface = ink,
            onSurfaceVariant = soft, outline = soft, outlineVariant = edge, surfaceVariant = edge,
            surfaceContainer = paper, surfaceContainerHigh = paper, surfaceContainerHighest = edge,
            surfaceContainerLow = paper),
        typography = type.copy(headlineMedium = type.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = type.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
            bodyLarge = type.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = type.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp)),
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp)),
        content = content)
}

@Composable
fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Progress(value: Float) {
    val amount by animateFloatAsState(value.coerceIn(0f, 1f), tween(250))
    val palette = MaterialTheme.colorScheme
    LinearProgressIndicator(progress = { amount }, modifier = Modifier.fillMaxWidth().height(6.dp),
        trackColor = palette.outlineVariant, gapSize = 0.dp, drawStopIndicator = {})
}

@Composable
fun EmptyPage(title: String, subtitle: String, action: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(132.dp, 108.dp)) {
            scale(size.width / 132, pivot = Offset.Zero) {
                val line = Stroke(2f, cap = StrokeCap.Round)
                rotate(-10f, Offset(62f, 54f)) {
                    drawRoundRect(c.outlineVariant, Offset(28f, 14f), Size(72f, 84f), CornerRadius(12f))
                }
                drawRoundRect(c.surface, Offset(33f, 9f), Size(72f, 84f), CornerRadius(12f))
                drawRoundRect(c.primary.copy(.35f), Offset(33f, 9f), Size(72f, 84f), CornerRadius(12f), style = line)
                for (x in listOf(50f, 69f, 88f)) drawLine(c.primary, Offset(x, 5f), Offset(x, 16f), 3f, StrokeCap.Round)
                for (y in listOf(32f, 50f, 68f)) {
                    drawRoundRect(c.onSurfaceVariant, Offset(46f,y),Size(9f,9f),CornerRadius(2f),style=line)
                    drawLine(c.outlineVariant, Offset(64f,y+4f),Offset(90f,y+4f),3f, StrokeCap.Round)
                }
                drawCircle(c.primary, 20f, Offset(99f, 80f))
                drawLine(c.onPrimary, Offset(90f,80f),Offset(97f,87f),3f,StrokeCap.Round)
                drawLine(c.onPrimary, Offset(97f,87f),Offset(109f,73f),3f,StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Hint(subtitle)
        Spacer(Modifier.height(24.dp))
        Button(onClick = action, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) {
            Symbol(Mark.Add, size = 20)
            Spacer(Modifier.width(8.dp))
            Text("Новая цель")
        }
    }
}
