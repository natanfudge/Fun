package io.github.natanfudge.fn.dagfreeform

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeMeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.toOffset

@Composable
fun <T> DagLayout(
    tree: Tree<T>,
    node: @Composable (T, TreePath, hasContent: Boolean) -> Unit,
    layerSpacing: Dp = Dp.Hairline,
    nodeSpacing: Dp = Dp.Hairline,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    lineColor: Color = Color.Black,
) {
    val layers = tree.collectLayers().distinctByNodeValue()
    val layerByNode = layers
        .mapIndexed { layer, items -> items.map { it.value to layer } }
        .flatten()
        .toMap()

    SubcomposeLayout(modifier) { _ ->
        val layerSpacingPx = layerSpacing.roundToPx()
        val nodeSpacingPx = nodeSpacing.roundToPx()

        val placeablesByLayer = measureNodes(layers, node)
        val height = calculateTreeHeight(placeablesByLayer, layerSpacingPx)
        val width = calculateTreeWidth(placeablesByLayer, nodeSpacingPx)
        val nodePlacements = placeNodes(placeablesByLayer, verticalArrangement, horizontalArrangement, width)

        // For DAGs, node identity for edge mapping is the node value.
        val nodeRects: Map<T, IntRect> = nodePlacements.associate { it.value to it.placement }
        val edges = tree.collectEdges()

        val connections = subcompose(ConnectionsSlot) {
            Canvas(Modifier.fillMaxSize()) {
                edges.forEach { edge ->
                    val parentLayer = layerByNode.getValue(edge.parent)
                    val childLayer = layerByNode.getValue(edge.child)
                    val parentRect = nodeRects[edge.parent] ?: error("Missing placement for parent node")
                    val childRect = nodeRects[edge.child] ?: return@forEach

                    when {
                        parentLayer < childLayer -> drawArrow(parentRect.bottomCenter, childRect.topCenter, lineColor)
                        parentLayer > childLayer -> drawArrow(parentRect.topCenter, childRect.bottomCenter, lineColor)
                        else -> drawCurvedArrow(parentRect, childRect, lineColor)
                    }
                }
            }
        }.map { it.measure(Constraints()) }

        layout(width, height) {
            nodePlacements.forEach { placement ->
                placement.placeable.place(placement.placement.topLeft)
            }
            connections.forEach { it.place(0, 0) }
        }
    }
}

private fun <T> List<List<CollectedVertex<T>>>.distinctByNodeValue(): List<List<CollectedVertex<T>>> {
    val seen = mutableSetOf<T>()
    return map { layer ->
        layer.filter { seen.add(it.value) }
    }.filter { it.isNotEmpty() }
}

private fun DrawScope.drawArrow(
    start: IntOffset,
    end: IntOffset,
    color: Color = Color.Black,
    arrowHeadSize: Float = 10f,
) {
    drawLine(
        color = color,
        start = start.toOffset(),
        end = end.toOffset(),
        strokeWidth = Stroke.HairlineWidth,
    )

    val angle = kotlin.math.atan2(
        (end.y - start.y).toFloat(),
        (end.x - start.x).toFloat(),
    ) * (180f / kotlin.math.PI.toFloat())

    val endOffset = end.toOffset()
    translate(endOffset.x, endOffset.y) {
        rotate(angle) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(-arrowHeadSize, -arrowHeadSize / 2)
                lineTo(-arrowHeadSize, arrowHeadSize / 2)
                close()
            }
            drawPath(path, color)
        }
    }
}

private fun DrawScope.drawCurvedArrow(
    start: IntRect,
    end: IntRect,
    lineColor: Color,
    arrowHeadSize: Float = 10f,
) {
    val startX = start.centerRight.x.toFloat()
    val startY = start.centerRight.y.toFloat()
    val endX = end.centerLeft.x.toFloat()
    val endY = end.centerLeft.y.toFloat()

    val controlX = (startX + endX) / 2
    val controlY = (startY + endY) / 2 + start.height * 2

    drawPath(
        path = Path().apply {
            moveTo(startX, startY)
            quadraticTo(controlX, controlY, endX, endY)
        },
        color = lineColor,
        style = Stroke(Stroke.HairlineWidth),
    )

    val tangentX = endX - controlX
    val tangentY = endY - controlY
    val angle = kotlin.math.atan2(tangentY, tangentX) * (180f / kotlin.math.PI.toFloat())

    translate(endX, endY) {
        rotate(angle) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(-arrowHeadSize, -arrowHeadSize / 2)
                lineTo(-arrowHeadSize, arrowHeadSize / 2)
                close()
            }
            drawPath(path, color = lineColor)
        }
    }
}

private fun <T> SubcomposeMeasureScope.measureNodes(
    layers: List<List<CollectedVertex<T>>>,
    node: @Composable (T, TreePath, hasContent: Boolean) -> Unit,
): List<List<NodeMeasurement<T>>> {
    return layers.map { layer ->
        layer.map { (nodeValue, path, canExpand) ->
            val placeable = subcompose(path) { node(nodeValue, path, canExpand) }
                .singleOrNull()
                ?.measure(Constraints())
                ?: error("Expected exactly one composable representing a DAG node")
            NodeMeasurement(nodeValue, placeable, path)
        }
    }
}

private fun <T> calculateTreeWidth(
    placeablesByLayer: List<List<NodeMeasurement<T>>>,
    nodeSpacingPx: Int,
): Int {
    return placeablesByLayer.maxOf { row ->
        row.sumOf { it.placeable.width } + (nodeSpacingPx * (row.size - 1))
    }
}

private fun <T> calculateTreeHeight(
    placeablesByLayer: List<List<NodeMeasurement<T>>>,
    layerSpacingPx: Int,
): Int {
    return placeablesByLayer.sumOf { row -> row.maxOf { item -> item.placeable.height } } +
        (layerSpacingPx * (placeablesByLayer.size - 1))
}

private data class NodeMeasurement<T>(
    val value: T,
    val placeable: Placeable,
    val path: TreePath,
)

private data class NodePlacement<T>(
    val value: T,
    val placeable: Placeable,
    val placement: IntRect,
    val path: TreePath,
)

private fun <T> SubcomposeMeasureScope.placeNodes(
    placeablesByLayer: List<List<NodeMeasurement<T>>>,
    verticalArrangement: Arrangement.Vertical,
    horizontalArrangement: Arrangement.Horizontal,
    width: Int,
): List<NodePlacement<T>> {
    val yOffsets = IntArray(placeablesByLayer.size)
    with(verticalArrangement) {
        arrange(
            totalSize = Int.MAX_VALUE,
            sizes = placeablesByLayer.map { row -> row.maxOf { it.placeable.height } }.toIntArray(),
            outPositions = yOffsets,
        )
    }

    return placeablesByLayer.flatMapIndexed { rowIndex, row ->
        val xOffsets = IntArray(row.size)
        with(horizontalArrangement) {
            arrange(
                totalSize = width,
                sizes = row.map { it.placeable.width }.toIntArray(),
                layoutDirection = layoutDirection,
                outPositions = xOffsets,
            )
        }
        row.mapIndexed { columnIndex, item ->
            val x = xOffsets[columnIndex]
            val y = yOffsets[rowIndex]
            NodePlacement(
                value = item.value,
                placeable = item.placeable,
                placement = IntRect(x, y, x + item.placeable.width, y + item.placeable.height),
                path = item.path,
            )
        }
    }
}

private object ConnectionsSlot
