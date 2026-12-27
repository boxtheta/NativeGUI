package org.boxtheta.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.theme.BtLanguage
import java.util.concurrent.ConcurrentHashMap

// On-screen keyboards, part 1 of 4: what a key does (KeyboardAction), layouts as data (KeyboardLayout,
// KeyboardLayouts) and the edit a key makes to a text value (applyKeyboardAction). The keys themselves are in
// OnScreenKeyboardKeys.kt, the editor panels in OnScreenKeyboardPanel.kt, the windows and the field opt-in in
// OnScreenKeyboardWindow.kt. Spec: components/OnScreenKeyboard.md.

/** What a key of an on-screen keyboard asks for. [NumericKeypad] and [TextKeyboard] report these through `onKey`. */
public sealed interface KeyboardAction {
    /** Type [text] at the caret, replacing the selection. */
    public data class Insert(val text: String) : KeyboardAction

    /** Delete the selection, or the character before the caret. */
    public data object Backspace : KeyboardAction

    /** Enter: submit, or a line break in multi-line text. */
    public data object Enter : KeyboardAction

    /** Move the caret [delta] characters (negative: left, which in a text that runs from right to left is on). */
    public data class MoveCaret(val delta: Int) : KeyboardAction

    /** Empty the value. */
    public data object Clear : KeyboardAction

    /** Show a masked password, or mask it again (the Show / Hide key of a password editor). */
    public data object ToggleMask : KeyboardAction
}

/** What pressing a [KeyboardKey] does. */
@Immutable
public sealed interface KeyboardKeyKind {
    /** Types [output]; with Shift or Caps Lock on, [shiftedOutput] (default: [output] in upper case). */
    public data class Text(val output: String, val shiftedOutput: String? = null) : KeyboardKeyKind

    /** [KeyboardAction.Backspace]; repeats while held. */
    public data object Backspace : KeyboardKeyKind

    /** [KeyboardAction.Clear]. */
    public data object Clear : KeyboardKeyKind

    /** [KeyboardAction.Enter]. */
    public data object Enter : KeyboardKeyKind

    /** [KeyboardAction.MoveCaret] by −1; repeats while held. */
    public data object CaretLeft : KeyboardKeyKind

    /** [KeyboardAction.MoveCaret] by +1; repeats while held. */
    public data object CaretRight : KeyboardKeyKind

    /**
     * [KeyboardAction.ToggleMask]: the Show / Hide key of a password. Drawn only when the keyboard is told the
     * text is a password (`masked` on [TextKeyboard] not null); otherwise left out, and its weight goes to the
     * widest key of its row (the space bar in the shipped layouts). While the text is masked the key shows its
     * [KeyboardKey.label] and [KeyboardKey.name] ("Show", "Show password"); while it is shown, [unmaskedLabel]
     * and [unmaskedName].
     */
    public data class ToggleMask(
        val unmaskedLabel: String = Texts.keyboard.hideKey,
        val unmaskedName: String = Texts.keyboard.hidePasswordName,
    ) : KeyboardKeyKind

    /** Shift for the next character; a double tap or a long press locks it (Caps Lock). Reports no action. */
    public data object Shift : KeyboardKeyKind

    /** Shows the layer named [layer] of the layout (e.g. numbers and symbols). Reports no action. */
    public data class Layer(val layer: String) : KeyboardKeyKind
}

/**
 * One key: the [label] drawn on it, what it does ([kind]), its width as a share of its row ([weight], 1 is
 * one standard key) and the [name] assistive technology and UI tests know it by (default: [label]).
 */
@Immutable
public data class KeyboardKey(
    val label: String,
    val kind: KeyboardKeyKind = KeyboardKeyKind.Text(label),
    val weight: Float = 1f,
    val name: String = label,
) {
    init {
        require(weight > 0f) { "weight must be positive, was $weight" }
    }
}

/** One layer of a layout: rows of keys, top to bottom. */
@Immutable
public data class KeyboardLayer(val name: String, val rows: List<List<KeyboardKey>>)

/**
 * A keyboard layout as data: its [layers] (the first is shown first) and a [name]. Another layout (AZERTY,
 * QWERTZ, a hex pad) is another value of this class; see [KeyboardLayouts].
 */
