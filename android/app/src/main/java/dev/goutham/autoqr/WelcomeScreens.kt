package dev.goutham.autoqr

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** One tap picks and moves on. Every language is in view without scrolling on most phones. */
@Composable
fun LanguageScreen(model: QrViewModel, speak: (Language) -> Unit) {
    if (model.language != null) BackHandler { model.cancelChange() }
    StatusBarOver(AutoYellow)
    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize().background(AutoYellow),
        contentPadding = WindowInsets.systemBars.asPaddingValues().let {
            PaddingValues(20.dp, it.calculateTopPadding() + 24.dp, 20.dp, it.calculateBottomPadding() + 20.dp)
        },
        verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Text(stringResource(R.string.choose_language), Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.headlineLarge, color = Ink)
        }
        items(Languages.all, key = { it.tag }) { language ->
            val shape = RoundedCornerShape(14.dp)
            Surface(
                { speak(language) },
                Modifier.fillMaxWidth().heightIn(min = 84.dp).then(if (language.tag == model.language) Modifier.border(3.dp, Ink, shape) else Modifier),
                shape = shape, color = Color.White, contentColor = Ink,
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.Center) {
                    Text(language.name, style = MaterialTheme.typography.titleLarge.copy(localeList = LocaleList(language.tag)), maxLines = 1)
                    if (language.english != language.name) Text(language.english, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5C5848))
                }
            }
        }
    }
}

/** Two slides: the problem, then how to fix it. The second is also where you start, so nobody is taught without doing. */
@Composable
fun Welcome(model: QrViewModel, pick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pages = rememberPagerState(if (model.sawProblem) 1 else 0) { 2 }
    LaunchedEffect(pages.settledPage) { if (pages.settledPage == 1) model.sawProblem = true }
    // A picture shared from another app can fail before the first slide is read. The reason is on the second.
    LaunchedEffect(model.problem) { if (model.problem != null) pages.scrollToPage(1) }
    BackHandler { if (pages.currentPage == 1) scope.launch { pages.animateScrollToPage(0) } else model.chooseLanguage() }
    Box {
        HorizontalPager(pages) { page ->
            if (page == 0) Split(
                top = { Scene(R.drawable.art_searching, R.string.describe_problem, R.string.problem_title) },
                bottom = {
                    Text(stringResource(R.string.problem_body), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(20.dp))
                    BigButton(stringResource(R.string.next)) { scope.launch { pages.animateScrollToPage(1) } }
                },
            ) else ChoosePicture(model, pick)
        }
        Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            repeat(2) { Box(Modifier.size(if (it == pages.currentPage) 24.dp else 8.dp, 8.dp).clip(CircleShape).background(if (it == pages.currentPage) Ink else Ink.copy(alpha = 0.3f))) }
        }
    }
}

@Composable
fun ChoosePicture(model: QrViewModel, pick: () -> Unit) {
    if (model.hasSaved) BackHandler { model.cancelChange() }
    Split(
        top = { Scene(R.drawable.art_driver, R.string.describe_start, R.string.start_title) },
        bottom = {
            val problem = model.problem
            if (problem != null) Warning(stringResource(problem))
            else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(R.string.step_screenshot, R.string.step_choose, R.string.step_show).forEachIndexed { i, step ->
                    Row {
                        Box(Modifier.size(28.dp).background(AutoYellow, CircleShape), Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Ink) }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(step), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            BigButton(stringResource(if (model.busy) R.string.reading else R.string.choose_picture), !model.busy, pick)
            if (model.hasSaved) QuietButton(stringResource(R.string.keep_mine), model::cancelChange)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.stays_here), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
    )
}

@Composable
private fun Scene(@DrawableRes art: Int, describe: Int, title: Int) =
    Column(Modifier.fillMaxSize().padding(24.dp, 40.dp, 24.dp, 20.dp)) {
        Image(painterResource(art), stringResource(describe), Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Text(stringResource(title), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineLarge, color = Ink)
    }

@Composable
fun Confirm(model: QrViewModel, qr: UpiQr, pick: () -> Unit) {
    BackHandler { model.cancelChange() }
    Split(
        top = {
            Surface(Modifier.padding(24.dp), shape = RoundedCornerShape(16.dp), color = Color.White) { QrImage(qr, Modifier.padding(4.dp).widthIn(max = 300.dp)) }
        },
        bottom = {
            Text(stringResource(if (qr.name.isEmpty()) R.string.is_this_your_id else R.string.is_this_you), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(qr.name.ifEmpty { qr.id }, style = MaterialTheme.typography.headlineMedium)
            if (qr.name.isNotEmpty()) Text(qr.id, style = MaterialTheme.typography.bodyLarge)
            if (qr.fixedAmount != null) {
                Spacer(Modifier.height(16.dp))
                Warning(stringResource(R.string.fixed_amount, qr.fixedAmount))
            }
            Spacer(Modifier.height(20.dp))
            if (qr.fixedAmount == null) {
                BigButton(stringResource(R.string.yes_use), !model.busy) { model.confirm(qr) }
                QuietButton(stringResource(R.string.no_another), pick)
            } else {
                BigButton(stringResource(R.string.another_picture), !model.busy, pick)
                QuietButton(stringResource(R.string.use_anyway)) { model.confirm(qr) }
            }
        },
    )
}
