package com.xiaomanjun.sleepdownschedule.core.ai

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One task owns its inbox. Steering joins a step; queued work starts a later user turn. */
class AgentMailbox<T> {
    enum class Mode { STEER, QUEUE }
    data class Input<T>(val id: String, val mode: Mode, val value: T)
    private val pending = MutableStateFlow<List<Input<T>>>(emptyList())
    val inputs = pending.asStateFlow()
    private var reserved = 0
    @Volatile var paused: Boolean = false
        private set

    @Synchronized fun submit(value: T, mode: Mode): String {
        return checkNotNull(trySubmit(value, mode)) { "最多保留 16 条待处理消息" }
    }
    @Synchronized fun trySubmit(value: T, mode: Mode): String? {
        if (pending.value.size + reserved >= 16) return null
        val id = UUID.randomUUID().toString()
        pending.value = pending.value + Input(id, mode, value)
        return id
    }
    @Synchronized fun replace(id: String, value: T, mode: Mode? = null): Boolean {
        if (pending.value.none { it.id == id }) return false
        pending.value = pending.value.map { if (it.id == id) it.copy(value = value, mode = mode ?: it.mode) else it }
        return true
    }
    @Synchronized fun remove(id: String) { pending.value = pending.value.filterNot { it.id == id } }
    @Synchronized fun steer(id: String): Boolean {
        if (pending.value.none { it.id == id }) return false
        pending.value = pending.value.map { if (it.id == id) it.copy(mode = Mode.STEER) else it }
        return true
    }
    fun drainSteering(): List<T> = acceptSteering { true }

    private fun beginSteering(): Pair<List<Input<T>>, List<String>>? = synchronized(this) {
        if (paused || reserved != 0) return null
        val snapshot = pending.value
        val (steering, queued) = snapshot.partition { it.mode == Mode.STEER }
        reserved = steering.size
        pending.value = queued
        steering to snapshot.map { it.id }
    }

    private fun finishSteering(batch: List<Input<T>>, order: List<String>, processed: Int) = synchronized(this) {
        if (processed < batch.size) {
            val remaining = (batch.drop(processed) + pending.value).associateBy { it.id }
            pending.value = order.mapNotNull(remaining::get) + pending.value.filter { it.id !in order }
        }
        reserved = 0
    }

    /** Do not hold the mailbox monitor across file IO or a Room insert. Reserve the original
     * IDs and capacity until each callback succeeds, including when new input races a failure. */
    fun acceptSteering(accept: (T) -> Boolean): List<T> {
        val (batch, order) = beginSteering() ?: return emptyList()
        val accepted = mutableListOf<T>()
        var processed = 0
        try {
            for (input in batch) {
                if (paused) break
                if (accept(input.value)) accepted += input.value
                processed++
            }
            return accepted
        } finally {
            finishSteering(batch, order, processed)
        }
    }

    /** Coroutine-native steering acceptance so Room/IO callbacks never require `runBlocking`. */
    suspend fun acceptSteeringSuspend(accept: suspend (T) -> Boolean): List<T> {
        val (batch, order) = beginSteering() ?: return emptyList()
        val accepted = mutableListOf<T>()
        var processed = 0
        try {
            for (input in batch) {
                if (paused) break
                if (accept(input.value)) accepted += input.value
                processed++
            }
            return accepted
        } finally {
            finishSteering(batch, order, processed)
        }
    }
    @Synchronized fun nextQueued(): T? {
        if (paused) return null
        // A late steering message arriving at turn completion becomes the next turn, never lost.
        val input = pending.value.firstOrNull() ?: return null
        pending.value = pending.value.filterNot { it.id == input.id }
        return input.value
    }
    @Synchronized fun pause() { paused = true }
    @Synchronized fun resume() { paused = false }
}