@Immutable
public data class KeyboardLayout(val name: String, val layers: List<KeyboardLayer>) {
    init {
        require(layers.isNotEmpty()) { "a layout needs at least one layer" }
        val names = layers.map { it.name }
        require(names.toSet().size == names.size) { "layer names must be unique: $names" }
        layers.forEach { layer ->
            layer.rows.flatten().map { it.kind }.filterIsInstance<KeyboardKeyKind.Layer>().forEach { k ->
                require(k.layer in names) { "key in layer ${layer.name} switches to unknown layer ${k.layer}" }
            }
        }
    }

    /** The layer named [name], or the first layer. */
    public fun layer(name: String): KeyboardLayer = layers.firstOrNull { it.name == name } ?: layers.first()
}

/**
 * The layouts the library ships. Their keys' words ("Backspace", "Decimal point") are those of [BtLanguage.current] when
 * a layout is asked for, so ask for it where it is shown: one that is kept keeps its words.
 */
public object KeyboardLayouts {
    private fun chars(s: String) = s.map { KeyboardKey(it.toString()) }
    private val backspace get() = KeyboardKey(Texts.keyboard.backspaceKey, KeyboardKeyKind.Backspace)
    private val clear get() = KeyboardKey(Texts.keyboard.clearKey, KeyboardKeyKind.Clear)
    private val left get() = KeyboardKey("←", KeyboardKeyKind.CaretLeft, name = Texts.keyboard.caretLeftName)
    private val right get() = KeyboardKey("→", KeyboardKeyKind.CaretRight, name = Texts.keyboard.caretRightName)
    private val space get() = KeyboardKey("", KeyboardKeyKind.Text(" ", " "), weight = 4f, name = Texts.keyboard.spaceName)
    private val enter get() = KeyboardKey(Texts.keyboard.enterKey, KeyboardKeyKind.Enter, weight = 1.5f)
    private val toggleMask
        get() = KeyboardKey(Texts.keyboard.showKey, KeyboardKeyKind.ToggleMask(), weight = 1.25f, name = Texts.keyboard.showPasswordName)
    private val shift get() = KeyboardKey(Texts.keyboard.shiftKey, KeyboardKeyKind.Shift, weight = 1.5f)

    /** Each layout made once for a language, so that it is the same object as long as the language stays. */
    private val kept = ConcurrentHashMap<String, KeyboardLayout>()

    private fun made(layout: String, make: () -> KeyboardLayout): KeyboardLayout = kept.getOrPut("${BtLanguage.current} $layout", make)

    /** The name of the letters layer of the text layouts. */
    public const val LETTERS: String = "letters"

    /** The name of the numbers-and-symbols layer of the text layouts. */
    public const val SYMBOLS: String = "symbols"

    private fun text(name: String, letterRows: List<String>): KeyboardLayout {
        val (r1, r2, r3) = letterRows
        val toSymbols = KeyboardKey("123", KeyboardKeyKind.Layer(SYMBOLS), weight = 1.5f, name = Texts.keyboard.numbersName)
        val toLetters = KeyboardKey("ABC", KeyboardKeyKind.Layer(LETTERS), weight = 1.5f, name = Texts.keyboard.lettersName)
        val bottom = { layerKey: KeyboardKey -> listOf(layerKey, left, space, right, enter, toggleMask) }
        return KeyboardLayout(
            name,
            listOf(
                KeyboardLayer(LETTERS, listOf(chars(r1), chars(r2), listOf(shift) + chars(r3) + backspace.copy(weight = 1.5f), bottom(toSymbols))),
                KeyboardLayer(
                    SYMBOLS,
                    listOf(
                        chars("1234567890"),
                        chars("-/:;()\$&@\""),
                        chars(".,?!'_=+#%") + backspace.copy(weight = 1.5f),
                        bottom(toLetters),
                    ),
                ),
            ),
        )
    }

