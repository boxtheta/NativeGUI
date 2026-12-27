package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

/** Stepper orientations (`index.d.ts` StepperProps.orientation). */
public enum class StepperOrientation { Horizontal, Vertical }

/** The state bundle.js gives a step (`data-state`): before, at or after the current one. */
public enum class StepState { Done, Current, Todo }

/** One step of a [Stepper] (`index.d.ts` StepperProps.steps): its [id], [label] and optional [description]. */
@Immutable
public data class StepperStep(val id: String, val label: String, val description: String? = null)

/** Stepper values bundle.css and bundle.js set without a token. */
internal object StepperSpec {
    /** `.bt-step-mark { width: 20px; height: 20px; font-size: 11px; font-weight: 600 }`. */
    val MarkSize = 20.dp
    val MarkFontSize = 11.sp
    val MarkWeight = FontWeight(600)
    /** `.bt-step[data-state=current] { font-weight: 600 }`. */
    val CurrentWeight = FontWeight(600)
    /** `.bt-step-desc { font-size: 13px; line-height: 18px }` (Public Sans). */
    val DescFontSize = 13.sp
    val DescLineHeight = 18.sp
    /** bundle.js: `aria-label` defaults to "Progress". */
    val DEFAULT_LABEL: String get() = Texts.navigation.stepper.label
    /** bundle.js: the visually hidden `.bt-vh` text after a done step's label. */
    fun doneLabel(label: String): String = Texts.navigation.stepper.done(step = label)
    /** What `aria-current="step"` is announced as. */
    val CURRENT: String get() = Texts.navigation.stepper.currentStep

    /** bundle.js: the index of [current] (a step id) in [steps], or -1. */
    fun indexOf(steps: List<StepperStep>, current: String): Int = steps.indexOfLast { it.id == current }

    /** bundle.js: done before the current index, current at it, todo after it. */
    fun state(index: Int, current: Int): StepState = when {
        index < current -> StepState.Done
        index == current -> StepState.Current
        else -> StepState.Todo
    }
}

/**
 * Where the reader is in a fixed sequence of [steps], as an ordered list named [label]: [current] is the id of the
 * current step. Each step has a numbered square mark and a rule above it ([StepperOrientation.Horizontal], the
 * steps sharing the width) or beside it ([StepperOrientation.Vertical]). Done steps are filled in `ink` and read
 * as done; the current step is `signal`, weight 600 and announced as the current step; steps to come stay
 * `line-strong`. It shows progress and does not navigate: steps are not focusable or clickable. Use it for three
 * to six steps taken in order; for views opened in any order use Tabs, for a running operation [ProgressBar].
 */
@Composable
public fun Stepper(
    steps: List<StepperStep>,
    current: String,
    modifier: Modifier = Modifier,
    orientation: StepperOrientation = StepperOrientation.Horizontal,
    label: String = StepperSpec.DEFAULT_LABEL,
) {
    Stepper(steps, StepperSpec.indexOf(steps, current), modifier, orientation, label)
}

/**
 * A [Stepper] whose [current] step is given by its zero-based index (bundle.js accepts an id or an index). An
 * index past the last step shows every step done; a negative one shows none started.
 */
@Composable
public fun Stepper(
    steps: List<StepperStep>,
    current: Int,
    modifier: Modifier = Modifier,
    orientation: StepperOrientation = StepperOrientation.Horizontal,
    label: String = StepperSpec.DEFAULT_LABEL,
) {
    val vertical = orientation == StepperOrientation.Vertical
    val listSemantics = Modifier.semantics {
        contentDescription = label
        isTraversalGroup = true
        collectionInfo = CollectionInfo(rowCount = if (vertical) steps.size else 1, columnCount = if (vertical) 1 else steps.size)
    }
    if (vertical) {
        // `.bt-stepper-vertical { flex-direction: column; gap: 0 }`
        Column(modifier.btProbe("bt-stepper").then(listSemantics)) {
            steps.forEachIndexed { i, step ->
                key(step.id, i) { Step(step, i, StepperSpec.state(i, current), vertical = true, Modifier.fillMaxWidth()) }
            }
        }
    } else {
        // `.bt-stepper { display: flex; gap: var(--space-2) }`, each step `flex: 1; min-width: 0`.
        Row(
            modifier.btProbe("bt-stepper").fillMaxWidth().height(IntrinsicSize.Min).then(listSemantics),
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        ) {
            steps.forEachIndexed { i, step ->
                key(step.id, i) { Step(step, i, StepperSpec.state(i, current), vertical = false, Modifier.weight(1f)) }
            }
        }
    }
}

