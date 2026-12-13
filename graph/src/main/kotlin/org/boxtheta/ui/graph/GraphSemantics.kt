package org.boxtheta.ui.graph

/**
 * What a node's connections are, in words and as sets: computed once per graph for every node, so a node whose
 * connections did not change is not recomposed after an edit elsewhere.
 */
internal data class NodeLinks(
    val connectedInputs: Set<String>,
    val connectedOutputs: Set<String>,
    /** For the node: "2 of 2 inputs connected; output result to Display.value". */
    val description: String,
    /** For each port (direction, id): "connected to Constant.value" or "not connected". */
    val ports: Map<PortKey, String>,
)

/** [NodeLinks] of every node of [graph], worked out when a node first asks (only composed nodes do). */
internal class GraphLinks(private val graph: Graph) {
    private val cache = HashMap<String, NodeLinks>()

    fun of(id: String): NodeLinks? = cache[id] ?: graph.node(id)?.let { n -> describeLinks(graph, n).also { cache[id] = it } }
}

internal fun describeLinks(graph: Graph): Map<String, NodeLinks> = graph.nodes.associate { it.id to describeLinks(graph, it) }

private fun describeLinks(graph: Graph, n: GraphNode): NodeLinks {
    fun title(id: String) = graph.node(id)?.title ?: id
    fun portLabel(ref: PortRef, d: PortDirection) = "${title(ref.nodeId)}.${graph.port(ref, d)?.label ?: ref.portId}"
    run {
        val ports = LinkedHashMap<PortKey, String>()
        val ins = LinkedHashSet<String>()
        val outs = LinkedHashSet<String>()
        val outParts = ArrayList<String>()
        for (p in n.inputs) {
            val ref = PortRef(n.id, p.id)
            val from = graph.connectionsInto(ref).map { portLabel(it.from, PortDirection.Output) }
            if (from.isNotEmpty()) ins += p.id
            ports[PortKey(ref, PortDirection.Input)] = if (from.isEmpty()) "not connected" else "connected to ${from.joinToString()}"
        }
        for (p in n.outputs) {
            val ref = PortRef(n.id, p.id)
            val to = graph.connectionsFrom(ref).map { portLabel(it.to, PortDirection.Input) }
            if (to.isNotEmpty()) {
                outs += p.id
                outParts += "output ${p.label} to ${to.joinToString()}"
            }
            ports[PortKey(ref, PortDirection.Output)] = if (to.isEmpty()) "not connected" else "connected to ${to.joinToString()}"
        }
        val parts = ArrayList<String>()
        if (n.inputs.isNotEmpty()) parts += "${ins.size} of ${n.inputs.size} ${if (n.inputs.size == 1) "input" else "inputs"} connected"
        parts += outParts
        if (n.outputs.isNotEmpty() && outParts.isEmpty()) parts += "${if (n.outputs.size == 1) "output" else "outputs"} not connected"
        return NodeLinks(ins, outs, parts.joinToString("; "), ports)
    }
}