    /** English QWERTY letters, with a numbers-and-symbols layer. */
    public val Qwerty: KeyboardLayout get() = made("QWERTY") { text("QWERTY", listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")) }

    /** German QWERTZ letters (with ü, ö, ä), with the same numbers-and-symbols layer. */
    public val Qwertz: KeyboardLayout get() = made("QWERTZ") { text("QWERTZ", listOf("qwertzuiopü", "asdfghjklöä", "yxcvbnm")) }

    /**
     * The default numeric pad, after the user's reference pad: calculator order, Backspace and Clear on the
     * right, `e` for scientific notation, and separate − and + keys that type the character (for exponents
     * such as 1.2e-3).
     */
    /** The right-hand column of the numeric pads is wider, so "Backspace" has room around it. */
    private const val PAD_ACTION_WEIGHT = 1.5f

    public val Numeric: KeyboardLayout
        get() = made("Numeric") {
            KeyboardLayout(
                "Numeric",
                listOf(
                    KeyboardLayer(
                        "numeric",
                        listOf(
                            chars("789") + backspace.copy(weight = PAD_ACTION_WEIGHT),
                            chars("456") + clear.copy(weight = PAD_ACTION_WEIGHT),
                            chars("123") + KeyboardKey("e", weight = PAD_ACTION_WEIGHT, name = Texts.keyboard.exponentName),
                            listOf(
                                KeyboardKey("-", name = Texts.keyboard.minusName),
                                KeyboardKey("0"),
                                KeyboardKey(".", name = Texts.keyboard.decimalPointName),
                                KeyboardKey("+", weight = PAD_ACTION_WEIGHT, name = Texts.keyboard.plusName),
                            ),
                        ),
                    ),
                ),
            )
        }

    /** A pad for whole numbers: no decimal point, no exponent. */
    public val Integer: KeyboardLayout
        get() = made("Integer") {
            KeyboardLayout(
                "Integer",
                listOf(
                    KeyboardLayer(
                        "integer",
                        listOf(
                            chars("789") + backspace.copy(weight = PAD_ACTION_WEIGHT),
                            chars("456") + clear.copy(weight = PAD_ACTION_WEIGHT),
                            chars("123") + KeyboardKey("-", weight = PAD_ACTION_WEIGHT, name = Texts.keyboard.minusName),
                            listOf(KeyboardKey("0", weight = 3f + PAD_ACTION_WEIGHT)),
                        ),
                    ),
                ),
            )
        }
}

/**
 * This value after [action], as a text field edits: [KeyboardAction.Insert] replaces the selection and is cut
 * to what fits in [maxLength]; [KeyboardAction.Backspace] deletes the selection or the character before the
 * caret (a surrogate pair as one); [KeyboardAction.MoveCaret] collapses a selection to its start or end, else
 * moves the caret; [KeyboardAction.Clear] empties it. [KeyboardAction.Enter] and [KeyboardAction.ToggleMask]
 * change nothing (the owner decides what they mean).
 */
public fun TextFieldValue.applyKeyboardAction(action: KeyboardAction, maxLength: Int? = null): TextFieldValue {
    val start = selection.min
    val end = selection.max
    return when (action) {
        is KeyboardAction.Insert -> {
            val room = if (maxLength == null) Int.MAX_VALUE else (maxLength - (text.length - (end - start))).coerceAtLeast(0)
            var fit = if (action.text.length <= room) action.text else action.text.take(room)
            if (fit.isNotEmpty() && fit.last().isHighSurrogate()) fit = fit.dropLast(1)
            if (fit.isEmpty() && start == end) return this
            TextFieldValue(text.substring(0, start) + fit + text.substring(end), TextRange(start + fit.length))
        }
        KeyboardAction.Backspace -> when {
            start != end -> TextFieldValue(text.removeRange(start, end), TextRange(start))
            start == 0 -> this
            else -> {
                val from = if (start >= 2 && text[start - 1].isLowSurrogate() && text[start - 2].isHighSurrogate()) start - 2 else start - 1
                TextFieldValue(text.removeRange(from, start), TextRange(from))
            }
        }
        is KeyboardAction.MoveCaret -> {
            val delta = action.delta
            val at = when {
                start != end -> if (delta < 0) start else end
                else -> {
                    var i = start
                    repeat(kotlin.math.abs(delta)) {
                        i = if (delta < 0) {
                            if (i >= 2 && text[i - 1].isLowSurrogate() && text[i - 2].isHighSurrogate()) i - 2 else (i - 1).coerceAtLeast(0)
                        } else {
                            if (i + 1 < text.length && text[i].isHighSurrogate() && text[i + 1].isLowSurrogate()) i + 2 else (i + 1).coerceAtMost(text.length)
                        }
                    }
                    i
                }
            }
            copy(selection = TextRange(at))
        }
        KeyboardAction.Clear -> TextFieldValue("")
        KeyboardAction.Enter, KeyboardAction.ToggleMask -> this
    }
}
