package com.dat.cleaner.core

/** Apps over the limit that the user has not been told about yet. */
fun newAlerts(overNow: Set<String>, alreadyTold: Set<String>): Set<String> = overNow - alreadyTold

/** A limit of 0 means the total alert is switched off. */
fun totalIsOver(totalBytes: Long, limitMb: Long): Boolean = limitMb > 0 && totalBytes > limitMb * MB
