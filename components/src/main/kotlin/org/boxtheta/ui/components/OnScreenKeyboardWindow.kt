package org.boxtheta.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import org.boxtheta.ui.components.primitives.ModalOverlay
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBt
import java.awt.GraphicsEnvironment

// On-screen keyboards, part 4 of 4: the keyboard windows, and the opt-in that lets the library's fields open them.

/**
 * A numeric keyboard in its own window, titled [title] (the label of the value being edited): a
 * [NumericKeypadPanel] holding [value], checked against [options]. Shown while [open]. "Use value" calls
 * [onConfirm]; Cancel, Esc and closing the window call [onCancel]. The owner hides the window by setting
 * [open] false in both.
 *
 * It is a [BtDialogWindow] owned by the calling window (so it stays above it and focus returns to it on
 * close). It does not block its owner: the owner window keeps taking input and keeps updating while the
 * keyboard is open, as an HMI screen must; pass [modal] true for a keyboard the user has to answer first.
 * Native frame on macOS, the library's title bar with a close button on Windows and Linux), not
 * resizable, sized to its content and placed at the bottom centre of the owner window (of the screen without one); a move is kept while it is open. Its input box has focus on open. The window is
 * a new composition: the caller's theme (dark, reduced motion) is applied to it again. Nothing is shown in a
 * headless JVM.
 */
@Composable
public fun NumericKeypadWindow(
    open: Boolean,
    title: String,
    value: Double?,
    onConfirm: (Double?) -> Unit,
    onCancel: () -> Unit,
    options: NumericEntryOptions = NumericEntryOptions(),
    layout: KeyboardLayout = KeyboardLayouts.Numeric,
    modal: Boolean = false,
) {
    KeyboardWindow(open, title, onCancel, modal) {
        NumericKeypadPanel(value, onConfirm, onCancel, title = title, options = options, layout = layout, autoFocus = true, showTitle = false)
    }
}

/**
 * A text keyboard in its own window, titled [title]: a [TextKeyboardPanel] holding [value] with [options].
 * "Use text" calls [onConfirm]; Cancel, Esc and closing the window call [onCancel]. A password starts masked
 * each time the window opens (see [TextKeyboardPanel] for Show / Hide and the brief reveal). Otherwise as
 * [NumericKeypadWindow].
 */
@Composable
public fun TextKeyboardWindow(
    open: Boolean,
    title: String,
    value: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    options: TextEntryOptions = TextEntryOptions(),
    layout: KeyboardLayout = KeyboardLayouts.Qwerty,
    modal: Boolean = false,
) {
    KeyboardWindow(open, title, onCancel, modal) {
        TextKeyboardPanel(value, onConfirm, onCancel, title = title, options = options, layout = layout, autoFocus = true, showTitle = false)
    }
}

/** The window both keyboards share (see [NumericKeypadWindow]). */
@Composable
private fun KeyboardWindow(open: Boolean, title: String, onCancel: () -> Unit, modal: Boolean, content: @Composable () -> Unit) {
    if (!open || GraphicsEnvironment.isHeadless()) return
    val theme = LocalBt.current // the caller's theme; the window is a new composition root
    val currentOnCancel by rememberUpdatedState(onCancel)
    // Remembered while open: a new window starts at the default place again.
    val state = rememberDialogState(position = WindowPosition.Aligned(Alignment.BottomCenter), size = DpSize.Unspecified)
    BtDialogWindow(
        onCloseRequest = { currentOnCancel() },
        state = state,
        title = title,
        dark = theme.isDark,
        reducedMotion = theme.reducedMotion,
        resizable = false,
        modal = modal,
        onPreviewKeyEvent = { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                currentOnCancel()
                true
            } else {
                false
            }
        },
    ) {
        val margin = BtSpace.space4
        LaunchedEffect(Unit) {
            withFrameNanos { } // sized to the content by now
            val owner = window.owner ?: return@LaunchedEffect
            if (!owner.isShowing) return@LaunchedEffect
            val b = owner.bounds
            val screen = owner.graphicsConfiguration.bounds
            val x = (b.x + (b.width - window.width) / 2).coerceIn(screen.x, maxOf(screen.x, screen.x + screen.width - window.width))
            val y = (b.y + b.height - window.height - margin.value.toInt()).coerceIn(screen.y, maxOf(screen.y, screen.y + screen.height - window.height))
            window.setLocation(x, y)
        }
        content()
    }
}

/** A request to edit a value on an on-screen keyboard, as the library's fields make it (see [OnScreenKeyboardProvider]). */
@Immutable
public sealed interface OnScreenKeyboardRequest {
    /** The label of the value being edited (the window's title). */
    public val title: String

    /** Edit a number: [value] checked against [options]; [onConfirm] gets the result. */
    public data class Numeric(
        override val title: String,
        val value: Double?,
        val options: NumericEntryOptions,
        val onConfirm: (Double?) -> Unit,
    ) : OnScreenKeyboardRequest

    /** Edit text: [value] with [options]; [onConfirm] gets the result. */
    public data class Text(
        override val title: String,
        val value: String,
        val options: TextEntryOptions,
        val onConfirm: (String) -> Unit,
    ) : OnScreenKeyboardRequest
}

/** Opens an on-screen keyboard for a [OnScreenKeyboardRequest]. Cancelling simply never calls its `onConfirm`. */
public fun interface OnScreenKeyboard {
    public fun open(request: OnScreenKeyboardRequest)
}

/** What [OnScreenKeyboardProvider] does with a tap on another field while a keyboard is already open. */
public enum class OnScreenKeyboardWhileOpen {
    /** The tap opens nothing: the open keyboard stays with its field until it is confirmed or cancelled. */
    Ignore,

