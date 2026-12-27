package org.boxtheta.ui.components

/**
 * By what a row of a list or a table was selected. An application that goes somewhere on a click, and not while the
 * arrow keys move through the rows, goes there on [Click] only.
 */
public enum class SelectionCause {
    /**
     * A click of the primary button, each time, also on the row that is selected already; where several rows can be
     * selected, also with Ctrl, Cmd or Shift. Assistive technology's click action is one too. A double-click is two
     * clicks, and then activates the row.
     */
    Click,

    /**
     * A key that moves through the rows (↑/↓, Home/End, PageUp/PageDown) or Space, each time it selects a row, also the
     * one that is selected already. ↑ on the first row and ↓ on the last select nothing, except where several rows can be
     * selected: there they select that row alone. Enter activates a row and does not select it.
     */
    Keyboard,

    /**
     * The row's context menu: a press of the secondary button on the row, the context-menu key or Shift+F10, when the
     * row was not selected yet. It is selected so that the menu acts on it, which is not a click on it.
     */
    ContextMenu,
}
