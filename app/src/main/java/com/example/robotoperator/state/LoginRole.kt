package com.example.robotoperator.state

/** A portal choice never grants a role; only the authenticated server role counts. */
internal fun matchesLoginRole(selected: String, actual: String?): Boolean {
    if (actual.isNullOrBlank()) return false
    return when (selected) {
        "ADMIN" -> actual.equals("ADMIN", ignoreCase = true) ||
            actual.equals("SUPER_ADMIN", ignoreCase = true)
        "USER" -> actual.equals("USER", ignoreCase = true)
        else -> false
    }
}
