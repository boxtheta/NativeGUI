package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogModalityType
import androidx.compose.ui.window.DialogState
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.DialogWindowScope
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.window.rememberWindowState
import org.boxtheta.ui.components.primitives.LocalOverlayStack
import org.boxtheta.ui.components.primitives.OverlayStack
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtTheme
import org.boxtheta.ui.theme.btFocusVisibilityTracker
import org.boxtheta.ui.theme.isBtSystemDark
import java.awt.Dimension
import java.awt.Frame
import java.awt.GraphicsConfiguration
import java.awt.Image
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowStateListener
import kotlin.math.roundToInt

/** Window shell values without a token (the title bar, the menu bar and the custom frame). */
internal object WindowSpec {
    /** Height of the title bar and of a menu bar of its own: `control-md`, between Windows 11's 32 px caption and VS Code's 35. */
    val BarHeight = BtSize.controlMd

    /** Width of a caption button: `control-lg`, close to Windows 11's 46 px. */
    val CaptionButtonWidth = BtSize.controlLg

    /** The caption glyphs at IconButton's md glyph size (16 px). */
    val CaptionGlyphSize = IconButtonSpec.glyphSize(ButtonSize.Md)

    /** The side of the icon in the title bar: `space-4`, the size a Windows caption draws it. */
    val IconSize = BtSpace.space4

    /**
     * The picture a painter without a size of its own (a brush, a colour) makes for the system, and the one a single
     * `icon` is handed over as, in px: Compose's own for a window's icon.
     */
    val DefaultPictureSize = Size(192f, 192f)

    /** Horizontal padding of a menu title in the bar: `space-2`, as a Windows menu bar spaces its titles. */
    val MenuTitlePadding = BtSpace.space2

    /**
     * The least free width a title bar keeps for dragging the window beside its menus and buttons: `space-12`, a
     * little more than one caption button, so the window can always be grabbed.
     */
    val MinDragWidth = BtSpace.space12

    /** Menus hang from the bar's lower edge with no gap, as native menu bars do (a Menu list opens `space-1` below its trigger). */
    val MenuGap = 0.dp

    /** The mark of a checked toggle item: the check mark from JetBrains Mono (the design system has no tick glyph). */
    const val CHECK_GLYPH = "✓"

    /** The maximise glyph, and both halves of restore: the white square from JetBrains Mono. */
    const val SQUARE_GLYPH = "□"

    /**
     * Where □'s ink sits in its [Glyph] box, in em: JetBrains Mono draws it at x 0–600 and y 60–660 of 1000 units,
     * and with `line-height: 1` the baseline is 0.86 em down (ascent 1.02, descent 0.30, centred): ink from 0.20 to
     * 0.80 em down and 0.60 em wide.
     */
    const val SQUARE_INK_TOP_EM = 0.2f
    const val SQUARE_INK_BOTTOM_EM = 0.8f
    const val SQUARE_INK_WIDTH_EM = 0.6f

    /** How far the back square of restore sits up and to the end of the front one, in em (2 px at 16 px). */
    const val RESTORE_SHIFT_EM = 0.15f

    /** The smallest size a window can be resized to unless the application gives one: room for the bar's icon, a few menus and the three buttons. */
    val DefaultMinimumSize = DpSize(480.dp, 320.dp)

    /** Compose's edge resizer for undecorated windows is switched off while maximised by giving it this thickness. */
    val NoResizer = 0.dp
}

/**
 * Who draws a window's frame. [Auto]: native on macOS, [Custom] on Windows and Linux. [Native]: the system's title
 * bar and frame (on Windows and Linux a menu bar is then drawn under it). [Custom]: an undecorated window with the
 * library's [WindowTitleBar] and a 1 px `line-strong` border. [None]: undecorated with no title bar and no border,
 * for kiosk and full-screen applications (menus are not drawn; their shortcuts still work).
 */
public enum class BtWindowDecoration {
    Auto, Native, Custom, None;

