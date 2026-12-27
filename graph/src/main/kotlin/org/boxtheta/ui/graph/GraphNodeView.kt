package org.boxtheta.ui.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.Switch
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btOverlayShadow

/** What a node's content slot can read and change. */
@Stable
public interface GraphNodeScope {
    /** The node being drawn. */
    public val node: GraphNode
    /** Its type in the schema, or null if the schema does not know it. */
    public val nodeType: NodeType?
    public val schema: GraphSchema
    /** True when the editor is read-only or disabled: show values, do not offer to change them. */
    public val readOnly: Boolean

    /** Changes value [key] of this node (null removes it): sent as a [GraphEdit.SetNodeValue]. */
    public fun setValue(key: String, value: JsonValue?)

    /**
     * Sends any [edit] (for content that changes more than values, such as adding or renaming this node's ports
     * with [GraphEdit.AddPort], [GraphEdit.RemovePort] and [GraphEdit.SetPort]). Ignored when [readOnly].
     */
    public fun edit(edit: GraphEdit)

    /**
     * Starts a new undo step for the next change (call it when a control of your own content gains focus, as the
     * default fields do): changes of one value merge into one step until then.
     */
    public fun newUndoStep()
}

private class NodeScopeImpl(
    override val node: GraphNode,
    override val nodeType: NodeType?,
    override val schema: GraphSchema,
    override val readOnly: Boolean,
    private val emit: (GraphEdit) -> Unit,
    private val seal: () -> Unit,
) : GraphNodeScope {
    override fun setValue(key: String, value: JsonValue?) {
        if (!readOnly && node.values[key] != value) emit(GraphEdit.SetNodeValue(node.id, key, value))
    }

    override fun edit(edit: GraphEdit) {
        if (!readOnly) emit(edit)
    }

    override fun newUndoStep() = seal()
}

/**
 * The default node content: one control per [NodeField] of the node's type, bound to [GraphNode.values]:
 * `TextField`, `NumberField`, `Switch` or `Select`.
 */
@Composable
public fun GraphNodeScope.GraphNodeFields() {
    val fields = nodeType?.fields ?: return
    // Each visit to a field is one undo step.
    val visit = Modifier.onFocusChanged { if (it.hasFocus) newUndoStep() }
    for (f in fields) {
        val v = node.values[f.key]
        when (f.kind) {
            FieldKind.Text -> TextField(
                f.label, visit.fillMaxWidth(), value = (v as? JsonString)?.value ?: "",
                onChange = { setValue(f.key, JsonString(it)) }, unit = f.unit, readOnly = readOnly,
            )
            FieldKind.Number -> NumberField(
                f.label, visit.fillMaxWidth(), value = (v as? JsonNumber)?.toDouble() ?: f.min ?: 0.0,
                onChange = { d -> setValue(f.key, d?.let { JsonNumber.of(it) }) },
                min = f.min, max = f.max, step = f.step, unit = f.unit, readOnly = readOnly,
            )
            FieldKind.Toggle -> Switch(
                f.label, modifier = visit, checked = (v as? JsonBoolean)?.value ?: false,
                onChange = { setValue(f.key, JsonBoolean(it)) }, enabled = !readOnly,
            )
            FieldKind.Choice -> Select(
                f.label, f.options, visit.fillMaxWidth(), value = (v as? JsonString)?.value ?: f.options.firstOrNull(),
                onChange = { setValue(f.key, JsonString(it)) }, enabled = !readOnly,
            )
        }
    }
}

/** Horizontal room either side of a node's box for its port handles and their rings. */
internal val NodeOverhang = GraphEditorSpec.PortHitSize / 2

/**
 * One node: a `surface-raised` box with a `line` hairline (`line-strong` on hover, a `stroke-bracket` `signal`
 * border when selected), `radius-md`, a `stroke-bracket` accent along its top edge, a header with the title and
 * category, port rows with handles on the edges, and the fields below. Lifted with `shadow-overlay` while dragged.
 */
