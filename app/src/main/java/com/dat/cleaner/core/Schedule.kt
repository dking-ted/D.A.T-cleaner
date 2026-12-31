package com.dat.cleaner.core

/** Minutes from now until the next time the clock reads targetHour:00. */
fun minutesUntil(nowHour: Int, nowMinute: Int, targetHour: Int): Long {
    val day = 24 * 60
    val diff = (targetHour * 60 - (nowHour * 60 + nowMinute) + day) % day
    return (if (diff == 0) day else diff).toLong()
}
