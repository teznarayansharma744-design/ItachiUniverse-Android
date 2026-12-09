package com.itachi.universe;

import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Outline;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import androidx.annotation.RequiresApi;

/**
 * Real glass: draws what is behind a view (the [source] screen content), blurs it, and on Android 13+
 * bends it near the rim like a lens. The source must NOT contain the glass view itself.
 * Own implementation: a rounded-rect distance field and a circular height profile.
 */
@RequiresApi(31)
final class LiveGlass {
    private final View target, source;
    private final float radius, density;
    private final RenderNode node = new RenderNode("itachi-glass");
    private final int[] a = new int[2], b = new int[2];
    private RenderEffect effect;
    private int fx = -1, fy = -1;

    LiveGlass(View target, View source, float radiusPx, float density) {
        this.target = target;
        this.source = source;
        this.radius = radiusPx;
        this.density = density;
    }

    /** Draws the glass into [cv] over a w x h area. Returns false when it cannot (then the caller draws the plain look). */
    boolean draw(Canvas cv, int w, int h) {
        if (!cv.isHardwareAccelerated() || w <= 0 || h <= 0) return false;
        if (!source.isAttachedToWindow() || !target.isAttachedToWindow() || source.getWidth() == 0) return false;
        try {
            target.getLocationInWindow(a);
            source.getLocationInWindow(b);
            node.setPosition(0, 0, w, h);
            if (fx != w || fy != h || effect == null) {
                effect = build(w, h);
                node.setRenderEffect(effect);
                Outline o = new Outline();
                o.setRoundRect(0, 0, w, h, radius);
                node.setOutline(o);
                node.setClipToOutline(true);
                fx = w; fy = h;
            }
            RecordingCanvas rc = node.beginRecording(w, h);
            try {
                rc.translate(b[0] - a[0], b[1] - a[1]);
                source.draw(rc);
            } finally {
                node.endRecording();
            }
            cv.drawRenderNode(node);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private RenderEffect build(int w, int h) {
        float sigma = 7f * density;
        RenderEffect blur = RenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.CLAMP);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(1.5f);   // glass makes colours a little richer
        RenderEffect sat = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm), blur);
        if (Build.VERSION.SDK_INT >= 33) {
            RenderEffect lens = Lens.effect(w, h, radius, 14f * density, 15f * density, sat);
            if (lens != null) return lens;
        }
        return sat;
    }

    @RequiresApi(33)
    private static final class Lens {
        private static final String SRC =
                "uniform shader content;\n" +
                "uniform float2 size;\n" +
                "uniform float radius;\n" +
                "uniform float rim;\n" +
                "uniform float amount;\n" +
                "float sd(float2 p, float2 hs, float r) {\n" +
                "  float2 q = abs(p) - (hs - float2(r));\n" +
                "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n" +
                "}\n" +
                "half4 main(float2 c) {\n" +
                "  float2 hs = size * 0.5;\n" +
                "  float2 p = c - hs;\n" +
                "  float d = sd(p, hs, radius);\n" +
                "  if (-d >= rim) return content.eval(c);\n" +
                "  float t = 1.0 - clamp(-d, 0.0, rim) / rim;\n" +
                "  float bend = (1.0 - sqrt(max(0.0, 1.0 - t * t))) * amount;\n" +
                "  float e = 1.0;\n" +
                "  float2 g = float2(sd(p + float2(e, 0.0), hs, radius) - sd(p - float2(e, 0.0), hs, radius),\n" +
                "                    sd(p + float2(0.0, e), hs, radius) - sd(p - float2(0.0, e), hs, radius));\n" +
                "  g = g / max(length(g), 0.0001);\n" +
                "  return content.eval(c - g * bend);\n" +
                "}\n";

        static RenderEffect effect(int w, int h, float radius, float rim, float amount, RenderEffect inner) {
            try {
                RuntimeShader s = new RuntimeShader(SRC);
                float r = Math.min(radius, Math.min(w, h) / 2f);
                s.setFloatUniform("size", (float) w, (float) h);
                s.setFloatUniform("radius", r);
                s.setFloatUniform("rim", Math.min(rim, Math.min(w, h) / 2f));
                s.setFloatUniform("amount", amount);
                return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(s, "content"), inner);
            } catch (Throwable t) {
                return null;
            }
        }
    }
}
