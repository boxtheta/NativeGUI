package org.boxtheta.ui.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing

/** Words of comment frames. */
internal object GraphFrameText {
    val UNTITLED: String get() = Texts.graph.frame.untitled
    val TITLE_FIELD: String get() = Texts.graph.frame.titleField
}

/**
 * One comment frame at its world size: a `surface` plane with a `line-strong` hairline (`signal` at
 * `stroke-bracket` when selected), `radius-md`, and a title strip ruled off by a hairline with the title in the
 * `code` face at weight 600 in `ink-muted`. While renamed, the title is a text field: Enter keeps the new title,
 * Esc drops it, leaving the field keeps it.
 */
@Composable
internal fun GraphFrameView(frame: GraphFrame, ctl: GraphController, modifier: Modifier) {
    val c = Bt.colors
    val id = frame.id
    val selected by remember(id) { derivedStateOf { id in ctl.selection.frames } }
    val cursor by remember(id) { derivedStateOf { ctl.focusFrame == id && ctl.canvasFocused } }
    val editing = ctl.editingFrame == id
    val border by animateBtColor(if (selected) c.signal else c.lineStrong, label = "graphFrameBorder")
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val title = frame.title.ifEmpty { GraphFrameText.UNTITLED }
    val style = Bt.type.code.merge(TextStyle(fontWeight = GraphEditorSpec.TitleWeight))
    val rule = c.line
    val said = Texts.graph.frame.description(title = title)
    Box(
        modifier
            .semantics {
                contentDescription = said
                this.selected = selected
            }
            .btFocusRing(cursor, radius = BtRadius.radiusMd)
            .background(c.surface, shape)
            .border(if (selected) BtStroke.strokeBracket else BtStroke.strokeHairline, border, shape),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(GraphEditorSpec.FrameHeaderHeight)
                    .drawBehind {
                        val hair = BtStroke.strokeHairline.toPx()
                        drawRect(rule, Offset(0f, size.height - hair), Size(size.width, hair))
                    }
                    .padding(horizontal = BtSpace.space3),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (editing) {
                    FrameTitleField(frame, ctl, style)
                } else {
                    BtText(title, style = style, color = c.inkMuted, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FrameTitleField(frame: GraphFrame, ctl: GraphController, style: TextStyle) {
    val c = Bt.colors
    var value by remember { mutableStateOf(TextFieldValue(frame.title, TextRange(0, frame.title.length))) }
    val requester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // The field may attach a frame after it is composed.
        repeat(FOCUS_ATTEMPTS) {
            if (runCatching { requester.requestFocus() }.isSuccess && hadFocus) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    val fieldLabel = GraphFrameText.TITLE_FIELD
    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(handleColor = c.signal, backgroundColor = c.signalSoft)) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(requester)
                .semantics { contentDescription = fieldLabel }
                .onFocusChanged { s ->
                    if (s.isFocused) hadFocus = true
                    // Leaving the field keeps what was typed.
                    if (hadFocus && !s.isFocused) ctl.finishRename(frame.id, value.text)
                }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.Enter, Key.NumPadEnter -> { ctl.finishRename(frame.id, value.text); true }
                        Key.Escape -> { ctl.finishRename(frame.id, null); true }
                        else -> false
                    }
                },
            textStyle = style.merge(TextStyle(color = c.ink)),
            singleLine = true,
            cursorBrush = SolidColor(c.ink),
        )
    }
}

/** Frames a text field tries to take focus in after it appears. */
private const val FOCUS_ATTEMPTS = 4
