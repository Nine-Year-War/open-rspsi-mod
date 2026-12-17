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
    `Settings` remembers the window layout.
  * `Interfaces` finds, creates and restructures interfaces; `InterfaceCodec` reads and writes the
    interface format (.dat and .rsi files, and the cache's interface archive); `Media` has the
    fonts and images; `Backups` writes to the Saves folder; `Launcher` restarts the editor.
  * `IfTypeBean` is what the property sheet edits.
* `src/main/java/rspsi/gui/` - the window: `Workspace` (the window, and the game client whose
  screen shows the interface), `EditorMenuBar`, `EditorToolBar`, `DocumentTabs`, `LayerTree`
  (the Hierarchy), `PropertyPanel` and `ScriptEditor` (the Inspector), `ConsolePanel`,
  `StatusBar`, `Shortcuts`, `OptionsDialog` and `FileChooser`. The menus' actions are in
  `rspsi.gui.action`.
* `docs/interface-editor-plan.md` - where the editor is heading, and in what order.

# The window

* **Toolbar**: Refresh, Undo/Redo, the active interface's Region, Zoom (1x-3x) and Preview.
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
  * **Preview** (toolbar, or Cmd/Ctrl+P) hands the mouse and keyboard to the game, to try the
    interface as a player would (hover effects, clicks, scrolling). In Edit mode (Preview off)
    the game does not react to the mouse.
* **Inspector** (right): **Properties**, grouped into General, Transform (including the layer's
  x/y), Appearance and Behaviour; and **Scripts**, the selected object's client scripts.
* **Dock** (bottom): the **Console** (everything printed, including errors). The Library and
  Project come in later phases.
* **Status bar**: what is selected, the mouse position in the interface and what it is over, and
  what Undo would undo.

Every change can be undone (Cmd/Ctrl+Z) and redone (Shift+Cmd/Ctrl+Z or Ctrl+Y). The window's size
and panel sizes are remembered.

# Features & what they do.

## MENU ITEMS:

### Refresh Button (toolbar)

Button reloads RSPSi so changes in Scape Editor are reflected on RSPSi. Remember to save your work.

### File Menu

New - Lets you create a new interface

Load -\>

From Cache - Load an interface from the currently loaded interfaceCache

From Cache File - Load a new interfaceCache from a .dat file

Import - Import an exported interface to the interfaceCache from a .rsi
file

Save -\>

To Cache - Lets you save the currently loaded interfaceCache to your own
cache

To Cache File - Save the currently loaded interfaceCache to a .dat file
in original format

Export - Export an interface to a .rsi file which you can later import

Exit - \*Duh\* Prompts the editor for exit

### Edit Menu

Undo / Redo - Undo or redo the last change (Cmd/Ctrl+Z, Shift+Cmd/Ctrl+Z); the menu names it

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

Duplicate - Duplicates the selected object(s) to a specified id

Remove - Removes an object from its container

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

Fix IDs() - Attempts to fix broken ids/parentIds of the current
interface as well as its children if specified

Export Selected - Lets you export specific objects of an interface which
you can later import

### Tools Menu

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