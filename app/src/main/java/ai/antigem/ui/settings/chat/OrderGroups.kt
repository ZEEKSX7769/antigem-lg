package ai.antigem.ui.settings.chat

import ai.antigem.i18n.L
import ai.antigem.ui.settings.components.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.key.*
import androidx.compose.ui.graphics.vector.ImageVector

internal data class OrderItem(val title: String, val icon: ImageVector, val modifier: Modifier)

@Composable
internal fun OrderGroups(
    shown: List<String>, all: List<String>, minShown: Int, save: (List<String>) -> Unit,
    maxShown: Int = Int.MAX_VALUE,
    item: @Composable (String) -> OrderItem
) {
    val bounds = remember { mutableMapOf<String, Rect>() }
    val commit by rememberUpdatedState(save)
    var focus by remember { mutableStateOf<Pair<String, Int>?>(null) }
    listOf(shown, all - shown.toSet()).forEachIndexed { group, ids ->
        if (ids.isEmpty()) return@forEachIndexed
        val active = group == 0
        if (!active && shown.isNotEmpty()) Spacer(Modifier.height(SettingsGap))
        SettingsGroupLabel(if (active) L.settings.alpha.shown else L.settings.alpha.available)
        SettingsCardRow {
            Column(Modifier.semantics { collectionInfo = CollectionInfo(ids.size, 1) }) {
                ids.forEachIndexed { index, id -> key(id) {
                    val row = item(id)
                    val canToggle = if (active) shown.size > minShown else shown.size < maxShown
                    val requester = remember { FocusRequester() }
                    var delta by remember(shown) { mutableFloatStateOf(0f) }
                    fun move(to: Int): Boolean {
                        if (!active || to == index || to !in shown.indices) return false
                        focus = id to to
                        commit(shown.toMutableList().apply { removeAt(index); add(to, id) })
                        return true
                    }
                    LaunchedEffect(focus, shown) {
                        if (focus == (id to index) && active && shown.size > 1) {
                            withFrameNanos { }
                            requester.requestFocus()
                            focus = null
                        }
                    }
                    val up = L.settings.dialog.moveUp
                    val down = L.settings.dialog.moveDown
                    val position = L.settings.alpha.itemPosition(index + 1, ids.size)
                    val actions = buildList {
                        if (active && index > 0) add(CustomAccessibilityAction(up) { move(index - 1) })
                        if (active && index < shown.lastIndex) add(CustomAccessibilityAction(down) { move(index + 1) })
                    }
                    Column(Modifier.zIndex(if (delta != 0f) 1f else 0f).onGloballyPositioned {
                        bounds[id] = Rect(it.positionInRoot(), androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()))
                    }) {
                        if (index > 0) SettingsRule()
                        Row(row.modifier.fillMaxWidth().graphicsLayer { translationY = delta }.background(settingsCardColor()),
                            verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).settingsFocusRing().semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1); customActions = actions }
                                .toggleable(active, enabled = canToggle, role = Role.Checkbox) { checked ->
                                    commit(if (checked) shown + id else shown - id)
                                }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Checkbox(active, null, enabled = canToggle)
                                Icon(row.icon, null, Modifier.size(24.dp))
                                Text(row.title, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
                            }
                            if (active && shown.size > 1) Icon(Icons.Outlined.DragHandle,
                                L.settings.personal.move + " · " + row.title, Modifier.size(48.dp).focusRequester(requester)
                                    .settingsFocusRing().onKeyEvent {
                                        if (it.type != KeyEventType.KeyDown) false else when (it.key) {
                                            Key.DirectionUp -> move(index - 1)
                                            Key.DirectionDown -> move(index + 1)
                                            else -> false
                                        }
                                    }.semantics { customActions = actions; stateDescription = position }.focusable()
                                    .pointerInput(shown, id) {
                                        detectDragGestures(onDragCancel = { delta = 0f }, onDragEnd = {
                                            val center = bounds[id]?.center?.y
                                            if (center != null) move(shown.count { other ->
                                                other != id && (bounds[other]?.center?.y ?: Float.MAX_VALUE) < center + delta
                                            })
                                            delta = 0f
                                        }) { change, drag ->
                                            change.consume()
                                            val here = bounds[id] ?: return@detectDragGestures
                                            delta = (delta + drag.y).coerceIn(
                                                minOf(0f, (bounds[shown.first()]?.top ?: here.top) - here.top),
                                                maxOf(0f, (bounds[shown.last()]?.bottom ?: here.bottom) - here.bottom))
                                        }
                                    }.padding(12.dp))
                        }
                    }
                } }
            }
        }
    }
}