    /** [Auto] resolved for this platform ([mac]: [Native], else [Custom]). */
    public fun resolve(mac: Boolean = BtPlatform.isMac): BtWindowDecoration = if (this == Auto) (if (mac) Native else Custom) else this
}

/**
 * [WindowControls] for an AWT window: [minimize] iconifies; [toggleMaximize] maximises through the window manager
 * where AWT reports that it can (`Toolkit.isFrameStateSupported`), first setting the frame's maximised bounds to
 * the screen's work area on Windows (an undecorated frame would otherwise cover the taskbar), and otherwise
 * (an X server with no window manager) sets the bounds to the work area itself and remembers the old ones; the
 * drag moves the window with `setLocation`, restoring a maximised one under the pointer first. [openedSize] is the
 * size it has then when it opened maximised (null: two thirds of the maximised one).
 */
@Stable
internal class AwtWindowControls(
    private val onClose: () -> Unit,
    private val openedSize: Dimension? = null,
    private val windows: Boolean = System.getProperty("os.name").lowercase().contains("win"),
) : WindowControls {
    var window: java.awt.Window? by mutableStateOf(null)
        private set
    var resizable: Boolean by mutableStateOf(true)
    private var frameState by mutableIntStateOf(Frame.NORMAL)
    private var emulatedNormal by mutableStateOf<Rectangle?>(null)
    private var normalBounds: Rectangle? = null
    private var dragStart: Offset? = null
    private var windowStart: Point? = null
    private val frame: Frame? get() = window as? Frame

    private val stateListener = WindowStateListener { e -> frameState = e.newState }
    private val boundsListener = object : ComponentAdapter() {
        override fun componentMoved(e: ComponentEvent) = boundsChanged()
        override fun componentResized(e: ComponentEvent) = boundsChanged()
        override fun componentShown(e: ComponentEvent) = boundsChanged()
    }

    override val isMaximized: Boolean
        get() = emulatedNormal != null || frameState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH

    override val canMinimize: Boolean
        get() = frame != null && Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.ICONIFIED)

    override val canMaximize: Boolean
        get() = frame != null && resizable

    fun attach(w: java.awt.Window) {
        if (window === w) return
        window = w
        w.addWindowStateListener(stateListener)
        w.addComponentListener(boundsListener)
        boundsChanged()
    }

    fun detach() {
        val w = window ?: return
        w.removeWindowStateListener(stateListener)
        w.removeComponentListener(boundsListener)
        window = null
    }

    /**
     * Asks the frame for its state. A window that opens maximised gets no window state event (X11: the state it is
     * shown in is no change), and the title bar would take it for one that is not.
     */
    private fun readState() {
        frameState = frame?.extendedState ?: Frame.NORMAL
    }

    private fun boundsChanged() {
        val w = window ?: return
        readState()
        // Before it is shown a window may not have its size yet.
        if (w.isShowing && !isMaximized && frameState and Frame.ICONIFIED == 0) normalBounds = w.bounds
        // Any route to maximised (the button, Win+↑, WindowState.placement) then stops at the taskbar.
        val f = frame
        if (windows && f != null && f.isUndecorated) runCatching { f.maximizedBounds = workArea(f.graphicsConfiguration, relative = true) }
    }

    override fun minimize() {
        val f = frame ?: return
        f.extendedState = f.extendedState or Frame.ICONIFIED
    }

    override fun toggleMaximize() {
        val f = frame ?: return
        readState()
        if (isMaximized) restore(f) else maximize(f)
    }

    private fun maximize(f: Frame) {
        normalBounds = f.bounds
        if (Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.MAXIMIZED_BOTH)) {
            if (windows && f.isUndecorated) f.maximizedBounds = workArea(f.graphicsConfiguration, relative = true)
            f.extendedState = (f.extendedState and Frame.ICONIFIED.inv()) or Frame.MAXIMIZED_BOTH
        } else {
            emulatedNormal = f.bounds
            f.bounds = workArea(f.graphicsConfiguration, relative = false)
        }
    }

    private fun restore(f: Frame) {
        val saved = emulatedNormal
        if (saved != null) {
            emulatedNormal = null
            f.bounds = saved
        } else {
            f.extendedState = f.extendedState and Frame.MAXIMIZED_BOTH.inv()
        }
    }

    override fun close() = onClose()

    override fun moveStart(pointer: Offset) {
        val w = window ?: return
        readState()
        dragStart = pointer
        windowStart = w.location
    }

    override fun moveTo(pointer: Offset) {
        val w = window ?: return
        val start = dragStart ?: return
        val origin = windowStart ?: return
        val f = frame
        if (f != null && isMaximized) {
            // Restore under the pointer: the same fraction across the bar, the same distance down.
            val fx = ((start.x - f.x) / f.width.coerceAtLeast(1)).coerceIn(0f, 1f)
            val dy = start.y - f.y
            val normal = emulatedNormal ?: normalBounds ?: Rectangle(openedSize ?: Dimension(f.width * 2 / 3, f.height * 2 / 3))
            emulatedNormal = null
            if (f.extendedState and Frame.MAXIMIZED_BOTH != 0) f.extendedState = f.extendedState and Frame.MAXIMIZED_BOTH.inv()
            frameState = f.extendedState
            val x = (pointer.x - fx * normal.width).roundToInt()
            val y = (pointer.y - dy).roundToInt()
            f.setBounds(x, y, normal.width, normal.height)
            dragStart = pointer
            windowStart = Point(x, y)
            return
        }
        w.setLocation((origin.x + pointer.x - start.x).roundToInt(), (origin.y + pointer.y - start.y).roundToInt())
    }

    override fun moveEnd() {
        dragStart = null
        windowStart = null
    }

    companion object {
        /** The usable area of [gc]'s screen (its bounds less the taskbar, dock or panels), absolute or relative to the screen. */
        fun workArea(gc: GraphicsConfiguration, relative: Boolean): Rectangle {
            val b = gc.bounds
            val i = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            val x = (if (relative) 0 else b.x) + i.left
            val y = (if (relative) 0 else b.y) + i.top
            return Rectangle(x, y, b.width - i.left - i.right, b.height - i.top - i.bottom)
        }
    }
}

