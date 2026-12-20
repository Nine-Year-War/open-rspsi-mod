# Changelog

Each version, newest first. The versions before 2.5.5F follow the development phases: Phase 1 is
0.1.0, Phase 2 is 0.2.0, and so on. A patch version (0.2.1) is a fix-up after a phase.

## 2.5.6S: maintenance

The component menu, the test suite, and a maintenance pass.

### Added
- **Component menu:** right-click a component in the Scene or a row in the Hierarchy.
  - **Add:** a Container, Box, Text, Sprite, Model, Inventory, Item List or Tooltip, or an
    existing interface as a layer. It goes where you clicked. Sprites, models, items and NPC chat
    heads are chosen in a searchable list from the Library.
  - **Delete Component (Shift+Delete):** deletes components from the interface, not only their
    layers, and offers to renumber the interface's later components so its IDs stay in order.
    Layers, hover delegates and inventory scripts follow the moved IDs. One undo step.
  - **Also:** cut, copy, paste, duplicate, and Delete Layer Only.
- **Tests:** the test harnesses are now part of the project, in `tests/`, organised as headless
  and live tests. Gradle runs them (`headlessTests`, `liveTests`, `allTests`), each in a sandbox
  with a copy of the cache. See tests/README.md.
- **Separate settings:** started with `-Drspsi.settings=<name>`, the editor keeps its settings
  apart from yours (the tests use this).

### Changed
- **Version:** 2.5.6S. The editor shows it in the window title and in Help, read from the build
  (one place to change it: `build.gradle.kts`).
- **Help:** rewritten for this version: what RSPSi is, its credits, and where the instructions
  are (the original beta notes are gone).
- **Shortcuts:** whether you are typing in a text field is now read from the key's own component
  (the one with the keyboard), not looked up separately. Nothing changes in use.
- **Documentation:** checked against the code. Added View > Zoom, Edit > Cache Editor and the
  macOS Control-click; corrected the region names; every class is described in the code layout.
- **Code:** no compiler lint warnings left (a duplicated comment, a raw type).
- **Tests:** a test fails if the editor logs an error while it runs, and a new one draws every
  interface in the cache.
- **New IDs:** added, pasted and duplicated components take the IDs after the interface's
  highest when they are free, so the interface's IDs stay in order. Otherwise they take the first
  free IDs after the cache's own, as before.
- **Edit menu:** Delete is now named Delete Layer.

### Fixed
- **Reopening a project:** components deleted in the project no longer come back from the cache.
- **The character design interface:** showing it no longer fails every frame ("Could not draw
  the preview"). Offline there is no player stance yet, so the model stands in the usual human
  stance. The model is also built again if the client's model cache lets it go.
- **Game values saved into interfaces:** the game fills in some components as it draws them (the
  friends and ignore lists' names and options, list heights, the character's model), and those
  values used to be written into the interfaces themselves. If an interface was saved after being
  drawn, they could go into the cache. The Scene still shows them, but they are now put back after
  every frame, so they are never saved.
- **Switching interfaces:** a frame drawn just as the shown interface changed could fail (and log
  an error). Changing what is shown now waits for the frame.
- **IDs the cache doesn't have:** a model, item, NPC or animation ID that does not exist (one typed
  into the Inspector) now shows nothing instead of failing every frame.

## 2.5.5F: release

A tidy-up for publishing. Nothing in how the editor behaves changed.

### Changed
- **Renamed:** the Hierarchy's panel class is now `HierarchyPanel` (was `LayerTree`).
- **Moved:** the Scene's geometry is in its own package, `rspsi.scene` (`SceneLayout`, `Snap`,
  `Tool`).
