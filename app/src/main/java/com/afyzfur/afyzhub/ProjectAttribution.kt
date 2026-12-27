// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only
// AfyzHub — https://github.com/afyzfur/afyzhub

package com.afyzfur.afyzhub

/** Stable first-party attribution kept in the application source and About screen. */
object ProjectAttribution {
    const val AUTHOR = "afyzfur"
    const val AUTHOR_URL = "https://github.com/$AUTHOR"
    const val PROJECT_URL = "$AUTHOR_URL/afyzhub"
    const val COPYRIGHT = "Copyright © 2026 $AUTHOR"
    const val LICENSE = "AGPL-3.0-only"
    val revision = com.afyzhub.chat.BuildConfig.SOURCE_REVISION
    val sourceUrl = if (revision.isEmpty()) null else "$PROJECT_URL/tree/$revision"
    val licenseUrl = "$PROJECT_URL/blob/${revision.ifEmpty { "main" }}/LICENSE"
}
