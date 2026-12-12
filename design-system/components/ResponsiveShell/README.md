# ResponsiveShell

An application shell of sidebar, top bar and content that keeps the sidebar usable at any width: docked at the start where there is room, in a `Drawer` opened from a Menu button where there is not.

**Props:** `sections` with `label`, `header`, `footer` (the shell builds a `Sidebar` from them), or `sidebar` (a node of your own); `topBar` (a `Toolbar`, say); `children` (the content); `drawerTitle` (default: `label` with `sections`, else "Navigation"); `className`. `sidebar`, `topBar` and `children` may also be functions of `{ widthClass, isDrawer, closeDrawer }`.

The shell takes its width class from its own width, not the window's (see Layout in the brand book): at `medium` and `expanded` (720 px and up) the sidebar is docked at the start, full height, scrolling on its own, with the top bar and the content beside it. At `compact` (below `bp-md`, 720 px) the sidebar leaves the layout and the content gets the whole width: a bar on top holds a ghost `sm` Menu button (`aria-expanded`) on the `Toolbar`'s ground and rule, with `space-2` × `space-4` around it, then the top bar, both as tall as the taller one. The button opens the sidebar in a `Drawer` docked left, titled `drawerTitle`; the sidebar reaches across the drawer body's side padding to its edges.

The drawer is the `Drawer`: modal, focus trapped inside it, Esc and × close it, and focus returns to the Menu button. Choosing a link closes it: the `sections` form does that itself; a custom `sidebar` calls `closeDrawer()`. Widening the shell past `compact` closes the drawer, and focus that was in it goes to the docked sidebar's first item; focus in the docked sidebar goes to the Menu button when the shell narrows to `compact`. The content and the top bar keep their state across a change of class. The shell fills the height it is given: give it a bounded height (the viewport, a pane of fixed height).

Use it for tool windows that can be made narrow: a registry browser, a board console. A page on the website uses `SiteHeader` instead. In the drawer the sidebar sits in a scrolling body, so a custom sidebar must not set a height of its own (`isDrawer` says where it is). Keep the top bar to one row; with a `Toolbar` there, use `overflow: 'menu'` so it does not wrap at `compact`.

`useWidthClass(ref?)` returns the width class of the window, or of the element in `ref`, and updates when it is resized across a limit; `widthClassOf(px)` gives the class of a width.

Desktop (Compose): [ResponsiveShell.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/ResponsiveShell.kt), [Responsive.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Responsive.kt)
