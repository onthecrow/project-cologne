package com.onthecrow.projectcologne.core.designsystem.util

import java.util.Locale

/** A file's size as a list shows it: "493 KB", "35.0 MB", "1.37 GB". */
fun formatFileSize(bytes: Long): String {
    val megabytes = bytes / 1_048_576.0
    return when {
        megabytes >= 1024 -> String.format(Locale.ROOT, "%.2f GB", megabytes / 1024)
        megabytes >= 1 -> String.format(Locale.ROOT, "%.1f MB", megabytes)
        else -> String.format(Locale.ROOT, "%d KB", (bytes + 1023) / 1024)
    }
}