/**
 * An application window in the BoxTheta look, to use inside `application { }` in place of Compose's `Window`. It
 * is a new composition root, so it provides [BtTheme] ([dark], [reducedMotion]), a fresh overlay stack, the
 * focus-visibility tracker and the `surface` ground itself; [content] goes below the bars.
 *
 * [decoration] picks who draws the frame ([BtWindowDecoration]; [BtWindowDecoration.Auto]: native on macOS, custom
 * on Windows and Linux). With a custom frame the window is undecorated and draws a [WindowTitleBar] with [icon],
 * [title], the [menuBar] inline and the window buttons, a 1 px `line-strong` border while not maximised, and
 * resizes from its edges and corners (Compose's resizer for undecorated windows, off while maximised); the bar
 * and border are hidden in full screen (`state.placement = Fullscreen`). With the native frame on macOS the
 * [menuBar] goes to the system menu bar ([NativeMenuBar]); on Windows and Linux it is drawn under the native
 * title bar ([MenuBarStrip]).
 *
 * When the window is too narrow for the drawn menus beside the window buttons, they collapse into one Menu title
 * ([MenuBar] `collapsible`); the buttons and a drag area always stay. The content gets the window's [BtWidthClass]
 * as [LocalBtWidthClass] (library extension), updated when a resize crosses a class limit.
 *
 * The menu bar's keys ([MenuBarState.onKeyEvent]: Alt, F10, Alt+mnemonic, arrows, shortcuts) are taken from the
 * window's own key hook before [onPreviewKeyEvent], so they work wherever focus is. Alt+Space opens the window
 * menu of a custom frame. [minimumSize] limits resizing (AWT logical pixels, which are dp here). Other parameters
 * are Compose `Window`'s.
 *
 * [icon] is the window's icon in one picture, for the title bar and for the system (the taskbar, the window switcher).
 * [icons] (library extension) are pictures of it for several sizes, in any order: the system gets each at its own
 * [Painter.intrinsicSize] and takes the one that suits it, and the drawn title bar shows the smallest that is at least
 * the size it draws on this screen, else the largest. With both, the title bar shows [icon] and the system has [icons].
 *
 * macOS: a window without a [menuBar] leaves the system menu bar without the application's menus, unless the
 * application has an [ApplicationMenuBar]. The native title bar follows the system appearance only if the application
 * sets `System.setProperty("apple.awt.application.appearance", "system")` before AWT starts (first line of `main`);
 * AWT reads it once. A [dark] that differs from the system's does not reach the native title bar.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
public fun BtWindow(
    onCloseRequest: () -> Unit,
    state: WindowState = rememberWindowState(),
    title: String = "",
    icon: Painter? = null,
    menuBar: List<MenuBarMenu> = emptyList(),
    dark: Boolean = isBtSystemDark(),
    reducedMotion: Boolean = false,
    decoration: BtWindowDecoration = BtWindowDecoration.Auto,
    visible: Boolean = true,
    resizable: Boolean = true,
    minimumSize: DpSize = WindowSpec.DefaultMinimumSize,
    menuBarState: MenuBarState = rememberMenuBarState(),
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onKeyEvent: (KeyEvent) -> Boolean = { false },
    icons: List<Painter> = emptyList(),
    content: @Composable FrameWindowScope.() -> Unit,
) {
    val resolved = decoration.resolve()
    val undecorated = resolved == BtWindowDecoration.Custom || resolved == BtWindowDecoration.None
    val custom = resolved == BtWindowDecoration.Custom
    val nativeMacMenus = BtPlatform.isMac && !custom
    val drawnMenus = menuBar.isNotEmpty() && !nativeMacMenus && resolved != BtWindowDecoration.None
    val close by rememberUpdatedState(onCloseRequest)
    // The state's size is the maximised one once the window is.
    val controls = remember { AwtWindowControls(onClose = { close() }, openedSize = state.size.toAwtOrNull()) }
    controls.resizable = resizable
    val fullscreen = state.placement == WindowPlacement.Fullscreen
    val maximized = controls.isMaximized || state.placement == WindowPlacement.Maximized
    var windowMenuOpen by remember { mutableStateOf(false) }
    val preview by rememberUpdatedState(onPreviewKeyEvent)
    menuBarState.menus = menuBar
    Window(
        onCloseRequest = onCloseRequest,
        state = state,
        visible = visible,
        title = title,
        decoration = if (undecorated) {
            if (maximized || fullscreen || !resizable) WindowDecoration.Undecorated(WindowSpec.NoResizer) else WindowDecoration.Undecorated()
        } else {
            WindowDecoration.SystemDefault
        },
        resizable = resizable,
        onPreviewKeyEvent = { e ->
            when {
                // Menus in the system menu bar handle their own keys.
                !nativeMacMenus && menuBarState.onKeyEvent(e) -> true
                custom && !fullscreen && isWindowMenuKey(e) -> { windowMenuOpen = true; true }
                else -> preview(e)
            }
        },
        onKeyEvent = onKeyEvent,
    ) {
        DisposableEffect(window) {
            controls.attach(window)
            onDispose { controls.detach() }
        }
        WindowIcons(icon, icons) { window.iconImages = it }
        DisposableEffect(window, minimumSize) {
            window.minimumSize = Dimension(minimumSize.width.value.roundToInt(), minimumSize.height.value.roundToInt())
            onDispose { }
        }
        if (nativeMacMenus && menuBar.isNotEmpty()) NativeMenuBar(menuBar)
        WindowRoot(dark, reducedMotion) {
            val windowInfo = LocalWindowInfo.current
            val active = windowInfo.isWindowFocused
            val density = LocalDensity.current
            // Recomposes the content only when the window crosses a width class limit, not on every resize. Before
            // the window's first layout its container is 0 wide: the state's size then, so the content does not
            // start Compact and switch on the next frame (found in a real window).
            val widthClass by remember(windowInfo, density, state) {
                derivedStateOf {
                    val px = windowInfo.containerSize.width
                    val width = when {
                        px > 0 -> with(density) { px.toDp() }
                        state.size.isSpecified && state.size.width.isSpecified -> state.size.width
                        else -> BtWidthClassSpec.ExpandedMin // as LocalBtWidthClass's default
                    }
                    BtWidthClass.of(width)
                }
            }
            WindowFrame(bordered = custom && !maximized && !fullscreen) {
                if (custom && !fullscreen) {
                    WindowTitleBar(
                        title = title,
                        controls = controls,
                        icon = barIcon(icon, icons),
                        active = active,
                        menuBar = if (drawnMenus) ({ MenuBar(menuBar, menuBarState, active = active, collapsible = true) }) else null,
                        windowMenuOpen = windowMenuOpen,
                        onWindowMenuOpenChange = { windowMenuOpen = it },
                    )
                } else if (drawnMenus && !fullscreen) {
                    MenuBarStrip(menuBar, menuBarState, active = active, collapsible = true)
                }
                Box(Modifier.weight(1f).fillMaxWidth().menuBarPointer(menuBarState)) {
                    CompositionLocalProvider(LocalBtWidthClass provides widthClass, LocalOwnerMenus provides menuBarState) { content() }
                }
            }
        }
    }
}

/**
 * A secondary window (a tool window or a dialog such as the on-screen keyboards) with the same frame as [BtWindow]:
 * with a custom frame, a [WindowTitleBar] with [title] and a close button only (no maximise or minimise), the
 * 1 px border, a drag on the bar to move. [modal] blocks its owner (document-modal, as Compose's DialogWindow is by
 * default). Provides its own [BtTheme] ([dark], [reducedMotion]: pass the caller's) and overlay stack. [icon] and
 * [icons] are as [BtWindow]'s. Other parameters are Compose `DialogWindow`'s.
 *
 * In a dialog that is not [modal] the shortcuts in the menus of the window that owns it work too, for keys that neither
 * its content nor [onKeyEvent] has used.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
public fun BtDialogWindow(
    onCloseRequest: () -> Unit,
    state: DialogState = rememberDialogState(),
    title: String = "",
    icon: Painter? = null,
    dark: Boolean = isBtSystemDark(),
    reducedMotion: Boolean = false,
    decoration: BtWindowDecoration = BtWindowDecoration.Auto,
    visible: Boolean = true,
    resizable: Boolean = false,
    modal: Boolean = true,
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onKeyEvent: (KeyEvent) -> Boolean = { false },
    icons: List<Painter> = emptyList(),
    content: @Composable DialogWindowScope.() -> Unit,
) {
    val resolved = decoration.resolve()
    val undecorated = resolved == BtWindowDecoration.Custom || resolved == BtWindowDecoration.None
    val custom = resolved == BtWindowDecoration.Custom
    val close by rememberUpdatedState(onCloseRequest)
    val controls = remember { AwtWindowControls(onClose = { close() }) }
    controls.resizable = false // no maximise for a dialog
    val ownerMenus = LocalOwnerMenus.current
    val self = remember { arrayOfNulls<java.awt.Window>(1) }
    DialogWindow(
        onCloseRequest = onCloseRequest,
        state = state,
        visible = visible,
        title = title,
        decoration = if (undecorated) WindowDecoration.Undecorated(if (resizable) DialogResizer else WindowSpec.NoResizer) else WindowDecoration.SystemDefault,
        resizable = resizable,
        modalityType = if (modal) DialogModalityType.DocumentModal else DialogModalityType.Modeless,
        onPreviewKeyEvent = onPreviewKeyEvent,
        onKeyEvent = { e -> onKeyEvent(e) || (!modal && runOwnerShortcut(self[0], ownerMenus, e)) },
    ) {
        DisposableEffect(window) {
            controls.attach(window)
            self[0] = window
            onDispose { controls.detach() }
        }
        WindowIcons(icon, icons) { window.iconImages = it }
        WindowRoot(dark, reducedMotion) {
            val active = LocalWindowInfo.current.isWindowFocused
            WindowFrame(bordered = custom) {
                if (custom) WindowTitleBar(title = title, controls = controls, icon = barIcon(icon, icons), active = active)
                Box(Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalOwnerMenus provides ownerMenus.takeIf { !modal }) { content() }
                }
            }
        }
    }
}

/**
 * A modeless, resizable tool window owned by the calling window (a [DockLayout]'s floating windows): [BtDialogWindow]'s
 * frame (native on macOS, the library's title bar with a close button and the border elsewhere), its [content]
 * filling the window below the bar. [minimumSize] limits resizing (AWT logical pixels, which are dp). [icons] are as
 * [BtWindow]'s. It opens without asking for the keyboard focus (the user keeps typing where they were; a click gives
 * it the focus). A key that its content does not use goes to the shortcuts in the menus of the window that owns it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BtToolWindow(
    onCloseRequest: () -> Unit,
    state: DialogState,
    title: String,
    dark: Boolean,
    reducedMotion: Boolean,
    minimumSize: DpSize,
    icons: List<Painter>,
    decoration: BtWindowDecoration = BtWindowDecoration.Auto,
    content: @Composable DialogWindowScope.() -> Unit,
) {
    val resolved = decoration.resolve()
    val undecorated = resolved == BtWindowDecoration.Custom || resolved == BtWindowDecoration.None
    val custom = resolved == BtWindowDecoration.Custom
    val close by rememberUpdatedState(onCloseRequest)
    val controls = remember { AwtWindowControls(onClose = { close() }) }
    controls.resizable = false // no maximise for a tool window
    val ownerMenus = LocalOwnerMenus.current
    val self = remember { arrayOfNulls<java.awt.Window>(1) }
    var shown by remember { mutableStateOf(false) }
    DialogWindow(
        onCloseRequest = onCloseRequest,
        state = state,
        visible = shown,
        title = title,
        decoration = if (undecorated) WindowDecoration.Undecorated(DialogResizer) else WindowDecoration.SystemDefault,
        resizable = true,
        modalityType = DialogModalityType.Modeless,
        onKeyEvent = { e -> runOwnerShortcut(self[0], ownerMenus, e) },
    ) {
        DisposableEffect(window) {
            controls.attach(window)
            self[0] = window
            onDispose { controls.detach() }
        }
        WindowIcons(null, icons) { window.iconImages = it }
        DisposableEffect(window, minimumSize) {
            window.minimumSize = Dimension(minimumSize.width.value.roundToInt(), minimumSize.height.value.roundToInt())
            onDispose { }
        }
        LaunchedEffect(window) {
            window.isAutoRequestFocus = false
            shown = true
        }
        WindowRoot(dark, reducedMotion) {
            val active = LocalWindowInfo.current.isWindowFocused
            WindowFrame(bordered = custom) {
                if (custom) WindowTitleBar(title = title, controls = controls, icon = barIcon(null, icons), active = active)
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
}

/**
 * Has [set] give the window its pictures for the system ([windowPictures]), and none once it has neither [icon] nor
 * [icons] any more. A window that never had any is left alone: the application may set its pictures in another way. The
 * windows here do this themselves and give Compose no `icon`, since Compose would set its one picture over these.
 */
