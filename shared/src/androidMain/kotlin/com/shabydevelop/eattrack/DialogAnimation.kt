package com.shabydevelop.eattrack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

@Composable
internal actual fun DisableDialogWindowAnimation() {
    val view = LocalView.current
    SideEffect {
        var parent = view.parent
        while (parent != null && parent !is DialogWindowProvider) {
            parent = parent.parent
        }
        (parent as? DialogWindowProvider)?.window?.setWindowAnimations(0)
    }
}
