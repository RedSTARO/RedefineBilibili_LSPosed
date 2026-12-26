// SPDX-License-Identifier: MIT · RedSTAR_LSPosed / kit v1
package com.redstar.settings

import android.graphics.Bitmap
import android.view.Window
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowBottomSheet

@Composable
internal fun DashboardTheme(window: Window, theme: String?, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val colors = remember(dark) {
        if (dark) darkColorScheme(
            onBackgroundVariant = Color(0xFFA5ABBD),
            onSurfaceVariantSummary = Color(0xFFA8A8AD),
            onSurfaceVariantActions = Color(0xFF99999F),
        ) else lightColorScheme(
            onBackgroundVariant = Color(0xFF646C80),
            onSurfaceVariantSummary = Color(0xFF676972),
            onSurfaceVariantActions = Color(0xFF737680),
        )
    }
    MiuixTheme(colors = colors, content = content)
}

@Composable
internal fun Dashboard(
    title: String, refreshing: Boolean, refresh: () -> Unit, guide: () -> Unit,
    back: (() -> Unit)? = null, list: LazyListState = rememberLazyListState(),
    content: LazyListScope.(wide: Boolean, section: Modifier) -> Unit,
) {
    val behavior = MiuixScrollBehavior()
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val compact = with(density) { window.height.toDp() < 480.dp || fontScale > 1.5f }
    val wide = with(density) { window.width.toDp() >= 720.dp && fontScale < 1.3f }
    val section = Modifier.widthIn(max = if (wide) 1024.dp else 600.dp).fillMaxWidth()
        .padding(horizontal = if (wide) 24.dp else 12.dp)
    val navigation: @Composable () -> Unit = {
        if (back != null) IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
            Icon(MiuixIcons.Basic.ArrowRight, "返回", Modifier.size(15.dp, 23.dp).rotate(180f))
        }
    }
    val actions = @Composable {
        val angle by animateFloatAsState(if (refreshing) 360f else 0f, tween(if (refreshing) 350 else 0))
        IconButton(onClick = refresh, modifier = Modifier.size(48.dp), enabled = !refreshing) {
            HeaderGlyph(true, Modifier.rotate(angle))
        }
        IconButton(onClick = guide, modifier = Modifier.size(48.dp)) { HeaderGlyph(false) }
    }
    Scaffold(topBar = {
        if (compact) {
            // Only the fixed single-line bar has a font cap. Keep full scaling in the scrollable page.
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))) {
                SmallTopAppBar(title = title, scrollBehavior = behavior, navigationIcon = navigation, actions = { actions() })
            }
        } else TopAppBar(title = title, scrollBehavior = behavior,
            navigationIcon = navigation, actions = { actions() })
    }) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().overScrollVertical().nestedScroll(behavior.nestedScrollConnection)
                .consumeWindowInsets(insets).imePadding(),
            state = list, contentPadding = insets, horizontalAlignment = Alignment.CenterHorizontally,
            overscrollEffect = null,
        ) {
            item { Spacer(Modifier.height(8.dp)) }
            content(wide, section)
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// Native vectors keep the kit independent of the embedding application's R class.
@Composable
private fun HeaderGlyph(refresh: Boolean, modifier: Modifier = Modifier) {
    val ink = MiuixTheme.colorScheme.onSurface
    Canvas(modifier.size(24.dp).semantics { contentDescription = if (refresh) "刷新" else "使用说明" }) {
        val stroke = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round)
        val unit = size.width / 24f
        fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
        if (refresh) {
            drawArc(ink, 24f, 312f, false, p(3f, 3f), size * 0.75f, style = stroke)
            drawLine(ink, p(20.5f, 3.5f), p(20.5f, 9f), stroke.width, StrokeCap.Round)
            drawLine(ink, p(20.5f, 9f), p(15f, 9f), stroke.width, StrokeCap.Round)
        } else {
            drawCircle(ink, 9.5f * unit, style = stroke)
            drawArc(ink, 180f, 245f, false, p(9f, 6.6f), size * 0.25f, style = stroke)
            drawLine(ink, p(13.25f, 12.25f), p(12f, 13.6f), stroke.width, StrokeCap.Round)
            drawCircle(ink, unit, p(12f, 17.2f))
        }
    }
}

@Composable
internal fun StatusCard(title: String, summary: String, icon: Bitmap?, onClick: () -> Unit) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val start = if (dark) Color(0xFF144CB9) else Color(0xFF1052CE)
    val end = if (dark) Color(0xFF1468DB) else Color(0xFF126AEB)
    Card(modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        colors = CardDefaults.defaultColors(color = start, contentColor = Color.White),
        pressFeedbackType = PressFeedbackType.Sink, onClick = onClick) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 112.dp)
            .background(Brush.linearGradient(listOf(start, end))), contentAlignment = Alignment.CenterStart) {
            val mark = maxWidth >= 300.dp && LocalDensity.current.fontScale < 1.5f && icon != null
            if (mark) {
                Canvas(Modifier.matchParentSize()) {
                    val origin = Offset(size.width - 60.dp.toPx(), size.height / 2)
                    for (radius in listOf(46, 66, 89, 115)) {
                        drawCircle(Color.White.copy(alpha = 0.09f), radius.dp.toPx(), origin, style = Stroke(1.dp.toPx()))
                    }
                }
                Image(requireNotNull(icon).asImageBitmap(), null,
                    Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(72.dp))
            }
            Column(Modifier.padding(start = 20.dp, end = if (mark) 104.dp else 20.dp, top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(title, Modifier.weight(1f, fill = false), style = MiuixTheme.textStyles.title2,
                        fontWeight = FontWeight.SemiBold)
                    Icon(MiuixIcons.Basic.ArrowRight, null, Modifier.size(9.dp, 14.dp), tint = Color.White)
                }
                Text(summary, style = MiuixTheme.textStyles.body2)
            }
        }
    }
}

@Composable
internal fun Section(title: String, first: Boolean = false) {
    SmallTitle(text = title, modifier = Modifier.semantics { heading() },
        insideMargin = PaddingValues(start = 16.dp, top = if (first) 0.dp else 20.dp, bottom = 8.dp))
}

@Composable
internal fun Guide(show: Boolean, title: String, text: String, dismiss: () -> Unit) {
    WindowBottomSheet(show = show, title = title, backgroundColor = MiuixTheme.colorScheme.surface,
        onDismissRequest = dismiss, endAction = {
            IconButton(onClick = dismiss, modifier = Modifier.size(48.dp)) {
                Icon(MiuixIcons.Basic.Close, "关闭$title", Modifier.size(22.dp))
            }
        }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)) { Text(text, style = MiuixTheme.textStyles.body1) }
    }
}
