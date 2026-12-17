package com.souru.koyomi.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull

/** How long an undo notice stays up. Our own timer, so it always goes away. */
private const val NOTICE_MILLIS = 6_000L

/**
 * A notice with an optional second action (e.g. 「複製にする」 next to
 * 「元に戻す」). [choseSecondary] tells which one was pressed.
 */
class KoyomiNotice(
    override val message: String,
    override val actionLabel: String? = null,
    val secondaryLabel: String? = null,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false

    // Indefinite for Material; [showNotice] times it out itself. Material's
    // own timeout can be stretched (or made endless) by accessibility timing
    // settings once a notice carries a button — it then never went away.
    override val duration: SnackbarDuration = SnackbarDuration.Indefinite
    var choseSecondary: Boolean = false
}

/** Shows [notice] for a few seconds (replacing any notice on screen); true if its action was pressed. */
suspend fun SnackbarHostState.showNotice(notice: KoyomiNotice): Boolean {
    currentSnackbarData?.dismiss()
    // Cancelling showSnackbar on timeout removes the notice.
    val result = withTimeoutOrNull(if (notice.actionLabel != null) NOTICE_MILLIS else NOTICE_MILLIS / 2) {
        showSnackbar(notice)
    }
    return result == SnackbarResult.ActionPerformed
}

/**
 * Forgiveness over confirmation: the action has already happened; this shows
 * "<message>  [元に戻す]" and returns true if the user asked to take it back.
 */
suspend fun SnackbarHostState.offerUndo(message: String, undoLabel: String): Boolean =
    showNotice(KoyomiNotice(message, actionLabel = undoLabel))

/** Plain message, same look and timing as the undo notices. */
suspend fun SnackbarHostState.showMessage(message: String) {
    showNotice(KoyomiNotice(message))
}

/**
 * The app's one notice style: a floating, inset, rounded card — dark gray on
 * the dark theme (not a bright slab on black), ink on the light theme — with
 * the accent kept for the action buttons.
 */
@Composable
fun KoyomiSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val container = if (dark) Color(0xFF2A2A2A) else MaterialTheme.colorScheme.inverseSurface
    val content = if (dark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.inverseOnSurface
    val action = if (dark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.inversePrimary
    SnackbarHost(state, modifier) { data ->
        val notice = data.visuals as? KoyomiNotice
        Snackbar(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(16.dp),
            containerColor = container,
            contentColor = content,
            actionOnNewLine = notice?.secondaryLabel != null,
            action = data.visuals.actionLabel?.let { label ->
                {
                    Row {
                        notice?.secondaryLabel?.let { secondary ->
                            TextButton(
                                onClick = {
                                    notice.choseSecondary = true
                                    data.performAction()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = action),
                            ) { Text(secondary) }
                        }
                        TextButton(
                            onClick = { data.performAction() },
                            colors = ButtonDefaults.textButtonColors(contentColor = action),
                        ) { Text(label) }
                    }
                }
            },
        ) { Text(data.visuals.message) }
    }
}
