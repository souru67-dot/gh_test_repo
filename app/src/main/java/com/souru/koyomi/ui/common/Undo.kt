package com.souru.koyomi.ui.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult

/**
 * Forgiveness over confirmation: the action has already happened; this shows
 * "<message>  [元に戻す]" (replacing any notice still on screen) and returns
 * true if the user asked to take it back.
 */
suspend fun SnackbarHostState.offerUndo(message: String, undoLabel: String): Boolean {
    currentSnackbarData?.dismiss()
    return showSnackbar(
        message = message,
        actionLabel = undoLabel,
        withDismissAction = false,
        duration = SnackbarDuration.Long,
    ) == SnackbarResult.ActionPerformed
}
