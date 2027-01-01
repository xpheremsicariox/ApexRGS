package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.lib.library.SystemID

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.fileDrop(
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
    system: SystemID? = null,
): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return this
    val context = LocalContext.current
    val activity =
        remember(context) {
            generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>()
                .firstOrNull()
        } ?: return this
    var hovering by remember(system) { mutableStateOf(false) }
    val target =
        remember(activity, viewModel, system) {
            object : DragAndDropTarget {
                override fun onEntered(event: DragAndDropEvent) {
                    hovering = true
                }

                override fun onExited(event: DragAndDropEvent) {
                    hovering = false
                }

                override fun onEnded(event: DragAndDropEvent) {
                    hovering = false
                }

                override fun onDrop(event: DragAndDropEvent): Boolean {
                    hovering = false
                    val drag = event.toAndroidDragEvent()
                    val clip = drag.clipData ?: return false
                    val uris =
                        (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                            .filter { it.scheme == "content" }.distinct()
                    if (uris.isEmpty()) return false
                    val grant = activity.requestDragAndDropPermissions(drag)
                    return viewModel.importDrop(activity.applicationContext, system, uris) { grant?.release() }
                }
            }
        }
    val highlight =
        if (hovering) {
            Modifier.border(
                2.dp,
                MaterialTheme.colorScheme.primary,
                MaterialTheme.shapes.medium,
            )
        } else {
            Modifier
        }
    return then(highlight).dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target)
}
