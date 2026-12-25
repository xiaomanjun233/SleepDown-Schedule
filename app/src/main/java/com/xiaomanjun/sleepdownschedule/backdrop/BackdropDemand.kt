package com.xiaomanjun.sleepdownschedule.backdrop

import androidx.compose.runtime.*
import com.sleepdown.backdrop.Backdrop
import java.util.WeakHashMap

/** The same page record key invalidates moving samples in both visual modes. */
private val NoBackdropRecordKey: () -> Any? = { null }
internal val LocalBackdropRecordKey = compositionLocalOf { NoBackdropRecordKey }

/** Explicit dependencies allow an exception (scene blur) to retain only its own producers. */
internal object BackdropDemand {
    private val inputs = WeakHashMap<Backdrop, List<Backdrop>>()
    private val consumers = mutableStateMapOf<Backdrop, Int>()

    fun link(output: Backdrop, vararg sources: Backdrop) { inputs[output] = sources.toList() }

    fun sources(backdrop: Backdrop): Set<Backdrop> = buildSet {
        fun visit(value: Backdrop) {
            if (add(value)) inputs[value].orEmpty().forEach(::visit)
        }
        visit(backdrop)
    }

    fun required(backdrop: Backdrop): Boolean = (consumers[backdrop] ?: 0) > 0
    fun acquire(sources: Set<Backdrop>) = sources.forEach { consumers[it] = (consumers[it] ?: 0) + 1 }
    fun release(sources: Set<Backdrop>) = sources.forEach {
        val remaining = (consumers[it] ?: 0) - 1
        if (remaining <= 0) consumers.remove(it) else consumers[it] = remaining
    }
}

@Composable
internal fun retainBackdropSources(backdrop: Backdrop) {
    DisposableEffect(backdrop) {
        val sources = BackdropDemand.sources(backdrop)
        BackdropDemand.acquire(sources)
        onDispose { BackdropDemand.release(sources) }
    }
}

/** Opt-in counters for instrumented verification; no recording or logging in normal operation. */
internal object MaterialSamplingDiagnostics {
    var enabled = false
    var denseDraws = 0L
    var sceneDraws = 0L
    var producerDraws = 0L
    var dedicatedRefreshes = 0L
    fun reset() { denseDraws = 0; sceneDraws = 0; producerDraws = 0; dedicatedRefreshes = 0 }
}
