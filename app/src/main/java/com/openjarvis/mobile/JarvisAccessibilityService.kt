package com.openjarvis.mobile

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque

/**
 * User-enabled accessibility bridge.
 * Screen text is read only on an explicit local user command and is never uploaded by this service.
 * Sensitive/editable subtrees are excluded; traversal is bounded.
 */
class JarvisAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: JarvisAccessibilityService? = null

        fun performGlobalAction(action: Int): Boolean =
            instance?.performGlobalAction(action) ?: false

        fun isEnabled(): Boolean = instance != null

        /** Click only an exact, visible confirmation/cancel button requested by the user. */
        fun clickVisibleChoice(accept: Boolean): Boolean {
            val service = instance ?: return false
            val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return false
            val wanted = if (accept) setOf("принять", "подтвердить") else setOf("отменить", "отмена")
            val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            queue.add(root to 0)
            var visited = 0
            while (queue.isNotEmpty() && visited < 80) {
                val (node, depth) = queue.removeFirst()
                visited++
                if (depth > 6 || node.isPassword || node.isEditable) continue
                val label = sequenceOf(node.text?.toString(), node.contentDescription?.toString())
                    .filterNotNull().map { it.trim().lowercase(java.util.Locale.ROOT) }
                    .firstOrNull { it in wanted }
                if (label != null) {
                    var target: AccessibilityNodeInfo? = node
                    var hops = 0
                    while (target != null && hops < 5) {
                        val current = target
                        if (current.isClickable && current.isEnabled) {
                            if (runCatching { current.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) {
                                return true
                            }
                        }
                        target = current.parent
                        hops++
                    }
                }
                for (i in 0 until minOf(node.childCount, 20)) {
                    val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                    queue.add(child to depth + 1)
                }
            }
            return false
        }

        /** Returns a bounded, local-only snapshot. Password and editable fields are never read. */
        fun readVisibleScreen(): String {
            val service = instance ?: return "Служба специальных возможностей Jarvis не включена."
            val root = runCatching { service.rootInActiveWindow }.getOrNull()
                ?: return "Не удалось получить содержимое текущего экрана."
            val lines = ArrayList<String>()
            val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            queue.add(root to 0)
            var visited = 0
            while (queue.isNotEmpty() && visited < 80 && lines.size < 24) {
                val (node, depth) = queue.removeFirst()
                visited++
                if (depth > 6 || node.isPassword || node.isEditable) continue
                val raw = sequenceOf(
                    node.text?.toString(),
                    node.contentDescription?.toString()
                ).filterNotNull().map { it.trim() }
                    .firstOrNull { it.isNotBlank() }
                if (raw != null) {
                    val safe = raw.replace(Regex("\\s+"), " ").take(120)
                    if (safe !in lines) lines.add(safe)
                }
                for (i in 0 until minOf(node.childCount, 20)) {
                    val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                    queue.add(child to depth + 1)
                }
            }
            return if (lines.isEmpty()) {
                "На экране нет доступного для чтения текста. Поля ввода и конфиденциальные области пропущены."
            } else {
                "Текст на экране (локальное чтение):\n" + lines.joinToString("\n")
            }
        }
    }
}
