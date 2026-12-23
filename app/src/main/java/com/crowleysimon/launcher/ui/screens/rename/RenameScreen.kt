package com.crowleysimon.launcher.ui.screens.rename

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.literalDigit
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen

@Composable
fun RenameScreen(
    navigator: Navigator,
    controller: AppController,
    viewModel: RenameViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val screen = navigator.current as? Screen.Rename
    val owner = remember { Any() }

    LaunchedEffect(screen?.packageName) {
        screen?.let { viewModel.bind(it.packageName) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                RenameEvent.Saved -> navigator.pop()
            }
        }
    }
    DisposableEffect(owner) {
        // The IME owns the keypad while renaming (family §1): `*`, `#` and
        // digits reach the keyboard, not the launcher's shortcuts. Call is
        // swallowed by the activity: the IME has no Call action, so passing it
        // through only opens the system Phone chooser.
        controller.hardwareShortcutsEnabled = false
        onDispose { controller.hardwareShortcutsEnabled = true }
    }

    RenameContent(
        state = state,
        onTextChange = viewModel::onTextChange,
        onSelectionChange = viewModel::onSelectionChange,
        onSave = viewModel::save,
        onCancel = { navigator.pop() },
    )
}

@Composable
fun RenameContent(
    state: RenameUiState,
    onTextChange: (String) -> Unit,
    onSelectionChange: (TextRange) -> Unit = {},
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldFocus = remember { FocusRequester() }
    val typeDigit: (Char) -> Unit = { digit ->
        val text = state.text
        val selection = state.selection
        val insertion = selection.min
        onTextChange(
            text.substring(0, insertion) + digit + text.substring(selection.max),
        )
        onSelectionChange(TextRange(insertion + 1))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            // The T9 IME remaps keypad digits to letters in the IME stage,
            // before Compose's preview dispatch runs, so intercept digits before
            // the soft keyboard sees them. Type the literal digit at the caret
            // on the initial press and consume the key; a held digit consumes
            // without appending. Letters still reach the IME.
            .onPreInterceptKeyBeforeSoftKeyboard { event ->
                val digit = event.key.literalDigit()
                if (digit == null) {
                    false
                } else {
                    if (event.type == KeyEventType.KeyDown &&
                        event.nativeKeyEvent.repeatCount == 0
                    ) {
                        typeDigit(digit)
                    }
                    true
                }
            }
            // Hardware shortcuts are off while renaming, so a raw OK (centre)
            // or Enter key falls through MainActivity to this screen. Take it
            // in preview before the field sees it: the hint bar is not
            // D-pad focusable, so otherwise the advertised OK Save path fails
            // whenever OK arrives as a plain key rather than an IME action.
            .onPreviewKeyEvent { event ->
                val digit = event.key.literalDigit()
                if (digit != null) {
                    if (event.type == KeyEventType.KeyDown &&
                        event.nativeKeyEvent.repeatCount == 0
                    ) {
                        typeDigit(digit)
                    }
                    true
                } else if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        onSave()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        ScreenHeader(
            title = stringResource(R.string.rename_title),
            subtitle = state.installedLabel,
        )
        // The field is the flexible part of this screen, and it is the weighted
        // child for the same reason `SlotPickerContent` weights its list: a
        // Column measures its unweighted children in order, each against what
        // its predecessors left. Nothing here expands, so without this the
        // HintBar is measured against the height the header and the field have
        // already taken — which floats it mid-screen on a tall window and
        // squeezes it to nothing on the short one this screen always has,
        // because it focuses the field on open and the soft keyboard takes the
        // bottom half.
        Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                // Text and caret travel together, so the seeded whole-name
                // selection reaches the field and typing over it replaces it.
                value = TextFieldValue(state.text, state.selection),
                onValueChange = { value ->
                    onTextChange(value.text)
                    onSelectionChange(value.selection)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(fieldFocus),
                singleLine = true,
                label = { Text(stringResource(R.string.rename_field)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
            )
        }
        LaunchedEffect(Unit) {
            fieldFocus.requestFocus()
        }
        // Back belongs to the IME while the field has text: each press erases
        // one character and the launcher never sees the key, so the bar reads
        // Back Erase. Once the field is empty, Back falls through to
        // LauncherRoot's BackHandler as a normal Back, so no Back hint is needed.
        val fieldEmpty = state.text.isEmpty()
        // The bar advertises Back Erase, so tapping that hint must erase too:
        // one press drops the last character and keeps the caret inside what
        // is left.
        val erase: () -> Unit = {
            val erased = state.text.dropLast(1)
            onTextChange(erased)
            onSelectionChange(state.selection.coerceIn(0, erased.length))
        }
        HintBar(
            hints = buildList {
                add(Hint("OK", stringResource(R.string.hint_save), onClick = onSave))
                if (!fieldEmpty) {
                    add(Hint("Back", stringResource(R.string.hint_erase), onClick = erase))
                }
            },
            modifier = Modifier.testTag("rename-hint-bar"),
        )
    }
}
