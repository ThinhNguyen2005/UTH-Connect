package com.giathinh.uthconnect.presentation.auth.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

internal fun interface AuthField {
    fun draw(scope: DrawScope, time: Float)
}

// Compile once per header. No sampled UI layer or intermediate bitmap.
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun createAuthField(): AuthField? {
    val shader = try {
        RuntimeShader(FIELD)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val brush = ShaderBrush(shader)
    return AuthField { scope, time ->
        with(scope) {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", time)
            drawRect(brush)
        }
    }
}

private const val FIELD = """
uniform float2 resolution;
uniform float time;

half4 main(float2 pos) {
    float pitch = max(resolution.y / 15.0, resolution.x / 78.0);
    float2 cell = (floor(pos / pitch) + 0.5) * pitch;
    float2 local = (pos - cell) / pitch;
    float2 p = (cell - resolution * float2(0.5, 0.64)) / resolution.y;
    float2 vortex = float2(1.25 * sin(time * 1.7), 0.16 * cos(time * 2.3));
    float2 delta = p - vortex;
    float radius = length(delta);
    float influence = 1.0 - smoothstep(0.0, 1.2, radius);
    float2 flow = float2(1.0, 0.12) + 3.0 * influence *
        float2(-delta.y, delta.x) / max(radius, 0.04);
    float ring = 1.0 - smoothstep(0.0, 0.28, abs(length(p) - (time - 2.7) * 1.15));
    float pulse = (1.0 - smoothstep(4.7, 5.2, time)) * smoothstep(0.0, 0.3, time);
    float light = max(influence, ring) * pulse;
    float2 axis = flow / max(length(flow), 0.001);
    float extent = 0.10 + 0.20 * light;
    float d = length(local - axis * clamp(dot(local, axis), -extent, extent));
    float aa = 0.75 / pitch;
    half a = half((1.0 - smoothstep(0.07 - aa, 0.07 + aa, d)) * (0.28 + light * 0.65));
    return half4(a, a, a, a);
}
"""
