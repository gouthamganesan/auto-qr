package dev.goutham.autoqr

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.print.PrintHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model by viewModels<QrViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        setContent { AutoQrTheme { App(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        // Only pictures handed over by another app, never a file path that could point back into this one.
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?.takeIf { it.scheme == "content" && it.authority != "$packageName.files" }?.let(model::read)
    }
}

@Composable
private fun App(model: QrViewModel) {
    val snacks = remember { SnackbarHostState() }
    LaunchedEffect(model.message) { model.message?.let { snacks.showSnackbar(it); model.message = null } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::read) }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Scaffold(snackbarHost = { SnackbarHost(snacks) }, containerColor = MaterialTheme.colorScheme.surface, contentWindowInsets = WindowInsets(0)) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            when (val screen = model.screen) {
                Screen.Start -> Start(model, pick)
                is Screen.Confirm -> Confirm(model, screen.qr, pick)
                is Screen.Ready -> Ready(model, screen.qr, snacks)
            }
        }
    }
}

/** Yellow above for what you get, plain below for what you do. */
@Composable
private fun Split(board: Color = MaterialTheme.colorScheme.primaryContainer, top: @Composable BoxScope.() -> Unit, bottom: @Composable ColumnScope.() -> Unit) {
    val view = LocalView.current
    SideEffect {
        (view.context as? ComponentActivity)?.let { WindowCompat.getInsetsController(it.window, view).isAppearanceLightStatusBars = board.luminance() > 0.4f }
    }
    Column(Modifier.fillMaxSize().background(board)) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding(), Alignment.Center, content = top)
        Surface(shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
                content = bottom,
            )
        }
    }
}

@Composable
private fun Start(model: QrViewModel, pick: () -> Unit) {
    if (model.hasSaved) BackHandler { model.cancelChange() }
    // The drawing is ink on auto yellow, so this board stays yellow in dark mode too.
    Split(
        board = AutoYellow,
        top = {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.art_driver), "An auto driver holding up a QR on their phone", Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(20.dp))
                Text("Show your QR in one tap", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge, color = Ink)
                Spacer(Modifier.height(6.dp))
                Text("Put it on your lock screen, or keep it floating over your ride app.", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = Ink)
            }
        },
        bottom = {
            model.problem?.let {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(it, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                }
                Spacer(Modifier.height(20.dp))
            }
            Text("Take a screenshot of your QR in GPay, PhonePe, Paytm or any UPI app. Then choose it here.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            BigButton(if (model.busy) "Reading your QR" else "Choose the picture", !model.busy, pick)
            if (model.hasSaved) QuietButton("Keep the QR I have", onClick = model::cancelChange)
            Spacer(Modifier.height(12.dp))
            Text("Your QR stays on this phone. This app can't use the internet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
    )
}

@Composable
private fun Confirm(model: QrViewModel, qr: UpiQr, pick: () -> Unit) {
    BackHandler { model.cancelChange() }
    Split(
        top = {
            Surface(Modifier.padding(24.dp), shape = RoundedCornerShape(16.dp), color = Color.White) { QrImage(qr, Modifier.padding(4.dp).widthIn(max = 300.dp)) }
        },
        bottom = {
            Text(if (qr.name.isEmpty()) "Is this your UPI ID?" else "Is this you?", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(qr.name.ifEmpty { qr.id }, style = MaterialTheme.typography.headlineMedium)
            if (qr.name.isNotEmpty()) Text(qr.id, style = MaterialTheme.typography.bodyLarge)
            if (qr.fixedAmount != null) {
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                    Text("This QR always asks for ₹${qr.fixedAmount}. For rides, use the plain QR from your app, the one without an amount.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (qr.fixedAmount == null) {
                BigButton("Yes, use this", !model.busy) { model.confirm(qr) }
                QuietButton("No, choose another", onClick = pick)
            } else {
                BigButton("Choose another picture", !model.busy, pick)
                QuietButton("Use it anyway") { model.confirm(qr) }
            }
        },
    )
}

@Composable
private fun Ready(model: QrViewModel, qr: UpiQr, snacks: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val open: (Intent) -> Unit = { try { context.startActivity(it) } catch (_: ActivityNotFoundException) { model.message = "Your phone has no app for that." } }
    Split(
        top = { Phone(model) },
        bottom = {
            Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
                Look.entries.forEach { LookChoice(it, it == model.look, Modifier.weight(1f)) { model.choose(it) } }
            }
            Spacer(Modifier.height(16.dp))
            // Works without the permission too, just without the tap-to-open notification.
            val askThenSet = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.setLockScreen(qr) }
            BigButton("Set as lock screen", !model.busy) {
                if (Build.VERSION.SDK_INT >= 33 && !QrBubble(context).mayNotify) askThenSet.launch(Manifest.permission.POST_NOTIFICATIONS)
                else model.setLockScreen(qr)
            }
            Text("Replaces your lock screen picture and adds a notification that opens your QR.", Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            FloatingSwitch(open, snacks)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                Tool("Save", R.drawable.ic_save, Modifier.weight(1f)) { model.save(qr) }
                Tool("Share", R.drawable.ic_share, Modifier.weight(1f)) { model.share(qr, open) }
                Tool("Print", R.drawable.ic_print, Modifier.weight(1f)) {
                    if (PrintHelper.systemSupportsPrint()) scope.launch {
                        PrintHelper(context).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap("My QR", model.sticker(qr))
                    } else model.message = "This phone can't print. Save the picture and take it to a print shop."
                }
                Tool("Change", R.drawable.ic_qr, Modifier.weight(1f), model::startOver)
            }
        },
    )
}

/** The real wallpaper at phone proportions, with a clock drawn on top to show the two don't collide. */
@Composable
private fun Phone(model: QrViewModel) {
    val (w, h) = model.screenSize
    val shape = RoundedCornerShape(16.dp)
    BoxWithConstraints(
        Modifier.padding(vertical = 14.dp).fillMaxHeight().aspectRatio(w.toFloat() / h, matchHeightConstraintsFirst = true)
            .border(4.dp, MaterialTheme.colorScheme.onPrimaryContainer, shape).padding(3.dp).clip(RoundedCornerShape(13.dp)).background(Color(model.look.background)),
    ) {
        model.preview?.let { Image(it.asImageBitmap(), "Preview of your lock screen", Modifier.fillMaxSize()) }
        val clock = with(androidx.compose.ui.platform.LocalDensity.current) { (maxHeight * 0.105f).toSp() }
        Text(
            "10:10", Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.1f), fontSize = clock, lineHeight = clock,
            style = MaterialTheme.typography.headlineLarge, color = if (model.look == Look.Night) Color(0xFFF2F0E8) else Ink,
        )
    }
}

