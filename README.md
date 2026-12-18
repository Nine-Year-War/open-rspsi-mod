# RSPSi

An interface editor for RuneScape private servers of the 317 to 377 era, laid out like a modern
game-engine editor. It builds on RSPSi V2 (see [Development history](#development-history)), and
runs the game client itself, so what you edit is drawn exactly as the game draws it.

**Version 2.5.5F.**

- Several interfaces open at once, each in a tab, with the Hierarchy of its layers on the left and
  the Inspector on the right.
- Select in the Scene; move, resize and rotate with the Q, W, E and R tools, with snapping, guides,
  nudging, align and distribute. Cut, copy, paste and duplicate, across interfaces. Undo for
  everything.
- A Library of the whole cache (interfaces, sprites, items, NPCs, objects, models, animations,
  maps and more), searchable, with 3D previews drawn by the game client and "where used" for
  anything. Drag from it into an interface.
- Projects: the work in progress, kept apart from the cache until you apply it. Sprites, models,
  songs and map files can be added, replaced or removed through the project; Apply to Cache backs
  everything up first.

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

That makes `build/libs/RSPSi-2.5.5F.jar`, and `build/distributions/RSPSi-2.5.5F.zip` (and .tar)
with start scripts for macOS, Linux and Windows.

**What it writes**, relative to the folder it runs in:

- `projects/`: saved projects (each a folder: `project.json`, `interfaces.rsi`, `assets/`, and
  `history/` with autosaves);
- `Saves/`: backups, made before anything in the cache is changed, and by Tools > Backup
  Modifications;
- the cache in `.file_store/.cache/`, only when you apply a project to it;
- the window's layout, the tool and snapping, and recent projects, in your Java preferences.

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


### Keyboard shortcuts

Cmd on macOS, Ctrl elsewhere.

| Keys | What they do |
|---|---|
| Q, W, E, R | Select, Move, Rotate and Resize tools (in the Scene or the Hierarchy) |
| Arrows, Shift+Arrows | Nudge the selection 1 or 10 pixels (in the Scene) |
| Escape | Cancel a drag, or deselect (in the Scene) |
| Space + drag, middle button | Pan the zoomed Scene |
| Delete, Backspace | Delete the selected layers (in the Scene or the Hierarchy) |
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

#### Refresh Button (toolbar)

Restarts RSPSi, so changes made to the cache by another tool (such as Scape-Editor, which Edit >
Cache Editor starts) show. It offers to back up your work first.

#### File Menu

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

#### Edit Menu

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

#### View Menu

\[ \] Preview - Lets you use the interface as a player would; off, clicks select (Cmd/Ctrl+P)

\[ \] Reference - Whether the referenced image is to be drawn

\[ \] Outline - Whether an outline around the selected object(s) is to
be drawn

\[ \] - Shaded - Whether a shaded box is to be drawn within the outline
of the selected object(s)

Set Reference - Lets you browse for a reference image

Set Region - Lets you change the region for the interface to be drawn
(GameScreen, Inventory, Chatbox, Fullscreen)

#### Interface Menu

Insert -\>

Existing Object - Insert an object that already exists

New Object - Insert a new object of a specified id and type

Align -\> Left, Centre, Right, Top, Middle, Bottom (to each other's bounds; a single layer, in
its container), and Distribute Horizontally / Vertically (equal gaps, three or more layers)

Fix IDs() - Attempts to fix broken ids/parentIds of the current
interface as well as its children if specified

Export Selected - Lets you export specific objects of an interface which
you can later import

#### Tools Menu

Select / Move / Rotate / Resize (Q, W, E, R) - The Scene tool

\[ \] Snap - Whether moving and resizing snap; Grid Size... sets the grid

Options -\> Media.jag location - Draw interface sprites from another media.jag instead of the
cache's own

Backup Modifications to RSI File / DAT File - After every change, also write the open interface
(.rsi) or every interface (.dat) to the Saves folder

#### Help Menu

Help - The original RSPSi notes and credits

## Development history

**Starting point: RSPSi V2.** RSPSi began as Benjamin Rea's interface editor ("BenjarRSPSi", with
code dating back to 2011), and this project starts from its V2 release as shared on Rune-Server
([RSPSi V2 - Thee Interface Editor](https://rune-server.org/threads/rspsi-v2-thee-interface-editor-updated.706055/)).
V2 was a Swing editor wrapped around an embedded, obfuscated 317 game client. It had a layer tree,
a property sheet, a Values Editor for an interface's client scripts, a Magnifier (locked in place
with the `/lockmag` chat command), menus to load and save interfaces from the cache, from .dat
interface files and as .rsi exports, to insert, move, resize, recolour, reorder and duplicate
layers, and a Refresh button for working alongside Scape-Editor, a separate cache tool.

**Modernisation (before the phases).** The build moved to Gradle 9.9.4 and JDK 27, and the
project went into git. A scan of the code found bugs, which were fixed: menu toggles, saving,
Refresh, the Values Editor, and the property sheet writing a newly selected interface's values
into the one selected before it. The obfuscated client was replaced by the readable old_scape 317
client, run offline and embedded in the editor's window, so the editor no longer carries its own
copy of the client. The editor was then restructured, renamed and documented in that client's
style. Two long-standing faults were fixed: the Fullscreen region resized interfaces, and Layer >
Move To with +n or -n moved to a layer instead of by it. The client's music was muted in the
editor.

**Phase 1: layout and foundations.** The window was laid out like a game-engine editor: the
Hierarchy on the left, tabs for several open interfaces over the Scene, the Inspector on the right
(the property sheet, grouped into General, Transform, Appearance and Behaviour, with the Values
Editor folded in as its Scripts tab), and a dock along the bottom with a Console. Undo and redo
came to every edit. The Magnifier gave way to zooming the Scene (1x to 3x). A status bar shows
what is selected and where the mouse is, and the window's size and layout are remembered.

**Phase 2: selecting in the Scene.** Clicking in the Scene now selects what is under the mouse,
with hover outlines, Shift- and Cmd-click to add, box selection, and Alt-click to cycle through
components stacked on top of each other. The Hierarchy and the Scene stay in step. The Hierarchy
gained an eye per layer (to hide it while editing), dragging to reorder layers or move them into
another container (keeping their place on screen), and a search box. Preview mode hands the mouse
and keyboard to the game, to try an interface as a player would. A review after this phase
rebuilt the Hierarchy's dragging (it had failed with a real mouse), added Keep Shown to show
interfaces from different regions together (a bank beside an inventory), and fixed the bugs the
review found.

**Phase 3: the toolkit.** The Q, W, E and R tools (Select, Move, Rotate and Resize) work as in
Unity, with handles drawn over the selection. Moves and resizes snap to the container, to
neighbouring components and to a grid, with guide lines to show what they snapped to. Arrow keys
nudge; there are align and distribute; and cut, copy, paste and duplicate work across interfaces,
giving copies new IDs. Each drag is a single undo step. Afterwards, positions and sizes were
limited to what the interface format can store, after a check showed that values out of range
were saved wrapped round.

**Phase 4: the Library.** The bottom dock gained a Library of everything in the cache, by
category, with search. Choosing something shows it in the Inspector, read-only: its definition,
where it is used, and a preview drawn by the game client (turnable 3D models, item icons, font
samples, sprites). A Sprite Previewer shows a sprite group close up. Things can be dragged from
the Library into the Scene, the Hierarchy or an Inspector field. Under the hood, the editor gained
its own reader and writer for the cache's archives and sprites, checked byte for byte and pixel
for pixel against the client, and the client's file store was fixed so its stores no longer share
one buffer.

**Phase 5: Projects.** Work now happens in a Project, kept apart from the cache until it is
applied: an untitled one at start, saved as a folder, autosaved, and listed in a Project tab that
marks each interface new, changed, deleted or unchanged against the cache (with revert).
Sprites, models and songs can be added, replaced or removed, and map files replaced or removed,
through the project; the editor shows project sprites at once. Apply to Cache lists every
change, backs everything up, and writes it with a progress bar while the window waits.

**2.5.5F: tidy-up for GitHub.** A pass over the code and documentation without changing how the
editor behaves: names made to match what the editor calls things (the Hierarchy's panel is
`HierarchyPanel`), the Scene's geometry moved into its own package (`rspsi.scene`), the cache
helpers split by what they do (`Sprites`, `Archives`), code left unused by earlier phases removed,
the build named RSPSi with this version, and this README rewritten. Phase 6 (the workspace
layout, help, and prefabs) is planned in `docs/phase-6-plan.md`.

## Code layout

- `src/main/java/client/`: the game client (from the old_scape project). The editor runs it
  offline (`Game.offline`), embedded in its window, reading everything from `.file_store/.cache/`.
  Interfaces are `client.IfType`s, and the editor uses the client's names for their fields.
- `src/main/java/rspsi/`: the editor's model.
  - `Main` starts it. `Editor` holds the open interfaces (`Document`s: what is selected in each,
    where it is shown, a `Region`) and the view options. `History` is undo and redo; `Settings`
    remembers the layout, the tool and snapping.
  - `Interfaces` finds, creates and restructures interfaces; `InterfaceCodec` reads and writes the
    interface format (.dat and .rsi files, and the cache's interface archive); `IfTypeBean` is
    what the property sheet edits; `Layers` is the edits the tools, toolbar and menus share
    (nudging, deleting, the clipboard, aligning, inserting); `Media` has the fonts and images;
    `Backups` writes to the Saves folder; `Launcher` restarts the editor.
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
  Library asset), `SceneMouse` and `Gizmo` (the Scene's mouse and tool handles), `LibraryPanel`,
  `LibraryDrag`, `ModelPreview`, `SpritePreviewer`, `CacheActions` (the Library's changes to the
  cache), `ProjectPanel`, `ProjectActions`, `ProgressDialog`, `ConsolePanel`, `StatusBar`,
  `Shortcuts`, `Icons`, `OptionsDialog` and `FileChooser`. The menus' actions are in
  `rspsi.gui.action`.
- `docs/`: `interface-editor-plan.md` (the plan the phases follow, with notes on how each was
  built) and `phase-6-plan.md` (the next phase).

## Credits

From the original RSPSi:

- Benjamin Rea - RSPSi.
- Robin Spud - for being super sexy and helping me out.
- Peter - Reference of his interface editor, basic design layout idea.
- FileChooserDemo2.java - ImagePreview.java
- Advocatus - Gradle Build + Updates
- Crazy Panda - Scape-Editor
- Snow Essence - Backup & Refresh Options for Scape Editor. Added Title Plugin to Scape-Editor
- Thing1 - For his kind words & encouragement =)

Since then: the game client is from the old_scape project.

## Licence

RSPSi V2 did not come with a licence file, and this repository does not have one yet. Until one is
added, ask before reusing the code in other projects.
