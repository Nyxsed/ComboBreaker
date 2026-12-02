package ru.nyxsed.combobreaker.feature.photo

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.llmErrorText

object PhotoTestTags {
    const val ICON = "photo_icon"
    const val CAMERA = "photo_camera"
    const val GALLERY = "photo_gallery"
}

/**
 * A camera icon that asks where the picture comes from: the camera or the gallery.
 *
 * @param onPhoto the uri of a taken or chosen picture.
 */
@Composable
fun PhotoIconButton(
    description: String,
    onPhoto: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    // The launchers stay here, not in the dialog: it is closed before the picture comes back.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) onPhoto(cameraPhotoUri(context).toString())
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPhoto(uri.toString())
    }
    var isChoosing by rememberSaveable { mutableStateOf(false) }

    ThemedIconButton(
        onClick = { isChoosing = true },
        enabled = enabled,
        modifier = modifier.testTag(PhotoTestTags.ICON),
    ) { Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = description) }

    if (isChoosing) {
        AlertDialog(
            onDismissRequest = { isChoosing = false },
            title = { Text(description) },
            text = { Text(stringResource(R.string.photo_info)) },
            confirmButton = {
                TertiaryButton(
                    onClick = {
                        isChoosing = false
                        try {
                            camera.launch(cameraPhotoUri(context))
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.photo_no_camera, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.testTag(PhotoTestTags.CAMERA),
                ) { Text(stringResource(R.string.photo_camera)) }
            },
            dismissButton = {
                TertiaryButton(
                    onClick = {
                        isChoosing = false
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag(PhotoTestTags.GALLERY),
                ) { Text(stringResource(R.string.photo_gallery)) }
            },
        )
    }
}

/** What is going on with a photo; takes no place when there is nothing to say. */
@Composable
fun PhotoStatus(state: PhotoState, modifier: Modifier = Modifier) {
    if (state !is PhotoState.Working && state !is PhotoState.Failed && state !is PhotoState.DeckAdded) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        when (state) {
            PhotoState.Working -> Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Note(stringResource(R.string.photo_working))
            }
            is PhotoState.Failed -> ErrorNote(photoErrorText(state.error))
            is PhotoState.DeckAdded -> {
                Note(stringResource(R.string.photo_deck_check))
                val notFound = state.notFound
                if (notFound == null) {
                    Note(stringResource(R.string.photo_deck_not_checked))
                } else if (notFound.isNotEmpty()) {
                    ErrorNote(stringResource(R.string.import_warning_cards_not_found, notFound.joinToString("; ")))
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.tokens.colors.textSecondary,
)

@Composable
private fun ErrorNote(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.tokens.colors.error,
)

@Composable
private fun photoErrorText(error: PhotoError): String = when (error) {
    PhotoError.UnreadablePhoto -> stringResource(R.string.photo_unreadable)
    PhotoError.NoCard -> stringResource(R.string.photo_no_card)
    is PhotoError.UnknownCard -> stringResource(R.string.photo_unknown_card, error.name)
    is PhotoError.Ai -> llmErrorText(error.error)
    is PhotoError.Data -> error.error.message()
}
