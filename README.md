# Instructions
Place a standard 317-377 cache (no new model headers etc) in .file_store/.cache/

# Building & Running
Requires any JDK 17+ to launch Gradle (Gradle 9.9.4 via the wrapper). The project compiles
and runs on JDK 27; if it isn't installed, Gradle downloads it automatically.

    ./gradlew run      # launch the editor from the project root
    ./gradlew build    # compile and produce build/libs/ and build/distributions/

# Code layout
* `src/main/java/client/` - the game client (from the old_scape project). The editor runs it
  offline (`Game.offline`), embedded in its window, reading everything from `.file_store/.cache/`.
  Interfaces are `client.IfType`s, and the editor uses the client's names for their fields.
* `src/main/java/rspsi/` - the editor:
  * `Main` starts it; `Editor` holds the open interfaces (`Document`s: what is selected in each,
    and where it is shown, a `Region`) and the view options; `History` is undo and redo;
    `Settings` remembers the window layout, the tool and snapping.
  * `Interfaces` finds, creates and restructures interfaces; `InterfaceCodec` reads and writes the
    interface format (.dat and .rsi files, and the cache's interface archive); `Media` has the
    fonts and images; `Backups` writes to the Saves folder; `Launcher` restarts the editor.
  * `IfTypeBean` is what the property sheet edits.
  * `rspsi.library`: the Library's index and search (`Library`, `Category`, `Asset`), what the
    Inspector shows for things in it (`Definitions`), pictures drawn by the client (`Previews`),
    and running that work on the game thread (`GameThread`).
  * `rspsi.cache`: reading and writing .jag archives (`JagArchive`), sprites (`MediaArchive`), the
    file stores' files with the version list (`StoreFiles`), and changing sprites (`CacheAssets`).
  * `rspsi.project`: the Project (`Project`, with its `CacheChange`s), the cache's interfaces to
    compare with (`Baseline`), and applying a project to the cache (`Apply`).
  * `SceneLayout` works out where everything is drawn (for clicking); `Tool` is the Scene tools;
    `Snap` is snapping; `Layers` is the edits the tools, toolbar and menus share (nudging,
    deleting, the clipboard, aligning and distributing).
* `src/main/java/rspsi/gui/` - the window: `Workspace` (the window, and the game client whose
  screen shows the interface), `EditorMenuBar`, `EditorToolBar`, `DocumentTabs`, `LayerTree`
  (the Hierarchy), `PropertyPanel` and `ScriptEditor` (the Inspector), `SceneMouse` and `Gizmo`
  (the Scene's mouse and tool handles), `Icons`, `LibraryPanel`, `LibraryDrag`, `AssetInspector`,
  `ModelPreview`, `SpritePreviewer`, `CacheActions`, `ProjectPanel`, `ProjectActions`,
  `ProgressDialog`, `ConsolePanel`, `StatusBar`, `Shortcuts`,
  `OptionsDialog` and `FileChooser`. The menus' actions are in
  `rspsi.gui.action`.
* `docs/interface-editor-plan.md` - where the editor is heading, and in what order.

# The window

* **Toolbar**: Refresh, Undo/Redo, the four Scene tools, Snap and the grid size, Align and
  Distribute, the active interface's Region, Zoom (1x-3x) and Preview.
* **Hierarchy** (left): every open interface and its layers. Selecting layers selects them for
  editing; selecting in another interface switches to it.
  * The **eye** beside a layer hides or shows it in the Scene (editor-only: not saved).
  * **Drag** layers to reorder them (a blue line shows where they will go), or onto a
    container's row to move them into it (they keep their place on screen). Escape cancels.
  * The **search box** (Cmd/Ctrl+F) finds layers by ID, type, text or image name; Enter finds
    the next one.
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

# Features & what they do.

## MENU ITEMS:

### Refresh Button (toolbar)

Button reloads RSPSi so changes in Scape Editor are reflected on RSPSi. Remember to save your work.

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

Delete (Delete or Backspace, in the Scene or Hierarchy) - Takes the selected layers out of their
containers

Select All (Cmd/Ctrl+A) - Selects every layer of the container the selection is in

Move - Move an object on an interface

Resize - Resize an object or container on an interface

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
(GameScreen, Inventory, Chatbox, Fullscreen)

Interface Menu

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

(The Magnifier is replaced by View > Zoom. The Script Editor, which edits the selected object's
client scripts (`scripts`) and the `scriptComparator`/`scriptOperand` pairs that decide its
state, is the Inspector's Scripts tab. It was called the Values Editor.)

Options -\>

Media.jag location - You can browse for a media.jag that you wish to use

Help - Shows a help window



# Credits:
* Robin Spud - for being super sexy and helping me out.
* Peter - Reference of his interface editor, basic design layout idea.
* FileChooserDemo2.java - ImagePreview.java
* Advocatus - Gradle Build + Updates
* Crazy Panda - Scape-Editor
* Snow Essence - Backup & Refresh Options for Scape Editor. Added Title Plugin to Scape-Editor
* Thing1 - For his kind words & encouragement =)