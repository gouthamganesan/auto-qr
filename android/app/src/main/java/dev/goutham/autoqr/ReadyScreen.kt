package dev.goutham.autoqr

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.print.PrintHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** The picture is the picker: swipe it to change the look. Then two buttons, for the two places it can live. */
@Composable
fun Ready(model: QrViewModel, qr: UpiQr) {
    val context = LocalContext.current
    val resources = LocalContext.current.resources
    val snacks = remember { SnackbarHostState() }
    LaunchedEffect(model.message) { model.message?.let { snacks.showSnackbar(resources.getString(it)); model.message = null } }
    val open: (Intent) -> Unit = { try { context.startActivity(it) } catch (_: ActivityNotFoundException) { model.message = R.string.no_app } }

    StatusBarOver(MaterialTheme.colorScheme.surface)
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Alignment.CenterEnd) { Menu(model, qr, open) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Looks(model)
            SnackbarHost(snacks, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.padding(20.dp, 0.dp, 20.dp, 16.dp)) {
            val askThenSet = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.setLockScreen(qr) }
            BigButton(stringResource(R.string.set_lock), !model.busy) {
                // Works without the permission too, just without the notification that opens the QR.
                if (Build.VERSION.SDK_INT >= 33 && !QrBubble(context).mayNotify) askThenSet.launch(Manifest.permission.POST_NOTIFICATIONS)
                else model.setLockScreen(qr)
            }
            Text(
                stringResource(R.string.replaces_picture), Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            FloatButton(model, open)
        }
    }
}

@Composable
private fun Looks(model: QrViewModel) {
    val scope = rememberCoroutineScope()
    val looks = Look.entries
    val pages = rememberPagerState(model.look.ordinal) { looks.size }
    LaunchedEffect(pages.currentPage) { model.choose(looks[pages.currentPage]) }
    val (w, h) = model.screenSize
    val preview = stringResource(R.string.describe_preview)
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val phone = minOf(maxHeight * w / h, maxWidth * 0.7f)
            HorizontalPager(
                pages, Modifier.fillMaxSize(), PaddingValues(horizontal = (maxWidth - phone) / 2), PageSize.Fixed(phone),
                beyondViewportPageCount = 2, pageSpacing = 20.dp, verticalAlignment = Alignment.CenterVertically,
            ) { page ->
                val look = looks[page]
                val name = stringResource(look.label)
                BoxWithConstraints(
                    Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h)
                        .graphicsLayer { val away = ((pages.currentPage - page) + pages.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f); scaleX = 1f - away * 0.08f; scaleY = scaleX }
                        .clip(RoundedCornerShape(24.dp)).background(Color(look.background)).semantics { contentDescription = "$preview, $name" },
                ) {
                    model.previews[look]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                    val size = with(LocalDensity.current) { (maxHeight * 0.085f).toSp() }
                    Text("10:10", Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.075f), color = Color(look.auto), fontSize = size, lineHeight = size, style = MaterialTheme.typography.headlineLarge)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup(), Arrangement.Center) {
            looks.forEachIndexed { i, look ->
                val picked = i == pages.currentPage
                val name = stringResource(look.label)
                Box(
                    Modifier.size(48.dp).clip(CircleShape).selectable(picked, role = Role.RadioButton) { scope.launch { pages.animateScrollToPage(i) } }.semantics { contentDescription = name },
                    Alignment.Center,
                ) {
                    if (picked) Box(Modifier.size(30.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
                    Box(Modifier.size(20.dp).background(Color(look.background), CircleShape))
                }
            }
        }
    }
}

/** A button, because Android lets the driver throw the bubble away at any time. Tapping it again brings it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatButton(model: QrViewModel, open: (Intent) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bubble = remember { QrBubble(context.applicationContext) }
    val store = remember { QrStore(context.applicationContext) }
    var explaining by rememberSaveable { mutableStateOf(false) }
    var changingSetting by rememberSaveable { mutableStateOf(false) }

    fun float() {
        if (bubble.blocked) { explaining = true; return }
        scope.launch {
            bubble.clear()
            delay(300)
            store.floating = true
            bubble.show()
            // Android decides whether it floats, a moment after it is posted.
            repeat(10) { delay(150); if (bubble.floating) { model.message = R.string.float_done; return@launch } }
            explaining = true
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) float() else model.message = R.string.need_notifications }
    LifecycleResumeEffect(Unit) {
        if (changingSetting) { changingSetting = false; if (!bubble.blocked) float() }
        onPauseOrDispose { }
    }

    if (!bubble.supported) {
        Text(stringResource(R.string.float_unsupported), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        return
    }
    SecondButton(stringResource(R.string.float_qr)) {
        when {
            bubble.mayNotify -> float()
            Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> model.message = R.string.need_notifications
        }
    }
    if (explaining) ModalBottomSheet({ explaining = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(20.dp, 0.dp, 20.dp, 20.dp)) {
            Text(stringResource(R.string.float_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.float_body), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            BigButton(stringResource(R.string.open_setting)) { explaining = false; changingSetting = true; open(bubble.settings()) }
        }
    }
}

@Composable
private fun Menu(model: QrViewModel, qr: UpiQr, open: (Intent) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf(false) }
    Box {
        IconButton({ shown = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
        DropdownMenu(shown, { shown = false }, shape = RoundedCornerShape(14.dp)) {
            @Composable fun Item(label: Int, icon: Int, action: () -> Unit) = DropdownMenuItem(
                { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) }, { shown = false; action() },
                leadingIcon = { Icon(painterResource(icon), null) },
            )
            Item(R.string.change_qr, R.drawable.ic_qr) { model.startOver() }
            Item(R.string.save, R.drawable.ic_save) { model.save(qr) }
            Item(R.string.share, R.drawable.ic_share) { model.share(qr, open) }
            Item(R.string.print, R.drawable.ic_print) {
                if (PrintHelper.systemSupportsPrint()) scope.launch {
                    PrintHelper(context).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap("My QR", model.sticker(qr))
                } else model.message = R.string.no_print
            }
            Item(R.string.language, R.drawable.ic_language) { model.chooseLanguage() }
        }
    }
}
