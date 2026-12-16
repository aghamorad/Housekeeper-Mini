package com.morad.housekeepermini.ui

internal object DeviceReview {
    const val gib = 1073741824L
    fun storage(free: Long, total: Long): String = when {
        total <= 0 || free !in 0..total -> "Storage figures are unavailable. Try Refresh."
        free < total / 10 -> "Less than 10% is free. Review large downloads in Storage before removing anything."
        else -> "At least 10% is free. There’s no need to clear files just to reach that threshold."
    }

    fun permissions(full: Boolean, usage: Boolean): String {
        val files = if (full) "Broad file access is available." else "Some folders may be missing from Storage."
        val apps = if (usage) "Usage access is available." else "Last-used dates may be missing."
        return "$files $apps Only grant access if you need that feature."
    }

    fun model(ram: Long, free: Long): String? = when {
        ram < 3 * gib || free < 2 * gib -> null
        ram >= 6 * gib && free >= 3 * gib -> "Qwen2.5-1.5B-Instruct"
        else -> "Qwen2.5-0.5B-Instruct"
    }
}
