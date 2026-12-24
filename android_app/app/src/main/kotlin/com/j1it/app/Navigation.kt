package com.j1it.app

import androidx.compose.runtime.Composable
import com.j1it.app.ui.wheel.WheelScreen

@Composable
fun MainNavigation(
  sharedLink: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
) {
  WheelScreen(
    sharedLink = sharedLink,
    onSharedLinkConsumed = onSharedLinkConsumed,
  )
}