@Composable
internal fun WindowIcons(icon: Painter?, icons: List<Painter>, set: (List<Image>) -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val given = remember { booleanArrayOf(false) }
    DisposableEffect(icon, icons, density, direction) {
        val pictures = windowPictures(icon, icons, density, direction)
        if (pictures.isNotEmpty() || given[0]) set(pictures)
        given[0] = pictures.isNotEmpty()
        onDispose { } // a window that closes keeps its icon to the end
    }
}

/**
 * The pictures of a window for the system: [icons], each at its own size, or without them [icon] as Compose hands it
 * over, which draws itself at any size asked of it. The pictures of [icons] must not do that: AWT asks each for the
 * size it wants before it looks for the best of them, so all would fit equally and the first would always be taken.
 */
internal fun windowPictures(icon: Painter?, icons: List<Painter>, density: Density, direction: LayoutDirection): List<Image> {
    if (icons.isEmpty()) return listOfNotNull(icon?.toAwtImage(density, direction, WindowSpec.DefaultPictureSize))
    return icons.map { painter ->
        val size = painter.pictureSize()
        val bitmap = ImageBitmap(size.width.roundToInt(), size.height.roundToInt())
        CanvasDrawScope().draw(density, direction, Canvas(bitmap), size) { with(painter) { draw(size) } }
        bitmap.toAwtImage()
    }
}

