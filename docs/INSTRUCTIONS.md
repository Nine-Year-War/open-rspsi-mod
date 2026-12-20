# RSPSi 2.5.6S: instructions

How to set RSPSi up, and how to use it, in detail. For what changed in each version, see
[CHANGELOG.md](CHANGELOG.md).

Contents: [Getting started](#getting-started) · [The window](#the-window) ·
[Working with Projects](#working-with-projects) · [Keyboard shortcuts](#keyboard-shortcuts) ·
[Menus](#menus) · [Troubleshooting](#troubleshooting) ·
[For developers: code layout](#for-developers-code-layout)

## Getting started

**You need** a JDK 17 or newer to start the build (the Gradle wrapper does the rest: the editor
itself compiles and runs on JDK 27, which Gradle downloads if it isn't installed).

**A cache:** put a standard 317 to 377 cache (`main_file_cache.dat` and `main_file_cache.idx0` to
`.idx4`, without newer model headers) in `.file_store/.cache/`. The cache is not part of this
repository.

**Run it** from the project folder:

    ./gradlew run          (Windows: gradlew.bat run)

**Build it:**

    ./gradlew build

That makes `build/libs/RSPSi-2.5.6S.jar`, and `build/distributions/RSPSi-2.5.6S.zip` (and .tar)
with start scripts for macOS, Linux and Windows.

**What it writes**, relative to the folder it runs in:

- `projects/`: saved projects (each a folder: `project.json`, `interfaces.rsi`, `assets/`, and
  `history/` with autosaves);
- `Saves/`: backups, made before anything in the cache is changed, and by Tools > Backup
  Modifications;
- the cache in `.file_store/.cache/`, only when you apply a project to it;
- the window's layout, the tool and snapping, and recent projects, in your Java preferences
  (started with `-Drspsi.settings=<name>`, it keeps a separate set under that name instead).

## The window

* **Toolbar**: Refresh, Undo/Redo, the four Scene tools, Snap and the grid size, Align and
  Distribute, the active interface's Region, Zoom (1x-3x) and Preview.
* **Hierarchy** (left): every open interface and its layers. Selecting layers selects them for
  editing; selecting in another interface switches to it.
  * The **eye** beside a layer hides or shows it in the Scene (editor-only: not saved).
  * **Drag** layers to reorder them (a blue line shows where they will go), or onto a
    container's row to move them into it (they keep their place on screen). Escape cancels.
  * The **search box** (Cmd/Ctrl+F) finds layers by ID, type, text or image name; Enter finds
    the next one.
  * **Right-click** a row for the component menu (see below). Add puts the new component inside
    a container's row, or after a layer's row at the same position.
* **Scene** (middle): the game screen showing the active interface, with a tab per open
  interface above it (close with the x or Cmd/Ctrl+W; "*" marks unsaved changes). Right-click
  a tab for **Keep Shown**, which leaves that interface on screen in its region while you edit
  others (a bank on Screen with an inventory interface on Inventory, say: click either to edit
  it), and Close / Close Others.
  * **Hover** outlines the component under the mouse in blue (named in the status bar).
  * **Click** selects the topmost component; on empty space, the interface itself.
    **Shift- or Cmd/Ctrl-click** adds or removes; **Alt-click** cycles through everything
    stacked under the mouse; **drag** draws a box that selects what is wholly inside it.
  * **Escape** deselects. The selection's container is outlined dimly.
  * **Right-click** selects what is under the mouse (unless it is already selected) and opens
    the **component menu**:
    * **Add**: a new Container, Box, Text, Sprite (chosen from the Library, or empty), Model (a
      model, an item or an NPC's chat head chosen from the Library, the player's character, or
      empty), Inventory, Item List or Tooltip, or an Existing Interface as a layer. It goes into
      the innermost container under the mouse, at the mouse, and is selected. New components
      take the ID after the interface's highest when it is free, so the interface's IDs stay in
      order; otherwise the first free ID after the cache's own.
    * **Cut, Copy, Paste, Duplicate**, as in the Edit menu.
    * **Delete Component...** deletes the selected components, and everything inside them, from
      the interface. It offers to **renumber**: the interface's later components move down into
      the freed IDs, in order, as if the deleted ones had never been there. Everything that
      refers to a moved component follows it (containers' layers, hover delegates, and client
      scripts that count items in an inventory). The dialog lists the moves: server code that
      uses those IDs must be changed to match. **Delete, Keep IDs** deletes without moving
      anything. A component another interface also shows is not deleted; only its layer goes.
      One undo step either way.
    * **Delete Layer Only** takes the layers out of their containers and keeps the components
      (the Delete key).
  * **Tools**, as in Unity (keys work in the Scene and the Hierarchy):
    * **Q Select**: select only.
    * **W Move**: drag the selection (or anything, which selects it) to move it; drag the red
      or green arrow to move along x or y only.
    * **E Rotate** (models): drag a selected model to turn it (yaw across, pitch down); the
      mouse wheel over it zooms it.
    * **R Resize**: drag one of the eight handles (Shift on a corner keeps the shape; several
      layers resize together); double-click a handle to fit a text or image to its content.
      Dragging the selection moves it.
  * **Snapping** (toolbar Snap, Tools > Snap): moves and resizes snap to the container's and the
    neighbours' edges and centres (magenta guides show to what), or else to the grid (counted
    from the container's corner). Hold Cmd/Ctrl while dragging to not snap; Shift keeps a move
    to one axis. Each drag is one undo step, and Escape cancels it.
  * **Arrow keys** nudge the selection a pixel (Shift: 10); a burst of nudges is one undo step.
  * **Pan** the zoomed Scene with the middle button, or Space and drag.
  * **Preview** (toolbar, or Cmd/Ctrl+P) hands the mouse and keyboard to the game, to try the
    interface as a player would (hover effects, clicks, scrolling). In Edit mode (Preview off)
    the game does not react to the mouse.
* **Inspector** (right): **Properties**, grouped into General, Transform (including the layer's
  x/y), Appearance and Behaviour; and **Scripts**, the selected object's client scripts.
* **Dock** (bottom): the **Library**, the **Project** and the **Console** (everything printed,
  including errors).
  * The **Project** is the work in progress, kept apart from the cache until it is applied (File >
    Apply Project to Cache). An untitled one is open when the editor starts; saved, it is a folder
    in projects/ (project.json, interfaces.rsi, assets/, and history/ with the last ten
    autosaves, every three minutes). The Project tab lists its interfaces (marked new, changed,
    deleted or unchanged against the cache: right-click to revert one to the cache or take it
    out), its changes to the cache's other files, and references (anything else from the Library
    kept to hand). Opening an interface adds it; drag anything from the Library onto the tab to
    add it.
  * The **Library** lists everything in the cache by category: interfaces, sprites, fonts, items,
    NPCs, objects, animations, graphics, models, textures, varps, varbits, floors, identity kits,
    songs, sound effects and maps. Search by ID ("5292"), range ("5290-5300"), name, or the text
    inside interfaces; "All categories" searches everything. Items show their icons, and sprites
    and textures show as pictures.
  * **Click** something to see it in the Inspector, read-only: a turnable 3D preview for models,
    items, NPCs, objects, graphics and identity kits (drawn by the game client), its whole
    definition, and **where it is used** (double-click a use to open that interface with the
    component selected).
  * **Double-click** an interface to open it; a sprite to open the **Sprite Previewer** (the
    group's sprites, zoom 1x-8x on a checkerboard, offsets and full size, Use for Selection,
    Export PNG, where used).
  * **Drag** from the Library into the Scene or the Hierarchy to insert it (a sprite becomes an
    image component, a model or item a model component, an NPC a chat head, an interface a
    layer), or onto an Inspector field (a sprite onto an image name, a model onto a model ID, a
    font onto a font ID, an animation onto an animation ID). Each drop is one undo step.
  * **Right-click** to add, replace or remove: sprites (a PNG as the next sprite of a group, a
    new group, or in place of one), models and songs (a file, under the next ID or in place of
    one), and map regions' terrain and objects files. These go into the Project, after a
    confirmation that names what uses them; the cache changes when the project is applied. The
    editor draws with the project's sprites straight away. Interfaces can be added to the
    project, added as a copy with new IDs, added from an .rsi file, or deleted (undoable edits).
    Items, NPCs, objects and the other definitions cannot be changed yet (they need writers for
    their formats).
* **Status bar**: what is selected, the mouse position in the interface and what it is over (or
  what a drag is doing: "Move +4, -2"), and what Undo would undo.

Every change can be undone (Cmd/Ctrl+Z) and redone (Shift+Cmd/Ctrl+Z or Ctrl+Y). The window's size
and panel sizes are remembered.

## Working with Projects

Everything you change happens in a **Project**, and the cache stays as it was until you
**apply** the project.

1. **Start.** An untitled project is open when RSPSi starts. Use **File > Open Project** or
   **Open Recent Project** to carry on with a saved one.
2. **Work.**
   - **Interfaces:** opening an interface (**File > Open Interface**, or double-clicking it in the
     Library) adds it to the project. Edit it as you like.
   - **Other assets:** to change a sprite, model, song or map file, right-click it in the Library
     and choose Replace, Remove, or Add. The change waits in the project, and the editor shows
     project sprites straight away.
   - **Keep things to hand:** anything else dragged from the Library onto the Project tab is kept
     there as a reference.
3. **Check.** The **Project** tab (in the bottom dock) marks each interface **new**, **changed**,
   **deleted** or **unchanged** against the cache, and lists the waiting changes.
   - Right-click an interface to **Revert to Cache**, or a change to take it back out.
   - Revert can be undone.
4. **Save.** **File > Save Project** (Cmd/Ctrl+S) saves the project as a folder in `projects/`.
   A changed project is also autosaved into its `history/` folder every three minutes (the last
   ten are kept).
5. **Apply.** **File > Apply Project to Cache** writes it all into the cache:
   - It lists every change first, with Cancel as the default.
   - It copies every archive and file it will change into `Saves/`.
   - It writes, with a progress bar. The window is frozen until it is done.
   - New or replaced models, songs and maps load when the game starts again, so it offers to
     restart.

Undo cannot reverse Apply. The backups in `Saves/` can, if you copy them back by hand.

## Keyboard shortcuts

Cmd on macOS, Ctrl elsewhere.

| Keys | What they do |
|---|---|
| Q, W, E, R | Select, Move, Rotate and Resize tools (in the Scene or the Hierarchy) |
| Arrows, Shift+Arrows | Nudge the selection 1 or 10 pixels (in the Scene) |
| Escape | Cancel a drag, or deselect (in the Scene) |
| Space + drag, middle button | Pan the zoomed Scene |
| Delete, Backspace | Delete the selected layers (in the Scene or the Hierarchy) |
| Shift+Delete, Shift+Backspace | Delete the selected components, offering to renumber the interface's IDs |
| Right-click (Control-click on macOS) | The component menu (Add, the clipboard, Delete), in the Scene or the Hierarchy |
| Cmd+Z, Shift+Cmd+Z (or Ctrl+Y) | Undo, redo |
| Cmd+X, C, V, D, A | Cut, copy, paste, duplicate, select all |
| Cmd+S, Shift+Cmd+S | Save the project, save it as |
| Cmd+O | Open an interface by its ID |
| Cmd+W | Close the active interface's tab |
| Cmd+F | Search the Hierarchy |
| Cmd+1, 2, 3 | Zoom the Scene |
| Cmd+P | Preview on or off |

While dragging: Shift keeps a move to one axis (or a corner resize to the same shape), and holding
Cmd turns snapping off.

## Menus

### Refresh Button (toolbar)

Restarts RSPSi, so changes made to the cache by another tool (such as Scape-Editor, which Edit >
Cache Editor starts) show. It offers to back up your work first.

### File Menu

New Project / Open Project... / Open Recent Project - Start a new project, or open a saved one
(a progress bar shows while its interfaces are put in place)

Save Project (Cmd/Ctrl+S) / Save Project As... (Shift+Cmd/Ctrl+S) - Save the project in the
projects folder

Apply Project to Cache... - Writes the project into the cache: lists everything that will change,
backs it all up to the Saves folder, then writes it with a progress bar (the window is frozen
until it is done). Models, songs and maps that changed load when the game starts again: it offers
to restart.

New Interface... - Create a new interface

Open Interface... (Cmd/Ctrl+O) - Open an interface by its ID (it joins the project)

Interface Files -\> Load All from a Cache File (.dat), Import (.rsi), Save All to a Cache File
(.dat), Export (.rsi)

Close (Cmd/Ctrl+W) - Close the active interface's tab

Exit - Offers to save the project first, if it has unsaved changes

### Edit Menu

Undo / Redo - Undo or redo the last change (Cmd/Ctrl+Z, Shift+Cmd/Ctrl+Z); the menu names it

Cut / Copy / Paste (Cmd/Ctrl+X, C, V) - Copies the selected layers and everything inside them;
Paste puts copies after the selected layer (or on top of the interface), in this or another
interface, with new IDs

Duplicate (Cmd/Ctrl+D) - Copies the selected layers in place, with new IDs

Delete Layer (Delete or Backspace, in the Scene or Hierarchy) - Takes the selected layers out of
their containers; the components stay

Delete Component... (Shift+Delete) - Deletes the selected components and everything inside them,
and offers to renumber the interface's later components so its IDs stay in order (see the
component menu, above)

Select All (Cmd/Ctrl+A) - Selects every layer of the container the selection is in

Move - Move an object on an interface

Resize - Resize an object or container on an interface

Cache Editor - Starts Scape-Editor (`scape-editor.jar`, which must be in the folder RSPSi runs
from), to edit the cache's other data; Refresh then shows its changes

Set -\>

Bounds() - Sets the width/height of selected objects automatically based
on their types

Font - Set the font ID of selected objects

Color - Set a particular type of color of selected objects

Layer -\>

Move To Top - Moves selected objects to the top of their container(s)

Move To... - Moves selected objects to a specified layer of their
container(s)

Move To Bottom - Moves selected objects to the bottom of their
container(s)

Duplicate As... - Duplicates the selected object(s) to an ID you choose (a container's copy
shares its children; Edit > Duplicate copies them too)

Find Layer - Moves to the Hierarchy's search box (Cmd/Ctrl+F)

Deselect - Selects the interface itself, so no layer is selected (Esc in the Scene)

### View Menu

\[ \] Preview - Lets you use the interface as a player would; off, clicks select (Cmd/Ctrl+P)

\[ \] Reference - Whether the referenced image is to be drawn

\[ \] Outline - Whether an outline around the selected object(s) is to
be drawn

\[ \] - Shaded - Whether a shaded box is to be drawn within the outline
of the selected object(s)

Set Reference - Lets you browse for a reference image

Set Region - Lets you change the region for the interface to be drawn
(Screen, Inventory, Chatbox, Fullscreen)

Zoom -\> 1x, 2x, 3x - Scales the Scene (Cmd/Ctrl+1, 2, 3)

### Interface Menu

Insert -\>

Existing Object - Insert an object that already exists

New Object - Insert a new object of a specified id and type

Align -\> Left, Centre, Right, Top, Middle, Bottom (to each other's bounds; a single layer, in
its container), and Distribute Horizontally / Vertically (equal gaps, three or more layers)

Fix IDs() - Attempts to fix broken ids/parentIds of the current
interface as well as its children if specified

Export Selected - Lets you export specific objects of an interface which
you can later import

### Tools Menu

Select / Move / Rotate / Resize (Q, W, E, R) - The Scene tool

\[ \] Snap - Whether moving and resizing snap; Grid Size... sets the grid

Options -\> Media.jag location - Draw interface sprites from another media.jag instead of the
cache's own

Backup Modifications to RSI File / DAT File - After every change, also write the open interface
(.rsi) or every interface (.dat) to the Saves folder

### Help Menu

Help - The version, credits, and where these instructions are

## Troubleshooting

- **The Scene stays black, or nothing loads.**
  - Check that the cache is in `.file_store/.cache/` and is a 317 to 377 cache.
  - The Console tab (bottom dock) shows what went wrong.
- **A shortcut does nothing.** Most single-key shortcuts (Q, W, E, R, Delete, the arrows) only
  work when the Scene or the Hierarchy has the keyboard. Click in it first.
- **Clicks in the Scene do nothing to the interface.** Preview mode is on, so the game has the
  mouse. Turn it off with Cmd/Ctrl+P, or the Preview button.
- **A sprite group shows as "#" and a number.** The cache stores sprite group names only as
  hashes, so RSPSi shows a group by name only when the name is known. A known name is one the
  client uses, one interfaces use, or one you gave the group when adding it.
- **An added model doesn't show.** The game sees new models after it starts again. Use the
  Refresh button, or say yes when Apply offers to restart.
- **Getting the old cache back:** every Apply first copies what it changes into `Saves/`, with the
  date and time in each file's name.

## For developers: code layout

- `src/main/java/client/`: the game client (from the old_scape project). The editor runs it
  offline (`Game.offline`), embedded in its window, reading everything from `.file_store/.cache/`.
  Interfaces are `client.IfType`s, and the editor uses the client's names for their fields.
- `src/main/java/rspsi/`: the editor's model.
  - `Main` starts it, and knows its version (from `version.properties`, which the build fills
    in from `build.gradle.kts`). `Editor` holds the open interfaces (`Document`s: what is selected in each,
    where it is shown, a `Region`; a selected object is a `Selected`, a component and where it
    sits as a layer) and the view options. `History` is undo and redo; `Settings`
    remembers the layout, the tool and snapping, and recent projects.
  - `Interfaces` finds, creates and restructures interfaces; `InterfaceCodec` reads and writes the
    interface format (.dat and .rsi files, and the cache's interface archive); `IfTypeBean` is
    what the property sheet edits; `Layers` is the edits the tools, toolbar and menus share
    (nudging, deleting layers or components with renumbering, the clipboard, aligning,
    inserting); `Media` has the fonts and images;
    `Backups` writes to the Saves folder; `Log` prints messages (the Console shows them); `Launcher` restarts the editor (and starts the cache
    editor).
  - `rspsi.scene`: where everything is drawn (`SceneLayout`, for clicking), the Scene tools
    (`Tool`) and snapping (`Snap`).
  - `rspsi.library`: the Library's index and search (`Library`, `Category`, `Asset`), what the
    Inspector shows for things in it (`Definitions`), pictures drawn by the client (`Previews`),
    and running that work on the game thread (`GameThread`).
  - `rspsi.project`: the Project (`Project`, with its `CacheChange`s), the cache's interfaces to
    compare with (`Baseline`), and applying a project to the cache (`Apply`).
  - `rspsi.cache`: the cache's files: .jag archives (`JagArchive`), the archives the editor uses
    (`Archives`), sprites (`MediaArchive`, and changing them: `Sprites`), and the file stores'
    files with the version list (`StoreFiles`).
- `src/main/java/rspsi/gui/`: the window. `Workspace` (the window, and the game client whose
  screen is the Scene), `EditorMenuBar`, `EditorToolBar`, `DocumentTabs`, `HierarchyPanel`,
  `PropertyPanel` and `ScriptEditor` (the Inspector's tabs), `AssetInspector` (the Inspector for a
  Library asset), `SceneMouse` and `Gizmo` (the Scene's mouse and tool handles), `ComponentMenu`
  (the right-click menu) and `AssetChooser` (its Library picker), `LibraryPanel`,
  `LibraryDrag`, `ModelPreview`, `SpritePreviewer`, `CacheActions` (the Library's changes to the
  cache), `ProjectPanel`, `ProjectActions`, `ProgressDialog`, `ConsolePanel`, `StatusBar`,
  `Shortcuts`, `Icons`, `OptionsDialog` and `FileChooser`. The menus' actions are in
  `rspsi.gui.action` (`FileActions`, `EditActions`, `ViewActions`, `InterfaceActions`).
- `tests/`: the test harnesses (`./gradlew allTests`); see tests/README.md.
