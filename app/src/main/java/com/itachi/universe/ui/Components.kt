package com.itachi.universe.ui

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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

/** Big 16:9 folder card: the picture fills it; without a picture it shows a colour and an icon. */
@Composable
fun FolderCard(
    title: String,
    subtitle: String,
    badge: String?,
    kind: String,
    id: Int,
    thumbV: String,
    tint: Color,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .outlined(shape)
            .clickable(onClick = onClick)
    ) {
        val pic = thumbV.isNotEmpty()
        if (pic) {
            FolderImage(kind, id, thumbV, Modifier.fillMaxSize())
            // only a soft strip behind the words, so the picture itself stays clear
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.62f to Color.Transparent, 1f to Color(0x99000000))
                )
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(tint, Color(
                        red = tint.red * 0.62f, green = tint.green * 0.62f, blue = tint.blue * 0.62f, alpha = 1f)))
                )
            )
            MIcon(icon, Color.White.copy(alpha = 0.35f), 88.dp, Modifier.align(Alignment.Center))
        }
        if (badge != null) {
            Text(
                badge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    .background(Color(0x66000000), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        val shadow = androidx.compose.ui.graphics.Shadow(Color(0xAA000000), blurRadius = 8f)
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(shadow = shadow))
            Text(subtitle, color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(shadow = shadow))
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
    )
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
