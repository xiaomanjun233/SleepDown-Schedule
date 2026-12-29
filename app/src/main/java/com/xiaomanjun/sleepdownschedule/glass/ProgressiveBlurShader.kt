package com.xiaomanjun.sleepdownschedule.glass

enum class ProgressiveBlurDirection {
    TopToBottom,
    BottomToTop,
    LeftToRight,
    RightToLeft,
    RailThreeWay
}

internal fun progressiveBlurShaderSource(direction: ProgressiveBlurDirection): String {
    val maskExpression = when (direction) {
        ProgressiveBlurDirection.TopToBottom -> """
            float mask = 1.0 - smoothstep(maskFadeStart, maskFadeEnd, y);
            float tintMask = 1.0 - smoothstep(tintFadeStart, tintFadeEnd, y);
        """.trimIndent()

        ProgressiveBlurDirection.BottomToTop -> """
            float mask = smoothstep(0.0, 0.55, y);
            float tintMask = smoothstep(0.0, 0.65, y);
        """.trimIndent()

        ProgressiveBlurDirection.LeftToRight -> """
            float mask = smoothstep(maskFadeStart, maskFadeEnd, x);
            float tintMask = smoothstep(tintFadeStart, tintFadeEnd, x);
        """.trimIndent()

        ProgressiveBlurDirection.RightToLeft -> """
            float mask = 1.0 - smoothstep(maskFadeStart, maskFadeEnd, x);
            float tintMask = 1.0 - smoothstep(tintFadeStart, tintFadeEnd, x);
        """.trimIndent()

        ProgressiveBlurDirection.RailThreeWay -> """
            float horizontalMask = smoothstep(maskFadeStart, maskFadeEnd, x);
            float topMask = smoothstep(0.0, 0.14, y);
            float bottomMask = 1.0 - smoothstep(0.86, 1.0, y);
            float mask = horizontalMask * topMask * bottomMask;

            float tintHorizontalMask = smoothstep(tintFadeStart, tintFadeEnd, x);
            float tintTopMask = smoothstep(0.02, 0.18, y);
            float tintBottomMask = 1.0 - smoothstep(0.82, 0.98, y);
            float tintMask = tintHorizontalMask * tintTopMask * tintBottomMask;
        """.trimIndent()
    }
    return """
        uniform shader content;
        uniform float2 size;
        uniform float2 contentOrigin;
        layout(color) uniform half4 tint;
        uniform float tintIntensity;
        uniform float maskFadeStart;
        uniform float maskFadeEnd;
        uniform float tintFadeStart;
        uniform float tintFadeEnd;

        half4 main(float2 coord) {
            float x = (coord.x - contentOrigin.x) / size.x;
            float y = (coord.y - contentOrigin.y) / size.y;
            $maskExpression
            half4 tintPremul = half4(tint.rgb * tint.a, tint.a);
            half4 color = content.eval(coord);
            color = tintPremul * (tintIntensity * tintMask) + color * (1.0 - tint.a * tintIntensity * tintMask);
            return color * mask;
        }
    """.trimIndent()
}
