// SleepDown extension: reuse upstream highlight drawing without a sampled backdrop.
package com.sleepdown.backdrop.highlight

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.sleepdown.backdrop.internal.ShapeProvider

/** Draws only the standard glass highlight edge; it never records or samples scene content. */
fun Modifier.drawHighlight(
    shape: () -> Shape,
    highlight: () -> Highlight? = { Highlight.Default }
): Modifier = then(HighlightElement(ShapeProvider(shape), highlight))