    /** The keyboard moves to the tapped field; what was typed for the first field is dropped. */
    Replace,
}

/**
 * The on-screen keyboard the library's TextField, NumberField, Textarea and SearchField open when tapped, or
 * null (the default): no keyboard, and the fields behave exactly as without this feature.
 * [OnScreenKeyboardProvider] provides one; a test or an application can provide its own.
 */
public val LocalOnScreenKeyboard: ProvidableCompositionLocal<OnScreenKeyboard?> = staticCompositionLocalOf { null }

/**
 * Opt-in on-screen keyboards for an HMI application: put it at the root of a window's content. While [enabled],
 * a tap (touch, pen or mouse: AWT delivers most touch screens as a mouse) on an editable TextField, SearchField,
 * Textarea or NumberField opens the fitting keyboard window ([NumericKeypadWindow] with [numericLayout] for a
 * NumberField, [TextKeyboardWindow] with [textLayout] otherwise), titled with the field's label and holding its
 * value; "Use value" writes the result back through the field's normal `onChange`, Cancel changes nothing.
 * The keyboard window does not block this window: it keeps taking input and updating. [whileOpen] says what a
 * tap on another field does while a keyboard is open: nothing (the default, so a stray tap cannot lose what the
 * operator typed), or move the keyboard to that field.
 * Focus moves by keyboard (Tab) open nothing, and a hardware keyboard keeps working in the fields.
 *
 * With [overlay] the same panel opens inside this window instead, in a modal layer ([ModalOverlay]: scrim, Esc
 * and Cancel cancel) at its bottom centre, with the field's label as the panel's title. Use it where a second
 * window cannot be used: under the kiosk compositor cage, an XWayland window it does not maximise gets no pointer
 * input (see OnScreenKeyboard.md).
 */
@Composable
public fun OnScreenKeyboardProvider(
    enabled: Boolean = true,
    textLayout: KeyboardLayout = KeyboardLayouts.Qwerty,
    numericLayout: KeyboardLayout = KeyboardLayouts.Numeric,
    overlay: Boolean = false,
    whileOpen: OnScreenKeyboardWhileOpen = OnScreenKeyboardWhileOpen.Ignore,
    content: @Composable () -> Unit,
) {
    var request by remember { mutableStateOf<OnScreenKeyboardRequest?>(null) }
    val currentWhileOpen by rememberUpdatedState(whileOpen)
    val keyboard = remember {
        OnScreenKeyboard { if (request == null || currentWhileOpen == OnScreenKeyboardWhileOpen.Replace) request = it }
    }
    CompositionLocalProvider(LocalOnScreenKeyboard provides if (enabled) keyboard else null, content = content)
    val cancel = { request = null }
    when (val r = request) {
        is OnScreenKeyboardRequest.Numeric -> if (overlay) {
            KeyboardOverlay(r.title, cancel) {
                NumericKeypadPanel(r.value, { request = null; r.onConfirm(it) }, cancel, title = r.title, options = r.options, layout = numericLayout, autoFocus = true)
            }
        } else {
            // One window for the request: not modal, so with OnScreenKeyboardWhileOpen.Replace a tap on another
            // field makes a new request, and the panel starts again for it (key) in the window already there.
            KeyboardWindow(open = true, title = r.title, onCancel = cancel, modal = false) {
                key(r) {
                    NumericKeypadPanel(r.value, { request = null; r.onConfirm(it) }, cancel, title = r.title, options = r.options, layout = numericLayout, autoFocus = true, showTitle = false)
                }
            }
        }
        is OnScreenKeyboardRequest.Text -> if (overlay) {
            KeyboardOverlay(r.title, cancel) {
                TextKeyboardPanel(r.value, { request = null; r.onConfirm(it) }, cancel, title = r.title, options = r.options, layout = textLayout, autoFocus = true)
            }
        } else {
            KeyboardWindow(open = true, title = r.title, onCancel = cancel, modal = false) {
                key(r) {
                    TextKeyboardPanel(r.value, { request = null; r.onConfirm(it) }, cancel, title = r.title, options = r.options, layout = textLayout, autoFocus = true, showTitle = false)
                }
            }
        }
        null -> {}
    }
}

/** [OnScreenKeyboardProvider]'s `overlay`: [panel] on an overlay surface at the bottom centre of a modal layer over the window. */
@Composable
private fun KeyboardOverlay(title: String, onCancel: () -> Unit, panel: @Composable () -> Unit) {
    val shape = RoundedCornerShape(BtRadius.radiusLg)
    ModalOverlay(
        open = true,
        onDismissRequest = { onCancel() },
        modifier = Modifier.padding(BtSpace.space4),
        dismissOnScrimClick = false,
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .btOverlayEnter()
                .btOverlaySurface(BtRadius.radiusLg)
                .clip(shape)
                .semantics {
                    paneTitle = title
                    dialog()
                },
        ) { panel() }
    }
}

/**
 * For the library's fields: when an [OnScreenKeyboard] is provided and [active] (the field is enabled and not
 * read-only), a tap on this element opens it with [request]. The tap is only observed, so the field still takes
 * focus and places its caret. Without a keyboard this returns the modifier unchanged.
 */
@Composable
internal fun Modifier.onScreenKeyboardTap(active: Boolean, request: () -> OnScreenKeyboardRequest): Modifier {
    val keyboard = LocalOnScreenKeyboard.current
    if (keyboard == null || !active) return this
    val latest by rememberUpdatedState(request)
    return pointerInput(keyboard) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) keyboard.open(latest())
        }
    }
}
