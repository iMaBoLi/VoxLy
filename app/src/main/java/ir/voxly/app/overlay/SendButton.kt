package ir.voxly.app.overlay

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

private val names = setOf("send", "send message", "send sms", "ارسال", "ارسال پیام", "فرستادن", "submit")

private fun looksLikeSend(node: AccessibilityNodeInfo): Boolean {
    val said = (node.contentDescription ?: node.text)?.toString()?.trim()?.lowercase()
    if (said in names) return true
    val id = node.viewIdResourceName?.substringAfterLast('/')?.lowercase() ?: return false
    return id == "send" || id.endsWith("_send") || id.startsWith("send_button") || id.endsWith("button_send")
}

/**
 * Taps the app's own send button: the one named "send" that sits closest to the message box, so a "Send"
 * elsewhere on the screen (sharing a post, say) is not taken for it. False when there is none.
 */
fun tapSend(root: AccessibilityNodeInfo, field: AccessibilityNodeInfo): Boolean {
    val box = Rect().also(field::getBoundsInScreen)
    var best: AccessibilityNodeInfo? = null
    var distance = Int.MAX_VALUE
    val queue = ArrayDeque(listOf(root))
    var seen = 0
    while (queue.isNotEmpty() && seen++ < 1500) {
        val node = queue.removeFirst()
        for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        if (node == field || !node.isVisibleToUser || !node.isEnabled || !looksLikeSend(node)) continue
        val at = Rect().also(node::getBoundsInScreen)
        val gap = abs(at.centerY() - box.centerY())
        // More than about two box heights away is not this box's button.
        if (gap < distance && gap <= maxOf(box.height() * 2, 250)) {
            best = node
            distance = gap
        }
    }
    var target = best
    while (target != null && !target.isClickable) target = target.parent
    return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
}
