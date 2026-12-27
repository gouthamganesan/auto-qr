package dev.goutham.autoqr

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Colour above for what it is, plain below for what you do. The colour stays the same in dark mode. */
@Composable
fun Split(panel: Modifier = Modifier.background(AutoYellow), bar: Color = AutoYellow, top: @Composable BoxScope.() -> Unit, bottom: @Composable ColumnScope.() -> Unit) {
    StatusBarOver(bar)
    Column(Modifier.fillMaxSize().then(panel)) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding(), Alignment.Center, content = top)
        Surface(shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), content = bottom)
        }
    }
}

/** The app icon's teal glow, for the yellow auto to stand out against. */
val TealGlow = Modifier.drawBehind {
    drawRect(Brush.radialGradient(listOf(Teal, DeepTeal), Offset(size.width / 2, size.height * 0.32f), size.height * 0.62f))
}

@Composable
fun StatusBarOver(color: Color) {
    val view = LocalView.current
    SideEffect {
        (view.context as? ComponentActivity)?.let { WindowCompat.getInsetsController(it.window, view).isAppearanceLightStatusBars = color.luminance() > 0.4f }
    }
}

private val ButtonShape = RoundedCornerShape(14.dp)

@Composable
fun BigButton(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = ButtonShape) {
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }

@Composable
fun SecondButton(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    FilledTonalButton(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = ButtonShape) {
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }

@Composable
fun QuietButton(label: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }

@Composable
fun Warning(text: String) =
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
    }

/** The code itself, with its quiet zone, snapped to whole pixels. Always black on white. */
@Composable
fun QrImage(qr: UpiQr, modifier: Modifier = Modifier) {
    val grid = remember(qr.payload) { QrCodec.encode(qr.payload) }
    val description = stringResource(R.string.describe_code, qr.name.ifEmpty { qr.id })
    Canvas(modifier.aspectRatio(1f).background(Color.White).semantics { contentDescription = description }) {
        val cell = (size.minDimension / (grid.size + 8)).toInt().coerceAtLeast(1).toFloat()
        val x0 = ((size.width - cell * grid.size) / 2).toInt()
        val y0 = ((size.height - cell * grid.size) / 2).toInt()
        for (y in 0 until grid.size) for (x in 0 until grid.size) if (grid[x, y]) drawRect(Color.Black, Offset(x0 + x * cell, y0 + y * cell), Size(cell, cell))
    }
}
