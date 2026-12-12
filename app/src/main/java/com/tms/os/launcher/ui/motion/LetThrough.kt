package com.tms.os.launcher.ui.motion

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

/**
 * While [active], touches also reach what lies underneath. For a layer that is still fading out:
 * on iOS the next swipe counts at once, it does not have to wait for the last animation.
 */
fun Modifier.letTouchesThrough(active: Boolean): Modifier = then(LetThroughElement(active))

private data class LetThroughElement(val active: Boolean) : ModifierNodeElement<LetThroughNode>() {
    override fun create() = LetThroughNode(active)
    override fun update(node: LetThroughNode) { node.active = active }
    override fun InspectorInfo.inspectableProperties() { name = "letTouchesThrough" }
}

private class LetThroughNode(var active: Boolean) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit
    override fun onCancelPointerInput() = Unit
    override fun sharePointerInputWithSiblings() = active
}
