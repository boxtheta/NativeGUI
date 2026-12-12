package org.boxtheta.ui.terminal

/**
 * Makes Compose content (Menu lists, Tooltips, Dialogs, Toasts) draw above a [Terminal]'s screen where they
 * overlap it. The screen is a Swing component; without this Compose draws it above everything in the window.
 *
 * Call it first thing in `main`, before any window is created: it sets Compose's experimental
 * `compose.interop.blending` system property, which is read once at start-up. Passing
 * `-Dcompose.interop.blending=true` to the JVM does the same.
 */
public object TerminalInterop {
    public const val BLENDING_PROPERTY: String = "compose.interop.blending"

    public fun enableOverlayBlending() {
        System.setProperty(BLENDING_PROPERTY, "true")
    }

    /** Whether overlays will draw above a terminal in this JVM. */
    public val overlayBlendingEnabled: Boolean get() = System.getProperty(BLENDING_PROPERTY).toBoolean()
}
