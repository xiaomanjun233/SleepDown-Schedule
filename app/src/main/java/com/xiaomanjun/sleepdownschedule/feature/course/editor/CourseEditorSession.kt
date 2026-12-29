package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import androidx.compose.ui.geometry.Offset

/** Coordinates dirty-page state across a multi-page course editor and its confirmation dialog. */
@Stable
class CourseEditorPageSync {
    var dirtyGroupCourseIds by mutableStateOf<Map<Long, Set<Long>>>(emptyMap())
    var lastSavedPageNonce by mutableIntStateOf(0)
        private set
    var lastSavedCourseIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun hasOtherDirtyPages(savedOriginals: List<CourseEntity>): Boolean {
        val savedIds = savedOriginals.mapTo(mutableSetOf()) { it.id }
        return dirtyGroupCourseIds.values.any { groupIds -> groupIds.none { it in savedIds } }
    }

    fun markSaved(savedOriginals: List<CourseEntity>) {
        val savedIds = savedOriginals.mapTo(mutableSetOf()) { it.id }
        lastSavedCourseIds = savedIds
        dirtyGroupCourseIds = dirtyGroupCourseIds.filterValues { groupIds -> groupIds.none { it in savedIds } }
        lastSavedPageNonce += 1
    }

    fun reset() {
        dirtyGroupCourseIds = emptyMap()
        lastSavedCourseIds = emptySet()
    }
}

/** One live form and one clock per flight, including flights returning behind a new editor. */
@Stable
internal class CourseEditorSession {
    var request by mutableStateOf<CourseEditorOverlayRequest?>(null)
    // One source per session, including a closing card behind another open editor.
    var retainedRequest: CourseEditorOverlayRequest? = null
        set(value) {
            if (field?.sourceForeground !== value?.sourceForeground) {
                field?.sourceForeground?.requested = false
                value?.sourceForeground?.requested = true
            }
            field = value
        }
    var renderedCourseId by mutableStateOf<Long?>(null)
    val motion = CourseEditorMotionState()
    val pageSync = CourseEditorPageSync()
    val visible: Boolean get() = request != null || motion.phase != CourseEditorOverlayPhase.Idle
}

@Stable
internal class CourseEditorSessions {
    val sessions = mutableStateListOf(CourseEditorSession())
    var active by mutableStateOf(sessions.first())
        private set

    /** A second card cannot itself cause the first interruption. */
    fun canSelect(courseId: Long): Boolean = sessions.none { session ->
        val owner = session.request ?: session.retainedRequest
        owner != null && owner.course.id != courseId && !session.motion.hasInterrupted &&
            (session.motion.phase == CourseEditorOverlayPhase.Preparing ||
                session.motion.phase == CourseEditorOverlayPhase.Opening ||
                session.motion.phase == CourseEditorOverlayPhase.Closing ||
                session.motion.phase == CourseEditorOverlayPhase.Disposing ||
                session.motion.phase == CourseEditorOverlayPhase.Idle && session.retainedRequest != null)
    }

    /** An opening card toggles closed. A returning card must fall through to reopen. */
    fun consumeActiveTap(courseId: Long): Boolean {
        if (active.request?.course?.id == courseId) {
            if (active.motion.phase != CourseEditorOverlayPhase.Open) active.request = null
            return true
        }
        if (active.motion.phase == CourseEditorOverlayPhase.Idle && active.retainedRequest?.course?.id == courseId) {
            active.retainedRequest = null // cancel an initial source read that has not begun motion
            return true
        }
        return false
    }

    fun atOriginalAnchor(position: Offset): CourseEditorSession? {
        fun matches(session: CourseEditorSession) = session.visible &&
            session.retainedRequest?.sourceBoundsInRoot?.contains(position) == true
        return active.takeIf(::matches) ?: sessions.lastOrNull(::matches)
    }

    fun reopen(session: CourseEditorSession): Boolean {
        val retained = session.retainedRequest ?: return false
        if (session !in sessions || !canSelect(retained.course.id)) return false
        active = session
        session.request = retained
        return true
    }

    /** A returning A remains owned when B starts; selecting A again reuses A's live form. */
    fun select(courseId: Long, copyDraft: CourseEntity?): CourseEditorSession? {
        if (!canSelect(courseId)) return null
        val existing = sessions.firstOrNull {
            (it.visible || it.retainedRequest != null) && it.retainedRequest?.course?.id == courseId &&
                it.retainedRequest?.copyDraft == copyDraft
        }
        val previous = active
        active = existing ?: if (!previous.visible) previous else CourseEditorSession().also(sessions::add)
        if (existing != null) active.request = active.retainedRequest
        return active
    }

    fun finish(session: CourseEditorSession) {
        if (session.request != null || session.motion.phase != CourseEditorOverlayPhase.Idle) return
        session.retainedRequest = null
        if (session === active) sessions.lastOrNull { it !== session && it.visible }?.let { active = it }
        if (session !== active) sessions.remove(session)
    }
}
