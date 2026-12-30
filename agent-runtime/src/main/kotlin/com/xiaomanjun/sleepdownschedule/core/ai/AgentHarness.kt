package com.xiaomanjun.sleepdownschedule.core.ai

import java.util.concurrent.CancellationException
import java.security.MessageDigest

/**
 * Provider-independent turn/step/tool lifecycle. Inspired by Codex run_turn and DSH agent-loop;
 * implemented for Android without their shell, plugin host or model-specific transports.
 * See docs/features/ai-and-agent.md for runtime adaptation boundaries.
 */
class AgentHarness(
    private val maxSteps: Int,
    private val checkActive: () -> Unit = {},
    private val observe: (Event) -> Unit = {}
) {
    enum class Phase { STARTED, STEP_STARTED, STEP_FINISHED, TOOL_STARTED, TOOL_FINISHED,
        TOOL_REPLAYED, TOOL_REJECTED, TOOL_FAILED, CONVERGING, COMPLETED, CANCELLED, FAILED, LIMIT_REACHED }
    data class Event(val phase: Phase, val step: Int, val tool: String? = null)
    sealed interface Next<out T> {
        data class Complete<T>(val value: T) : Next<T>
        data object Continue : Next<Nothing>
        data object Converge : Next<Nothing>
    }
    private data class ToolReceipt(val name: String, val fingerprint: String, val value: Any?, val hasResult: Boolean = true)
    private val receipts = linkedMapOf<String, ToolReceipt>()
    private var stepIndex = -1
    private var used = false
    private var closed = false

    init { require(maxSteps in 1..64) }

    private fun emit(phase: Phase, tool: String? = null) = observe(Event(phase, stepIndex, tool))
    fun ensureActive() {
        if (Thread.currentThread().isInterrupted) throw CancellationException("AI 任务已取消")
        checkActive()
    }

    /** No implicit network retry: the provider decides which failures are safe to retry. */
    fun <T> run(step: (Int) -> Next<T>, converge: () -> T): T {
        check(!used) { "A harness owns exactly one turn" }
        used = true
        emit(Phase.STARTED)
        try {
            loop@ while (stepIndex + 1 < maxSteps) {
                stepIndex++
                ensureActive()
                emit(Phase.STEP_STARTED)
                ensureActive()
                val next = step(stepIndex)
                ensureActive()
                emit(Phase.STEP_FINISHED)
                when (next) {
                    is Next.Complete -> { emit(Phase.COMPLETED); return next.value }
                    Next.Continue -> Unit
                    Next.Converge -> break@loop
                }
            }
            if (stepIndex + 1 == maxSteps) emit(Phase.LIMIT_REACHED)
            ensureActive()
            emit(Phase.CONVERGING)
            ensureActive()
            val value = converge()
            ensureActive()
            emit(Phase.COMPLETED)
            return value
        } catch (cancelled: CancellationException) {
            emit(Phase.CANCELLED)
            throw cancelled
        } catch (error: Exception) {
            emit(Phase.FAILED)
            throw error
        } finally {
            closed = true
            receipts.clear()
        }
    }

    /** Coroutine-native equivalent of [run] so steps can suspend without blocking threads. */
    suspend fun <T> runSuspend(step: suspend (Int) -> Next<T>, converge: suspend () -> T): T {
        check(!used) { "A harness owns exactly one turn" }
        used = true
        emit(Phase.STARTED)
        try {
            loop@ while (stepIndex + 1 < maxSteps) {
                stepIndex++
                ensureActive()
                emit(Phase.STEP_STARTED)
                ensureActive()
                val next = step(stepIndex)
                ensureActive()
                emit(Phase.STEP_FINISHED)
                when (next) {
                    is Next.Complete -> { emit(Phase.COMPLETED); return next.value }
                    Next.Continue -> Unit
                    Next.Converge -> break@loop
                }
            }
            if (stepIndex + 1 == maxSteps) emit(Phase.LIMIT_REACHED)
            ensureActive()
            emit(Phase.CONVERGING)
            ensureActive()
            val value = converge()
            ensureActive()
            emit(Phase.COMPLETED)
            return value
        } catch (cancelled: CancellationException) {
            emit(Phase.CANCELLED)
            throw cancelled
        } catch (error: Exception) {
            emit(Phase.FAILED)
            throw error
        } finally {
            closed = true
            receipts.clear()
        }
    }

    /** Replay only the same call ID and payload; new IDs may intentionally repeat mutable reads. */
    @Suppress("UNCHECKED_CAST")
    fun <T> tool(id: String, name: String, fingerprint: String, conflict: () -> T,
                 expired: () -> T = conflict, execute: () -> T): T {
        ensureActive()
        if (closed || id.isBlank()) return conflict()
        val key = MessageDigest.getInstance("SHA-256").digest(fingerprint.toByteArray()).toHexString()
        receipts[id]?.let { previous ->
            if (previous.name != name || previous.fingerprint != key || !previous.hasResult) {
                emit(Phase.TOOL_REJECTED, name)
                return if (previous.name == name && previous.fingerprint == key) expired() else conflict()
            }
            emit(Phase.TOOL_REPLAYED, name)
            return previous.value as T
        }
        check(receipts.size < 256) { "本轮工具调用过多，请缩小任务范围" }
        emit(Phase.TOOL_STARTED, name)
        val result = try {
            ensureActive()
            execute()
        } catch (failure: Exception) {
            // A write may have reached the destination even if its acknowledgement was lost.
            receipts[id] = ToolReceipt(name, key, null, hasResult = false)
            emit(Phase.TOOL_FAILED, name)
            throw failure
        }
        receipts[id] = ToolReceipt(name, key, result)
        emit(Phase.TOOL_FINISHED, name)
        ensureActive()
        return result
    }

    /** Coroutine-native equivalent of [tool] so tools can suspend on IO/Main cleanly. */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> toolSuspend(id: String, name: String, fingerprint: String, conflict: () -> T,
                                expired: () -> T = conflict, execute: suspend () -> T): T {
        ensureActive()
        if (closed || id.isBlank()) return conflict()
        val key = MessageDigest.getInstance("SHA-256").digest(fingerprint.toByteArray()).toHexString()
        receipts[id]?.let { previous ->
            if (previous.name != name || previous.fingerprint != key || !previous.hasResult) {
                emit(Phase.TOOL_REJECTED, name)
                return if (previous.name == name && previous.fingerprint == key) expired() else conflict()
            }
            emit(Phase.TOOL_REPLAYED, name)
            return previous.value as T
        }
        check(receipts.size < 256) { "本轮工具调用过多，请缩小任务范围" }
        emit(Phase.TOOL_STARTED, name)
        val result = try {
            ensureActive()
            execute()
        } catch (failure: Exception) {
            // A write may have reached the destination even if its acknowledgement was lost.
            receipts[id] = ToolReceipt(name, key, null, hasResult = false)
            emit(Phase.TOOL_FAILED, name)
            throw failure
        }
        receipts[id] = ToolReceipt(name, key, result)
        emit(Phase.TOOL_FINISHED, name)
        ensureActive()
        return result
    }

    /** Keep settled IDs when compacting. Older tool outputs can be read again with a fresh ID. */
    fun compactReceipts() {
        receipts.keys.toList().dropLast(4).forEach { id ->
            val receipt = receipts.getValue(id)
            if (receipt.hasResult) receipts[id] = receipt.copy(value = null, hasResult = false)
        }
    }
}