@Composable
internal fun GraphNodeView(
    node: GraphNode,
    links: NodeLinks?,
    ctl: GraphController,
    readOnly: Boolean,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = Bt.colors
    val id = node.id
    val schema = ctl.schema
    val type = schema.nodeType(node.type)
    val density = LocalDensity.current.density
    val selected by remember(id) { derivedStateOf { id in ctl.selection.nodes } }
    val hovered by remember(id) { derivedStateOf { ctl.hoverNode == id && ctl.drag == null } }
    val cursorHere by remember(id) { derivedStateOf { ctl.focusNode == id && (ctl.canvasFocused || ctl.fieldsFocused) } }
    val lifted by remember(id) { derivedStateOf { (ctl.drag as? GraphDrag.Move)?.ids?.contains(id) == true } }
    val borderColor by animateBtColor(
        when {
            selected -> c.signal
            hovered -> c.lineStrong
            else -> c.line
        },
        label = "graphNodeBorder",
    )
    val borderWidth = if (selected) BtStroke.strokeBracket else BtStroke.strokeHairline
    val accent = c.port(type?.accent ?: PortColorRole.InkMuted)
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val ground = c.surfaceRaised
    val focusRing = Bt.shadows.focusRing
    val portColor = WireColors(c, schema)
    val hasFields = ctl.hasFields(node)
    val scope = remember(node, type, schema, readOnly) { NodeScopeImpl(node, type, schema, readOnly, { ctl.emit(it) }, { ctl.sealHistory() }) }
    val width = ctl.geometry.nodeWidth(node).dp
    val typeTitle = type?.title ?: node.type

    val said = if (node.title == typeTitle) Texts.graph.node.description(title = node.title)
    else Texts.graph.node.typedDescription(title = node.title, type = typeTitle)

    Box(
        modifier
            .onSizeChanged { ctl.sizes.set(id, it.height / density) }
            .semantics {
                contentDescription = said
                links?.description?.takeIf { it.isNotEmpty() }?.let { stateDescription = it }
                this.selected = selected
            }
            .padding(horizontal = NodeOverhang),
    ) {
        Column(
            Modifier
                .width(width)
                .then(if (lifted) Modifier.btOverlayShadow(BtRadius.radiusMd) else Modifier)
                .btFocusRing(cursorHere, radius = BtRadius.radiusMd)
                .background(ground, shape)
                .drawWithContent {
                    drawContent()
                    drawNodeChrome(
                        node, size, ctl, c, portColor, borderColor, borderWidth.toPx(), accent, ground, focusRing,
                    ) { dir, port -> if (dir == PortDirection.Input) links?.connectedInputs?.contains(port) == true else links?.connectedOutputs?.contains(port) == true }
                },
        ) {
            NodeHeader(node.title, type?.category)
            if (node.portRows > 0) {
                Column(Modifier.fillMaxWidth().padding(vertical = GraphEditorSpec.PortsPadding)) {
                    for (row in 0 until node.portRows) {
                        Row(Modifier.fillMaxWidth().height(GraphEditorSpec.PortRowHeight), verticalAlignment = Alignment.CenterVertically) {
                            PortLabel(node, node.inputs.getOrNull(row), PortDirection.Input, links, ctl, schema, Modifier.weight(1f))
                            PortLabel(node, node.outputs.getOrNull(row), PortDirection.Output, links, ctl, schema, Modifier.weight(1f))
                        }
                    }
                }
            }
            if (hasFields) NodeFields(id, ctl, hasRule = true) { (nodeContent ?: { GraphNodeFields() }).invoke(scope) }
        }
    }
}

@Composable
private fun NodeHeader(title: String, category: String?) {
    val c = Bt.colors
    Row(
        Modifier.fillMaxWidth().height(GraphEditorSpec.HeaderHeight).padding(horizontal = BtSpace.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        BtText(
            title,
            Modifier.weight(1f),
            style = Bt.type.code.merge(TextStyle(fontWeight = GraphEditorSpec.TitleWeight)),
            color = c.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (category != null) BtLabel(category, color = c.inkFaint)
    }
}

@Composable
private fun PortLabel(
    node: GraphNode,
    port: GraphPort?,
    direction: PortDirection,
    links: NodeLinks?,
    ctl: GraphController,
    schema: GraphSchema,
    modifier: Modifier,
) {
    if (port == null) {
        Box(modifier)
        return
    }
    val c = Bt.colors
    val key = PortKey(PortRef(node.id, port.id), direction)
    val cursor by remember(key) { derivedStateOf { ctl.cursorPort == key && ctl.canvasFocused } }
    val input = direction == PortDirection.Input
    val typeLabel = schema.portType(port.type).label
    val state = links?.ports?.get(key) ?: Texts.graph.links.notConnected
    val said = if (input) Texts.graph.node.inputPort(label = port.label, type = typeLabel)
    else Texts.graph.node.outputPort(label = port.label, type = typeLabel)
    BtText(
        port.label,
        modifier
            .semantics {
                contentDescription = said
                stateDescription = state
                selected = cursor
            }
            .padding(start = if (input) BtSpace.space3 else BtSpace.space1, end = if (input) BtSpace.space1 else BtSpace.space3),
        style = Bt.type.code.merge(TextStyle(fontSize = GraphEditorSpec.PortLabelFontSize, lineHeight = GraphEditorSpec.PortLabelLineHeight)),
        color = if (cursor) c.ink else c.inkMuted,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (input) TextAlign.Start else TextAlign.End,
    )
}

/**
 * The fields of node [id]: reachable by Tab only while the node is entered (a press inside enters it first), and
 * Tab past the first or last field wraps to the node's ports instead of leaving the node. Presses here never
 * start a node drag.
 */
@Composable
private fun NodeFields(id: String, ctl: GraphController, hasRule: Boolean, content: @Composable () -> Unit) {
    val rule = Bt.colors.line
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { if (hasRule) drawRect(rule, Offset.Zero, Size(size.width, BtStroke.strokeHairline.toPx())) }
            .pointerInput(id) {
                awaitPointerEventScope {
                    while (true) {
                        val early = awaitPointerEvent(PointerEventPass.Initial)
                        if (early.type == PointerEventType.Press) ctl.pointerIntoFields(id)
                        val late = awaitPointerEvent(PointerEventPass.Main)
                        if (late.type == PointerEventType.Press) late.changes.forEach { it.consume() }
                    }
                }
            }
            .focusProperties {
                onExit = {
                    // Only Tab and Shift+Tab are redirected; the canvas taking focus back (Esc, a click) must pass,
                    // or the redirect would cancel its own request forever.
                    val dir = requestedFocusDirection
                    if (ctl.fieldsFocused && (dir == FocusDirection.Next || dir == FocusDirection.Previous)) {
                        val next = dir == FocusDirection.Next
                        cancelFocusChange()
                        ctl.fieldsExit(next)
                        scope.launch { ctl.leaveFields() }
                    }
                }
            }
            .focusGroup()
            .focusProperties { canFocus = ctl.entered && ctl.focusNode == id }
            .padding(start = BtSpace.space3, end = BtSpace.space3, top = BtSpace.space2 + BtStroke.strokeHairline, bottom = BtSpace.space3),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) { content() }
}