/** The size of this painter's own picture, in px. */
private fun Painter.pictureSize(): Size =
    intrinsicSize.takeIf { it.isSpecified && it.width >= 1f && it.height >= 1f } ?: WindowSpec.DefaultPictureSize

/** What the drawn title bar shows: [icon] if there is one, else the one of [icons] for this screen ([iconFor]). */
@Composable
private fun barIcon(icon: Painter?, icons: List<Painter>): Painter? =
    icon ?: iconFor(icons, with(LocalDensity.current) { WindowSpec.IconSize.roundToPx() })

/** The one of [icons] to draw [side] px large: the smallest that is at least that, else the largest; null without any. */
internal fun iconFor(icons: List<Painter>, side: Int): Painter? =
    icons.filter { it.pictureSize().minDimension >= side }.minByOrNull { it.pictureSize().minDimension }
        ?: icons.maxByOrNull { it.pictureSize().minDimension }

/** In AWT's logical pixels, which are dp here; null when the size is left to the content or the system. */
private fun DpSize.toAwtOrNull(): Dimension? =
    if (isSpecified && width.isSpecified && height.isSpecified) Dimension(width.value.roundToInt(), height.value.roundToInt()) else null

/** Compose's default resizer thickness, for a resizable undecorated dialog. */
@OptIn(ExperimentalComposeUiApi::class)
private val DialogResizer get() = androidx.compose.ui.window.WindowDecorationDefaults.ResizerThickness

/** Alt+Space (no other modifier): the window menu. */
private fun isWindowMenuKey(e: KeyEvent): Boolean =
    e.type == KeyEventType.KeyDown && e.key == Key.Spacebar && e.isAltPressed && !e.isCtrlPressed && !e.isMetaPressed

/** The root of a window's composition: theme, overlay stack, focus-visibility tracker. */
@Composable
private fun WindowRoot(dark: Boolean, reducedMotion: Boolean, content: @Composable () -> Unit) {
    BtTheme(dark = dark, reducedMotion = reducedMotion) {
        CompositionLocalProvider(LocalOverlayStack provides remember { OverlayStack() }) {
            Box(Modifier.btFocusVisibilityTracker()) { content() }
        }
    }
}

/** The window's ground (`surface`) and, when [bordered], its 1 px `line-strong` border, with the bars and content stacked inside. */
@Composable
private fun WindowFrame(bordered: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = Bt.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.surface)
            .then(if (bordered) Modifier.border(BtStroke.strokeHairline, c.lineStrong).padding(BtStroke.strokeHairline) else Modifier),
        content = content,
    )
}