@Composable
private fun LookChoice(look: Look, picked: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.heightIn(min = 52.dp).clip(shape)
            .background(if (picked) colors.secondaryContainer else colors.surfaceVariant)
            .then(if (picked) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .selectable(picked, role = Role.RadioButton, onClick = onPick).padding(horizontal = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(Color(look.background)).border(1.dp, colors.outline, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(look.label, style = MaterialTheme.typography.labelMedium, color = if (picked) colors.onSecondaryContainer else colors.onSurface)
    }
}

@Composable
private fun FloatingSwitch(open: (Intent) -> Unit, snacks: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bubble = remember { QrBubble(context.applicationContext) }
    val store = remember { QrStore(context.applicationContext) }
    var on by remember { mutableStateOf(bubble.on) }
    var floating by remember { mutableStateOf(bubble.floating) }
    fun start() {
        store.floating = true
        bubble.show()
        scope.launch {
            // Android decides whether it floats, a moment after it is posted.
            repeat(10) { delay(150); on = bubble.on; floating = bubble.floating; if (floating) return@launch }
        }
    }
    // Coming back from the bubble setting: post again, because Android won't float the one already there.
    LifecycleResumeEffect(Unit) {
        on = bubble.on; floating = bubble.floating
        if (on && !floating && bubble.allowed) start()
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else scope.launch { snacks.showSnackbar("Allow notifications for My QR in Settings to use the floating button.") }
    }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(on, enabled = bubble.supported, role = Role.Switch) { want ->
            when {
                !want -> { store.floating = false; bubble.hide(); on = false; floating = false }
                bubble.mayNotify -> start()
                Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> scope.launch { snacks.showSnackbar("Allow notifications for My QR in Settings to use the floating button.") }
            }
        }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Floating button", style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    !bubble.supported -> "Not available on this phone."
                    on && !floating -> "One step left. Tap below, then choose “All conversations can bubble”."
                    else -> "Tap it over any app to show your QR."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(on, null, enabled = bubble.supported)
    }
    if (on && !floating) QuietButton("Allow it to float") { open(bubble.settings()) }
}

@Composable
private fun BigButton(label: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(14.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }

@Composable
private fun QuietButton(label: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, style = MaterialTheme.typography.labelMedium) }

@Composable
private fun Tool(label: String, icon: Int, modifier: Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 60.dp), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null)
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

/** The code itself, with its quiet zone, snapped to whole pixels. Always black on white. */
@Composable
fun QrImage(qr: UpiQr, modifier: Modifier = Modifier) {
    val grid = remember(qr.payload) { QrCodec.encode(qr.payload) }
    Canvas(modifier.aspectRatio(1f).background(Color.White).semantics { contentDescription = "Payment QR for ${qr.name.ifEmpty { qr.id }}" }) {
        val cell = (size.minDimension / (grid.size + 8)).toInt().coerceAtLeast(1).toFloat()
        val x0 = ((size.width - cell * grid.size) / 2).toInt()
        val y0 = ((size.height - cell * grid.size) / 2).toInt()
        for (y in 0 until grid.size) for (x in 0 until grid.size) if (grid[x, y]) drawRect(Color.Black, Offset(x0 + x * cell, y0 + y * cell), Size(cell, cell))
    }
}
