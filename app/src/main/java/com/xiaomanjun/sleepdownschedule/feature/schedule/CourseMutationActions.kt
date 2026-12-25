package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.content.res.Resources
import android.util.Log
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Course CRUD and arrangement mutations extracted from ScheduleViewModel. */
internal class CourseMutationActions(
    private val repository: ScheduleRepository,
    private val scope: CoroutineScope,
    private val requestRefresh: () -> Unit,
    private val onMessage: (String) -> Unit,
    private val resources: Resources? = null,
) {
    private fun updatedLabel() = resources?.getString(R.string.schedule_course_updated) ?: "课程已更新"
    private fun deletedLabel() = resources?.getString(R.string.schedule_course_deleted) ?: "课程已删除"
    private fun opFailedLabel() = resources?.getString(R.string.schedule_course_op_failed) ?: "课程操作失败，请重试"
    fun addCourse(course: CourseEntity) = launchMutation {
        repository.addCourse(course)
    }

    fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int, onResult: (Boolean) -> Unit) =
        launchMutation(
            onSuccess = { onResult(true) },
            onFailure = { onResult(false) },
        ) {
            repository.addCourses(courses, expectedScheduleId)
        }

    fun copyCourses(courses: List<CourseEntity>, onResult: (Boolean) -> Unit) =
        launchMutation(
            onSuccess = { onResult(true) },
            onFailure = { onResult(false) },
        ) {
            repository.copyCourses(courses)
        }

    fun applyCourseEdit(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int?,
        destinationWeek: Int?,
        onFinished: (Boolean) -> Unit,
    ) = launchMutation(
        successMessage = if (sourceWeek == null) updatedLabel() else null,
        onSuccess = { onFinished(true) },
        onFailure = { onFinished(false) },
    ) {
        when {
            sourceWeek != null -> repository.updateCourseGroupSingleWeek(
                originals,
                edited,
                sourceWeek,
                requireNotNull(destinationWeek),
            )
            originals.size == 1 && edited.size == 1 -> repository.updateCourse(originals.single(), edited.single())
            else -> repository.replaceCourseGroup(originals, edited)
        }
    }

    fun replaceCourseGroupAndThen(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onSuccess: () -> Unit,
    ) = launchMutation(updatedLabel(), onSuccess) {
        repository.replaceCourseGroup(originals, replacements)
    }

    fun saveManagedCourseGroup(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onFinished: (Boolean) -> Unit,
    ) = launchMutation(
        successMessage = if (replacements.isEmpty()) deletedLabel() else updatedLabel(),
        onSuccess = { onFinished(true) },
        onFailure = { onFinished(false) },
    ) {
        val originalById = originals.associateBy(CourseEntity::id)
        val deletionOnly = replacements.size < originals.size &&
            replacements.all { originalById[it.id]?.originalArrangement() == it }
        if (deletionOnly) {
            repository.deleteManagedCourses(
                originals.first().scheduleId,
                originals,
                replacements.mapTo(hashSetOf(), CourseEntity::id),
            )
        } else if (replacements.isEmpty()) {
            repository.deleteCourses(originals)
        } else {
            repository.replaceCourseGroup(originals, replacements)
        }
    }

    fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        launchMutation {
            repository.updateCourseSingleWeek(original, edited, targetWeek)
        }

    fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) =
        launchMutation(updatedLabel()) {
            repository.updateRelatedCourses(original, edited)
        }

    fun deleteCourse(course: CourseEntity) = launchMutation(deletedLabel()) {
        repository.deleteCourse(course)
    }

    fun deleteCourses(courses: List<CourseEntity>, onFailure: (() -> Unit)? = null) =
        launchMutation(deletedLabel(), onFailure = onFailure) {
            repository.deleteCourses(courses)
        }

    fun deleteCoursesAndThen(courses: List<CourseEntity>, onSuccess: () -> Unit) =
        launchMutation(deletedLabel(), onSuccess) {
            repository.deleteCourses(courses)
        }

    suspend fun deleteManagedCourses(scheduleId: Int, courses: List<CourseEntity>) {
        repository.deleteManagedCourses(scheduleId, courses)
        requestRefresh()
    }

    fun deleteCoursesSingleWeek(
        courses: List<CourseEntity>,
        targetWeek: Int,
        onFailure: (() -> Unit)? = null,
    ) = launchMutation(deletedLabel(), onFailure = onFailure) {
        repository.deleteCoursesSingleWeek(courses, targetWeek)
    }

    fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        launchMutation(deletedLabel()) {
            repository.deleteCourseSingleWeek(course, targetWeek)
        }

    private fun launchMutation(
        successMessage: String? = null,
        onSuccess: (() -> Unit)? = null,
        onFailure: (() -> Unit)? = null,
        mutation: suspend () -> Unit,
    ) = scope.launch {
        try {
            mutation()
            requestRefresh()
            successMessage?.let(onMessage)
            onSuccess?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w("CourseMutationActions", "Course mutation rejected", error)
            onMessage(error.message ?: opFailedLabel())
            onFailure?.invoke()
        }
    }
}
