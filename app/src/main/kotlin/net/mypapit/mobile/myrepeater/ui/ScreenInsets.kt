package net.mypapit.mobile.myrepeater.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

/**
 * The edges of the window that text and buttons must stay out of: the system bars
 * and the camera cutout. The window runs edge to edge, so in landscape either can
 * cover the left or right side.
 */
val screenInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** [screenInsets] for a bar along the top of the screen. */
val topBarInsets: WindowInsets
    @Composable get() = screenInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)

/** [screenInsets] for the left and right sides only. */
val sideInsets: WindowInsets
    @Composable get() = screenInsets.only(WindowInsetsSides.Horizontal)
