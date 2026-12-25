package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

import androidx.work.ListenableWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRefreshWorkResultTest {
    @Test fun successfulChecksFinishWithoutRetry() {
        assertTrue(autoRefreshWorkResult(AutoRefreshOutcome(true, "没有变化"), 0) is ListenableWorker.Result.Success)
    }

    @Test fun expiredLoginAndAdapterFailuresNeverRetryAutomatically() {
        for (attempt in 0..3) assertTrue(autoRefreshWorkResult(
            AutoRefreshOutcome(false, "请重新登录"), attempt) is ListenableWorker.Result.Failure)
    }

    @Test fun networkFailuresRetryAtMostTwice() {
        val failure = AutoRefreshOutcome(false, "连接超时", retryable = true)
        for (attempt in 0..1) assertTrue(autoRefreshWorkResult(failure, attempt) is ListenableWorker.Result.Retry)
        for (attempt in 2..4) assertTrue(autoRefreshWorkResult(failure, attempt) is ListenableWorker.Result.Failure)
    }

    @Test fun manualReviewIsKeptAcrossBackgroundFetchWithSameRemoteKey() {
        val profile = AutoRefreshScheduleProfile("fixture", "测试学校", "fixture", "教务", 1)
        val config = com.xiaomanjun.sleepdownschedule.model.defaultConfig()
        val oldCourse = com.xiaomanjun.sleepdownschedule.model.CourseEntity(
            id = 1L, name = "数学", teacher = null, location = "101", weekday = 1,
            periods = listOf(1, 2), weeks = listOf(1, 2), weekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL, note = null
        )
        val fetched = listOf(oldCourse.copy(id = 0L, location = "202"))
        val state = com.xiaomanjun.sleepdownschedule.model.AppState(config = config, courses = listOf(oldCourse))
        val manualPending = PendingScheduleRefresh.create(profile, state, fetched, config, manuallyOpened = true)
        val backgroundPending = PendingScheduleRefresh.create(profile, state, fetched, config, manuallyOpened = false)
        assertEquals(
            RefreshReviewDecision.Keep,
            decideRefreshReview(manualPending, backgroundPending, manual = false, reviewed = true)
        )
        assertEquals(
            RefreshReviewDecision.Clear,
            decideRefreshReview(backgroundPending, backgroundPending, manual = false, reviewed = true)
        )
        val emptyIncoming = PendingScheduleRefresh.create(profile, state, listOf(oldCourse.copy(id = 0L)), config)
        assertEquals(
            RefreshReviewDecision.Clear,
            decideRefreshReview(manualPending, emptyIncoming, manual = false, reviewed = true)
        )
    }
}
