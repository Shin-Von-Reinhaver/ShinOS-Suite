package com.shinmanager.app.feature.files

import android.net.Uri

/** A ZIP destination must not be created inside the directory being archived. */
internal fun isSafeZipDestination(
    sourceUri: Uri,
    parentUri: Uri,
    sourceIsDirectory: Boolean,
    parentIsInsideSource: Boolean,
): Boolean = !sourceIsDirectory || (sourceUri != parentUri && !parentIsInsideSource)
