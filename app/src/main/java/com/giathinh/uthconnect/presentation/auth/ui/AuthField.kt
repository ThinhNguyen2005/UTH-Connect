package com.giathinh.uthconnect.presentation.auth.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

internal fun interface AuthField {
    fun draw(scope: DrawScope, band: Size, phase: Float, drift: Float)
}

// Compile once per palette. No sampled UI layer or intermediate bitmap.
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun createAuthField(teal: Int, gold: Int): AuthField? {
    val shader = try {
        RuntimeShader(FIELD)
    } catch (_: IllegalArgumentException) {
        return null
    }
    shader.setColorUniform("teal", teal)
    shader.setColorUniform("gold", gold)
    val brush = ShaderBrush(shader)
    return AuthField { scope, band, phase, drift ->
        with(scope) {
            shader.setFloatUniform("resolution", band.width, band.height)
            shader.setFloatUniform("motion", phase, drift)
            drawRect(brush, size = band)
        }
    }
}

private const val FIELD = """
uniform float2 resolution;
uniform float2 motion;
layout(color) uniform half4 teal;
layout(color) uniform half4 gold;

half4 main(float2 pos) {
    float2 uv = pos / resolution;
    float cycle = motion.y * 6.2831853;
    float stage = motion.x * 3.2;
    float x = uv.x * 5.4 - stage;
    float wave = 0.43 + 0.155 * sin(x + 0.38 * sin(cycle)) + 0.04 * cos(2.0 * x + cycle);
    float spread = 0.16 + 0.065 * cos(x + 0.5 * cos(cycle));
    float t = (uv.y - wave) / spread;
    float veil = 1.0 - smoothstep(0.08, 1.32, abs(t));
    float lane = abs(fract(t * 4.0 + 0.5) - 0.5) * spread * resolution.y * 0.25;
    float fiber = 1.0 - smoothstep(0.25, 1.6, lane);
    float pitch = max(resolution.x / 50.0, resolution.y / 31.0);
    float2 cell = (fract(pos / pitch) - 0.5) * pitch;
    float dotRadius = pitch * (0.054 + 0.024 * veil);
    float dots = 1.0 - smoothstep(dotRadius - 0.65, dotRadius + 0.65, length(cell));
    float sweep = fract(motion.x * 2.0);
    float pulse = 4.0 * sweep * (1.0 - sweep);
    float glint = pulse * pulse * (1.0 - smoothstep(0.0, 0.35, abs(uv.x - sweep + 0.06 * t)));
    float edge = 1.0 - smoothstep(0.63, 0.99, uv.y);
    float fringe = smoothstep(0.12, 0.5, abs(uv.x - 0.5));
    float wash = 0.24 * (1.0 - uv.y) + 0.30 * veil;
    float mesh = dots * (0.14 + 0.52 * fringe) * (1.0 - 0.6 * veil);
    float threads = veil * fiber * (0.54 + 0.3 * glint);
    float amount = edge * (wash + threads + mesh + glint * veil * 0.21);
    half warm = half(veil * smoothstep(0.42, 0.92, -t) * (0.35 + glint * 0.4));
    half3 tint = mix(teal.rgb, gold.rgb, warm);
    half alpha = half(0.08 * clamp(amount, 0.0, 1.0));
    return half4(tint * alpha, alpha);
}
"""
