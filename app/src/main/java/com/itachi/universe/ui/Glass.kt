package com.itachi.universe.ui

import android.graphics.ColorMatrix as AColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as ARenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Real glass for Compose. Whatever is drawn with [backdropSource] is recorded into a layer; a [glass] surface
 * then draws that layer behind itself, blurred (Android 12+) and bent at the rim like a lens (Android 13+).
 * Path, Brush and RenderEffect are cached per size to keep scrolling 100% allocation-free and lag-free.
 */
@Stable
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

fun Modifier.backdropSource(b: Backdrop): Modifier = this
    .onGloballyPositioned { b.origin = it.positionInRoot() }
    .drawWithContent {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w > 0 && h > 0) {
            b.layer.record(IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
            drawLayer(b.layer)
        } else {
            drawContent()
        }
    }

private class GlassCache {
    var w = -1
    var h = -1
    var r = -1f
    var rimColor = Color.Unspecified
    var effect: RenderEffect? = null
    var clipPath: Path? = null
    var rimBrush: Brush? = null
}

@RequiresApi(31)
private fun buildEffect(w: Int, h: Int, radiusPx: Float, density: Float): RenderEffect {
    val sigma = 7f * density
    val blur = ARenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.CLAMP)
    val cm = AColorMatrix().apply { setSaturation(1.5f) }
    var e = ARenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm), blur)
    if (Build.VERSION.SDK_INT >= 33) {
        val lens = Lens33.chain(w, h, radiusPx, 14f * density, 15f * density, e)
        if (lens != null) e = lens
    }
    return e.asComposeRenderEffect()
}

@RequiresApi(33)
private object Lens33 {
    private const val SRC = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float rim;
uniform float amount;
float sd(float2 p, float2 hs, float r) {
  float2 q = abs(p) - (hs - float2(r));
  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
half4 main(float2 c) {
  float2 hs = size * 0.5;
  float2 p = c - hs;
  float d = sd(p, hs, radius);
  if (-d >= rim) return content.eval(c);
  float t = 1.0 - clamp(-d, 0.0, rim) / rim;
  float bend = (1.0 - sqrt(max(0.0, 1.0 - t * t))) * amount;
  float e = 1.0;
  float2 g = float2(sd(p + float2(e, 0.0), hs, radius) - sd(p - float2(e, 0.0), hs, radius),
                    sd(p + float2(0.0, e), hs, radius) - sd(p - float2(0.0, e), hs, radius));
  g = g / max(length(g), 0.0001);
  return content.eval(c - g * bend);
}
"""

    fun chain(w: Int, h: Int, radius: Float, rim: Float, amount: Float, inner: ARenderEffect): ARenderEffect? = try {
        val s = RuntimeShader(SRC)
        s.setFloatUniform("size", w.toFloat(), h.toFloat())
        s.setFloatUniform("radius", minOf(radius, minOf(w, h) / 2f))
        s.setFloatUniform("rim", minOf(rim, minOf(w, h) / 2f))
        s.setFloatUniform("amount", amount)
        ARenderEffect.createChainEffect(ARenderEffect.createRuntimeShaderEffect(s, "content"), inner)
    } catch (t: Throwable) {
        null
    }
}

/** A glass surface. [veil] is the light tint over the blur, [fallback] the plain look when blur is off or unsupported. */
fun Modifier.glass(
    backdrop: Backdrop,
    radius: Dp,
    veil: Color,
    fallback: Color,
    rim: Color,
    enabled: Boolean = true,
): Modifier = composed {
    val layer = rememberGraphicsLayer()
    val cache = remember { GlassCache() }
    var pos by remember { mutableStateOf(Offset.Zero) }
    val live = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .drawWithContent {
            val r = radius.toPx()
            val w = size.width.toInt()
            val h = size.height.toInt()
            val round = CornerRadius(r)
            if (cache.w != w || cache.h != h || cache.r != r) {
                cache.clipPath = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, r, r)) }
                if (live && w > 0 && h > 0) {
                    cache.effect = buildEffect(w, h, r, density)
                }
                cache.w = w
                cache.h = h
                cache.r = r
            }
            if (cache.rimColor != rim || cache.rimBrush == null) {
                cache.rimBrush = Brush.linearGradient(
                    listOf(rim, rim.copy(alpha = rim.alpha * 0.25f), rim.copy(alpha = rim.alpha * 0.5f)),
                )
                cache.rimColor = rim
            }
            if (live && w > 0 && h > 0) {
                val off = pos - backdrop.origin
                layer.record(IntSize(w, h)) {
                    translate(-off.x, -off.y) { drawLayer(backdrop.layer) }
                }
                layer.renderEffect = cache.effect
                cache.clipPath?.let { p -> clipPath(p) { drawLayer(layer) } }
                drawRoundRect(veil, cornerRadius = round)
            } else {
                drawRoundRect(fallback, cornerRadius = round)
            }
            val sw = 1.dp.toPx()
            cache.rimBrush?.let { brush ->
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(sw / 2, sw / 2),
                    size = Size(size.width - sw, size.height - sw),
                    cornerRadius = CornerRadius((r - sw / 2).coerceAtLeast(0f)),
                    style = Stroke(sw),
                )
            }
            drawContent()
        }
}
