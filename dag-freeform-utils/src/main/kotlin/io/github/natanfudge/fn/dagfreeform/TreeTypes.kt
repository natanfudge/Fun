package io.github.natanfudge.fn.dagfreeform

interface Tree<out T> {
    val value: T
    val children: List<Tree<T>>
}

interface CollapsibleTree<T> : Tree<T> {
    /**
     * Whether this node has children, or additional children that are hidden.
     */
    val hasContent: Boolean
}

val <T> Tree<T>.hasContent: Boolean
    get() = if (this is CollapsibleTree<T>) hasContent else children.isNotEmpty()

/**
 * Represents the path from the root to a certain node by child indices.
 */
data class TreePath(val index: Int, val prev: TreePath?) {
    companion object {
        val Root = TreePath(0, null)
    }

    fun createChild(index: Int) = TreePath(index, this)
}

data class Edge<T>(val parent: T, val child: T)

data class CollectedVertex<T>(val value: T, val path: TreePath, val hasContent: Boolean)

/**
 * Returns all nodes of the tree, by layer, and the path to each node.
 */
fun <T> Tree<T>.collectLayers(): List<List<CollectedVertex<T>>> {
    var row = listOf(this to TreePath.Root)
    val result = mutableListOf<List<CollectedVertex<T>>>()
    while (row.isNotEmpty()) {
        result.add(
            row.map { (node, path) ->
                CollectedVertex(node.value, path, node.hasContent)
            }
        )
        row = row.flatMap { (layerNode, path) ->
            layerNode.children.mapIndexed { childIndex, child ->
                child to path.createChild(childIndex)
            }
        }
    }
    return result
}

fun <T> Tree<T>.collectEdges(): List<Edge<T>> = buildList {
    visitConnections { parent, child ->
        if (parent != null) {
            add(Edge(parent, child))
        }
    }
}

private fun <T> Tree<T>.visitConnections(visitor: (parent: T?, child: T) -> Unit) {
    visitConnectionsRecur(this, null, visitor)
}

private fun <T> visitConnectionsRecur(node: Tree<T>, parentValue: T?, visitor: (parent: T?, child: T) -> Unit) {
    visitor(parentValue, node.value)
    for (child in node.children) {
        visitConnectionsRecur(child, node.value, visitor)
    }
}
