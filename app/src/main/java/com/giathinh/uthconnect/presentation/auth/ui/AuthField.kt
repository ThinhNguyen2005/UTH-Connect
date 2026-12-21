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
    float2 uv = cell / resolution;
    float2 p = (uv - float2(0.5, 0.63)) * float2(resolution.x / resolution.y, 1.0);
    // Half a phase per step. Reversing navigation retraces the same light path.
    float sweep = fract(time * 2.0);
    float envelope = 4.0 * sweep * (1.0 - sweep);
    float pulse = envelope * envelope;
    float2 delta = p - float2((sweep - 0.5) * resolution.x / resolution.y, 0.0);
    float radius = length(delta);
    float light = pulse * (1.0 - smoothstep(0.04, 0.95, radius));
    float slope = 0.22 * cos(uv.x * 6.283 - time * 4.2) - 0.1;
    float2 flow = float2(1.0, slope) + 1.6 * light *
        float2(-delta.y, delta.x) / max(radius, 0.065);
    float2 axis = flow / max(length(flow), 0.001);
    float extent = 0.105 + 0.17 * light;
    float d = length(local - axis * clamp(dot(local, axis), -extent, extent));
    float aa = 0.75 / pitch;
    float line = 1.0 - smoothstep(0.06 - aa, 0.06 + aa, d);
    float fade = smoothstep(0.0, 0.19, min(uv.x, 1.0 - uv.x));
    // Evaluate the continuous strands in pixel space, independent of the dash grid.
    float2 st = pos / resolution;
    float bend = sin(st.x * 6.283 - time * 1.4);
    float center = 0.62 + 0.082 * bend;
    float width = 0.105 + 0.046 * cos(st.x * 7.0 + time * 3.1);
    float band = (st.y - center) / width;
    float lane = band * 2.75;
    float spacing = width * resolution.y / 2.75;
    float dist = abs(fract(lane + 0.5) - 0.5) * spacing;
    float strand = 1.0 - smoothstep(0.25, 1.35, dist);
    float taper = 1.0 - smoothstep(0.22, 1.22, abs(band));
    float gleam = pulse * (1.0 - smoothstep(0.0, 0.24, abs(st.x - sweep + 0.035 * band)));
    float fibers = taper * (strand * (0.25 + 0.43 * gleam) + 0.11 * gleam);
    float dots = line * (0.16 + 0.26 * light) * (1.0 - 0.7 * taper);
    half a = half(fade * min(0.88, fibers + dots));
    return half4(a, a, a, a);
}
"""
