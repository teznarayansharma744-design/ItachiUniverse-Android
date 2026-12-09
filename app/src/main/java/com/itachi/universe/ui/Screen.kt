package com.itachi.universe.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.R

/** The floating glass pill at the top of inner screens: a round back button and the title. */
@Composable
fun GlassHeader(
    caption: String,
    title: String,
    onBack: () -> Unit,
    backdrop: Backdrop,
    glassOn: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.red < 0.5f
    Row(
        modifier
            .height(58.dp)
            .glass(
                backdrop, 29.dp,
                veil = if (dark) Color(0x24FFFFFF) else Color(0x99FFFFFF),
                fallback = if (dark) cs.surfaceContainerHighest.copy(alpha = 0.94f) else Color(0xF2FFFFFF),
                rim = if (dark) Color(0x66FFFFFF) else Color(0x66000000),
                enabled = glassOn,
            )
            .padding(start = 7.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(cs.primary).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { MIcon(R.drawable.m_arrow_left, cs.onPrimary, 24.dp) }
        Column(Modifier.padding(start = 12.dp)) {
            if (caption.isNotEmpty()) Text(caption, color = cs.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
            Text(title, color = cs.onSurface, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** An inner screen: scrolling [content] on a solid background with the glass header floating above it. */
@Composable
fun ScreenScaffold(
    glassOn: Boolean,
    caption: String,
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val backdrop = rememberBackdrop()
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Box(Modifier.fillMaxSize().backdropSource(backdrop).background(cs.background)) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                content(PaddingValues(start = 18.dp, end = 18.dp, top = 76.dp, bottom = 40.dp))
            }
        }
        GlassHeader(
            caption, title, onBack, backdrop, glassOn,
            Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 14.dp, top = 8.dp, end = 14.dp),
        )
    }
}
