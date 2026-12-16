package com.xiaomanjun.sleepdownschedule.feature.home.week

/** Each release has its own identity, even when two gestures land on the same occurrence. */
internal class WeekEditHandoff(val key: String, val week: Int, alreadySaved: Boolean) {
    private var saved = alreadySaved
    private var landed = false
    private var transferred = false
    var measured = false
        private set

    fun saved() { saved = true }
    fun landed() { landed = true }
    fun markMeasured() { measured = true }

    fun claim(): Boolean {
        if (transferred || !saved || !landed || !measured) return false
        transferred = true
        return true
    }
}
