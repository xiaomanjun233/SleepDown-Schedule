package com.xiaomanjun.sleepdownschedule.domain.schedule

/** Only calendar/event fields are course data. Alarm descriptions may contain private reminders. */
internal fun scheduleIcsLines(text: String): List<String> = buildList {
    val pending = StringBuilder()
    var inAlarm = false
    fun finishLine() {
        if (pending.isEmpty()) return
        val line = pending.toString()
        pending.setLength(0)
        when {
            line.equals("BEGIN:VALARM", ignoreCase = true) -> inAlarm = true
            line.equals("END:VALARM", ignoreCase = true) -> inAlarm = false
            !inAlarm && !line.startsWith("ATTACH;", true) && !line.startsWith("ATTACH:", true) -> add(line)
        }
    }
    text.lineSequence().forEach { line ->
        if (pending.isNotEmpty() && (line.startsWith(' ') || line.startsWith('\t'))) {
            pending.append(line, 1, line.length)
        } else {
            finishLine()
            pending.append(line)
        }
    }
    finishLine()
    require(!inAlarm) { "日历提醒内容不完整，请重新导出 ICS" }
}