/** One `.bt-step`: the rule, the mark and the text, coloured by [state]. */
@Composable
private fun Step(step: StepperStep, index: Int, state: StepState, vertical: Boolean, modifier: Modifier) {
    val c = Bt.colors
    val rule = when (state) {
        StepState.Done -> c.ink
        StepState.Current -> c.signal
        StepState.Todo -> c.lineStrong
    }
    val ink = if (state == StepState.Todo) c.inkMuted else c.ink
    val stroke = BtStroke.strokeBracket
    Row(
        modifier
            .btProbe("bt-step")
            // A horizontal step is as tall as the tallest (`align-items: stretch`).
            .then(if (vertical) Modifier else Modifier.fillMaxHeight())
            .drawBehind {
                val w = stroke.toPx()
                // border-top (horizontal) or border-left (vertical, at the start), `stroke-bracket` wide.
                if (vertical) drawRect(rule, startOffset(0f, w), Size(w, size.height)) else drawRect(rule, size = Size(size.width, w))
            }
            .semantics(mergeDescendants = true) {
                collectionItemInfo = CollectionItemInfo(
                    rowIndex = if (vertical) index else 0, rowSpan = 1,
                    columnIndex = if (vertical) 0 else index, columnSpan = 1,
                )
                if (state == StepState.Current) stateDescription = StepperSpec.CURRENT
            }
            .padding(
                if (vertical) {
                    // `padding: 0 0 var(--space-4) var(--space-3)` inside the 2 px left border.
                    PaddingValues(start = stroke + BtSpace.space3, bottom = BtSpace.space4)
                } else {
                    // `padding-top: var(--space-2)` under the 2 px top border.
                    PaddingValues(top = stroke + BtSpace.space2)
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.Top,
    ) {
        StepMark(index + 1, state)
        Column(Modifier.btProbe("bt-step-text").weight(1f, fill = false).width(IntrinsicSize.Max)) {
            val labelStyle = Bt.type.code.merge(TextStyle(fontWeight = if (state == StepState.Current) StepperSpec.CurrentWeight else null))
            BtText(
                step.label,
                Modifier
                    .btProbe("bt-step-label")
                    .fillMaxWidth()
                    // The label, then the visually hidden " (done)" of a done step.
                    .clearAndSetSemantics { text = AnnotatedString(if (state == StepState.Done) StepperSpec.doneLabel(step.label) else step.label) },
                style = labelStyle,
                color = ink,
            )
            if (step.description != null) {
                BtText(
                    step.description,
                    Modifier.btProbe("bt-step-desc").fillMaxWidth(),
                    style = Bt.type.bodySm.merge(TextStyle(fontSize = StepperSpec.DescFontSize, lineHeight = StepperSpec.DescLineHeight)),
                    color = c.inkFaint,
                )
            }
        }
    }
}

/** `.bt-step-mark`: a 20 px square with the step number, filled `ink` when done, `signal` outline when current. */
@Composable
private fun StepMark(number: Int, state: StepState) {
    val c = Bt.colors
    val border = when (state) {
        StepState.Done -> c.ink
        StepState.Current -> c.signal
        StepState.Todo -> c.lineStrong
    }
    val fg = when (state) {
        StepState.Done -> c.surface
        StepState.Current -> c.signal
        StepState.Todo -> c.inkMuted
    }
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    Box(
        Modifier
            .btProbe("bt-step-mark")
            .size(StepperSpec.MarkSize)
            .background(if (state == StepState.Done) c.ink else Color.Transparent, shape)
            .border(BtStroke.strokeHairline, border, shape)
            .clearAndSetSemantics { }, // aria-hidden
        contentAlignment = Alignment.Center,
    ) {
        val n = number.toString()
        BtText(
            n,
            // The number's 20 px line is centred in the 18 px content box, overflowing it equally.
            Modifier.wrapContentSize(unbounded = true),
            style = Bt.type.data.merge(TextStyle(fontSize = StepperSpec.MarkFontSize, lineHeight = Bt.type.code.lineHeight, fontWeight = StepperSpec.MarkWeight)),
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}
