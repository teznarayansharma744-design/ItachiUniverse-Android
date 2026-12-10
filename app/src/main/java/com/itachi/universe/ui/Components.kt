package com.itachi.universe.ui

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.Thumbs

/** Smooth, lag-free GPU press bounce (never triggers relayout). */
fun Modifier.springClick(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** A thin outline so cards stay visible on any background (most needed in light mode). */
@Composable
fun Modifier.outlined(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val cs = MaterialTheme.colorScheme
    val light = cs.background.red > 0.5f
    return this.border(1.dp, if (light) cs.outlineVariant else cs.outlineVariant.copy(alpha = 0.55f), shape)
}

@Composable
fun MIcon(@DrawableRes id: Int, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** A folder's custom picture, loaded through the app's own thumbnail cache. */
@Composable
fun FolderImage(kind: String, id: Int, version: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var bmp by remember(kind, id, version) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(kind, id, version) {
        Thumbs.loadFolderBitmap(ctx, kind, id, version) { bmp = it }
    }
    Crossfade(targetState = bmp, modifier = modifier, label = "thumb") { b ->
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
        }
    }
}

/** A small tonal pill such as "7 subjects". */
@Composable
fun InfoPill(text: String, strong: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        color = if (strong) cs.onPrimary else cs.onPrimaryContainer,
        modifier = Modifier
            .background(if (strong) cs.primary else cs.primaryContainer, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun ArrowButton() {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(38.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
        MIcon(com.itachi.universe.R.drawable.m_chevron_right, cs.onPrimary, 22.dp)
    }
}

@Composable
private fun Modifier.cardLook(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val cs = MaterialTheme.colorScheme
    val light = cs.background.red > 0.5f
    return this
        .then(if (light) Modifier.shadow(6.dp, shape, ambientColor = Color(0x33A3122A), spotColor = Color(0x33A3122A)) else Modifier)
        .clip(shape)
        .background(cs.surfaceContainerHigh)
        .outlined(shape)
}

/**
 * Folder card. With a picture it is big: the 16:9 picture on top, completely clear, and the name below it.
 * Without a picture it is a small row with a coloured icon tile, so empty folders do not waste space.
 */
@Composable
fun FolderCard(
    title: String,
    pills: List<String>,
    kind: String,
    id: Int,
    thumbV: String,
    tint: Color,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingText: String? = null,
    flag: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    if (thumbV.isNotEmpty()) {
        Column(modifier.fillMaxWidth().springClick(onClick).cardLook(shape).padding(6.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(22.dp))) {
                FolderImage(kind, id, thumbV, Modifier.fillMaxSize())
                if (flag != null) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { InfoPill(flag, strong = true) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, color = cs.onSurface, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont,
                        letterSpacing = (-0.3).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { pills.forEach { InfoPill(it) } }
                }
                ArrowButton()
            }
        }
    } else {
        Row(
            modifier.fillMaxWidth().springClick(onClick).cardLook(shape).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(
                    Brush.linearGradient(listOf(tint, Color(tint.red * 0.6f, tint.green * 0.6f, tint.blue * 0.6f, 1f)))
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (leadingText != null) Text(leadingText, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
                else MIcon(icon, Color.White, 28.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = cs.onSurface, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont,
                    letterSpacing = (-0.2).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pills.forEach { InfoPill(it) }
                    if (flag != null) InfoPill(flag, strong = true)
                }
            }
            ArrowButton()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.padding(start = 4.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 5.dp, height = 20.dp).clip(RoundedCornerShape(3.dp)).background(cs.primary))
        Text(text, color = cs.onSurface, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont,
            letterSpacing = (-0.2).sp, modifier = Modifier.padding(start = 10.dp))
    }
}

/** One rounded group of settings rows. */
@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier.fillMaxWidth().outlined(shape), shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { Column { content() } }
}

@Composable
fun SettingsRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit = {
        MIcon(com.itachi.universe.R.drawable.m_chevron_right, MaterialTheme.colorScheme.onSurfaceVariant, 20.dp)
    },
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
            MIcon(icon, cs.onPrimaryContainer, 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
        trailing()
    }
}

data class NavItem(@DrawableRes val filled: Int, @DrawableRes val outline: Int, val label: String)

/** The floating glass bar: the chosen tab becomes a round, solid red button. */
@Composable
fun GlassNavBar(
    items: List<NavItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop,
    glassOn: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.red < 0.5f
    Row(
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .glass(
                backdrop, 34.dp,
                veil = if (dark) Color(0x24FFFFFF) else Color(0x99FFFFFF),
                fallback = if (dark) cs.surfaceContainerHighest.copy(alpha = 0.94f) else Color(0xF2FFFFFF),
                rim = if (dark) Color(0x66FFFFFF) else Color(0x66000000),
                enabled = glassOn,
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        items.forEachIndexed { i, it ->
            val sel = i == selected
            val w by animateDpAsState(if (sel) 72.dp else 54.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "w")
            val bg by animateColorAsState(if (sel) cs.primary else Color.Transparent, label = "bg")
            Box(
                Modifier.width(w).height(50.dp).clip(RoundedCornerShape(25.dp)).background(bg)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                MIcon(if (sel) it.filled else it.outline, if (sel) cs.onPrimary else cs.onSurface, 24.dp)
            }
        }
    }
}
