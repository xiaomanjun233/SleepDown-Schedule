package com.xiaomanjun.sleepdownschedule.feature.schedule

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleRefreshCoordinatorTest {
    @Test fun preStartBurstAndWritesDuringFailureProduceTwoSerializedRefreshes() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val recovered = CompletableDeferred<Unit>()
        var calls = 0
        var errors = 0
        try {
            val coordinator = ScheduleRefreshCoordinator(scope, refresh = {
                calls++
                if (calls == 1) {
                    started.complete(Unit)
                    release.await()
                    error("first attempt")
                }
                recovered.complete(Unit)
            }, onFailure = { errors++ }, debounceMillis = 0)
            repeat(50) { coordinator.request() }
            withTimeout(3000) {
                started.await()
                repeat(50) { coordinator.request() }
                yield()
                assertEquals(1, calls)
                release.complete(Unit)
                recovered.await()
            }
            assertEquals(2, calls)
            assertEquals(1, errors)
        } finally {
            scope.cancel()
        }
    }
}