- **Split:** the cache helpers are now `Sprites` (changing sprites) and `Archives` (reading,
  writing and backing up the cache's archives).
- **Build:** the project is named RSPSi, version 2.5.5F. It produces `RSPSi-2.5.5F.jar`, and a zip
  with start scripts for macOS, Linux and Windows.
- **On screen:** the status bar's hint, and the title of the Open Interface dialog, now name menu
  items that exist.
- **Line endings:** `.gitattributes` keeps them right on every operating system.
- **Documentation:** rewritten (README, these notes, and the instructions).

### Removed
- **Old cache writes:** Phase 4's direct-to-cache methods, which Projects replaced.
- **Leftovers:** what was left of the old Save > To Cache, two unused `MANIFEST.MF` files, and an
  unused splash image.

## 0.5.0: Projects (Phase 5)

### Added
- **Projects:** your work is kept apart from the cache until it is applied.
  - An untitled project is open when the editor starts. Opening an interface adds it.
  - A saved project is a folder in `projects/`: `project.json`, `interfaces.rsi`, `assets/` and
    `history/`.
  - Changed projects are autosaved every three minutes, and the last ten autosaves are kept.
- **The Project tab:** lists the project's interfaces, each marked new, changed, deleted or
  unchanged against the cache, with Revert to Cache. It also lists the changes to the cache's
  files, and references to anything else from the Library.
- **Asset changes:** sprites, models and songs can be added, replaced or removed, and map files
  replaced or removed, all through the project. The editor draws the project's sprites at once.
- **Apply Project to Cache:**
  - It lists every change first.
  - It backs up every archive and file it will change.
  - It writes them with a progress bar, and input is frozen until it finishes.
  - If models, songs or maps changed, it offers to restart.
- **File menu:** New, Open, Open Recent, Save (Cmd/Ctrl+S) and Save As (Shift+Cmd/Ctrl+S) Project.
  Open Interface is Cmd/Ctrl+O, and the interface-file actions are under Interface Files. Exit
  offers to save the project first.

### Changed
- **Library changes queue:** the Library's add, replace and remove actions now go into the
  project, instead of writing to the cache straight away.
- **Save > To Cache** is replaced by Apply Project to Cache.
- **Dependency removed:** the `cachetool` library is no longer used. The editor reads and writes
  archives itself.

## 0.4.0: the Library (Phase 4)

### Added
- **The Library**, in the bottom dock: everything in the cache, by category.
  - Categories: interfaces, sprites, fonts, items, NPCs, objects, animations, graphics, models,
    textures, varps, varbits, floors, identity kits, songs, sound effects and maps.
  - Search by ID, by range (`5290-5300`), by name, or by the text inside interfaces, in one
    category or all of them.
- **Read-only Inspector** for anything in the Library:
  - its whole definition;
  - where it is used;
  - a preview drawn by the game client (turnable 3D models, item icons, font samples, sprites).
- **Sprite Previewer:** a sprite group at 1x to 8x on a checkerboard, with Use for Selection,
  Export PNG, and where it is used.
- **Drag from the Library:**
  - **Into the Scene or the Hierarchy:** a sprite becomes an image component, a model or item a
    model component, an NPC a chat head, and an interface a layer.
  - **Onto an Inspector field:** for example, a sprite onto an image name.
- **Adding and removing in the cache:** sprites and models, with a warning that lists what uses
  them, and a backup first.
- **Readers and writers** for the cache's archives and sprites, checked byte for byte and pixel
  for pixel against the client.

### Fixed
- **Client file store:** each store has its own buffer. They used to share one, so reading one
  store could corrupt a write to another.

## 0.3.1: format limits

### Fixed
- **Range limits:** positions are kept between -32768 and 32767, and sizes between 0 and 65535.
  These are what the interface format can store. Values outside the range used to be saved
  wrapped round: an x of 40000 came back as -25536.

## 0.3.0: the toolkit (Phase 3)

### Added
- **Tools,** as in Unity, with handles on the selection:
  - **Select (Q).**
  - **Move (W):** drag the selection, or its x and y arrows.
  - **Rotate (E):** models only; drag to turn, mouse wheel to zoom.
  - **Resize (R):** eight handles; double-click a handle to fit the content.
- **Snapping** to the container, to neighbouring components and to a grid, with guide lines.
  Hold Cmd/Ctrl to turn it off for a drag, and Shift to keep to one axis.
- **Nudging** with the arrow keys (Shift: 10 pixels). A burst of nudges undoes in one step.
- **Align** (left, centre, right, top, middle, bottom) and **distribute** (across, down).
- **Clipboard:** cut, copy, paste, duplicate and select all, across interfaces. Copies get new IDs.
- **Panning** the zoomed Scene with Space and drag, or the middle mouse button.

## 0.2.1: review

### Fixed
- **Hierarchy dragging** now works with a real mouse (Swing drag and drop had refused every drop).
- **Fullscreen tabs** no longer ask for their overlay every time you switch to them.
- **Nested containers** opened on their own are now hit-tested where they are drawn.
- **Changing a component's type** shows the new type's properties, and the component can be
  drawn and saved.
- **Backups** run after every edit, and not on every rebuild of the tree.
- **Cmd/Ctrl+Z while typing** in a text field no longer undoes an interface edit.

### Added
- **Keep Shown** (on a tab's right-click menu) shows interfaces from different regions together.
- **Per-tab scroll position.**
- **Readable inventory options** in the Inspector.

## 0.2.0: selecting in the Scene (Phase 2)

### Added
- **Selecting in the Scene:**
  - hover outlines;
  - click, and Shift- or Cmd-click to add or remove;
  - box select;
  - Alt-click to cycle through stacked components;
  - Escape to deselect.
- **Hierarchy:** an eye on each layer (to hide it while editing), drag to reorder layers or move
  them into a container, and a search box (Cmd/Ctrl+F).
- **Preview mode** (Cmd/Ctrl+P): the game gets the mouse and keyboard.

## 0.1.0: layout and foundations (Phase 1)

### Added
- **An engine-style window:** the Hierarchy on the left, tabs over the Scene in the middle, the
  Inspector on the right, and a dock with a Console along the bottom.
- **Several interfaces open at once,** in tabs.
- **The Inspector:** properties grouped into General, Transform, Appearance and Behaviour, with
  the Values Editor as its Scripts tab.
- **Undo and redo** for every edit.
- **Scene zoom** (1x to 3x), replacing the Magnifier.
- **A status bar,** and a window layout remembered between runs.

## 0.0.x: modernisation

### Changed
- **Build:** Gradle 9.9.4 and JDK 27, downloaded automatically if needed.
- **Client:** moved onto the readable old_scape 317 client, which the editor runs offline,
  embedded in its window. It replaces the obfuscated client RSPSi V2 carried.
- **Code:** restructured, renamed and documented in that client's style.

### Fixed
- **Menus and files:** menu toggles, saving, Refresh, and the Values Editor.
- **Property sheet:** it was writing a newly selected interface's values into the one selected
  before.
- **Fullscreen** no longer resizes interfaces.
- **Layer > Move To with +n or -n** now moves by that many layers.
- **Music:** the client's music is muted in the editor.

## RSPSi V2: the starting point

Benjar's Swing interface editor for 317-era interfaces, built around an embedded, obfuscated
game client. It has:
- a layer tree, a property sheet, a Values Editor and a Magnifier;
- loading and saving interfaces from the cache, .dat files and .rsi exports;
- inserting, moving, resizing, recolouring, reordering and duplicating layers;
- a Refresh button, for working alongside Scape-Editor.
