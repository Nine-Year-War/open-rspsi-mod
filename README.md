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
  * `Main` starts it; `Editor` holds what is open and selected, where it is shown (`Region`) and
    the view options.
  * `Interfaces` finds, creates and restructures interfaces; `InterfaceCodec` reads and writes the
    interface format (.dat and .rsi files, and the cache's interface archive); `Media` has the
    fonts and images; `Backups` writes to the Saves folder; `Launcher` restarts the editor.
  * `IfTypeBean` is what the property sheet edits.
* `src/main/java/rspsi/gui/` - the window: `Workspace` (the window, and the game client whose
  screen shows the interface), `EditorMenuBar`, `LayerTree`, `PropertyPanel`, `ScriptEditor`,
  `Magnifier`, `OptionsDialog` and `FileChooser`. The menus' actions are in `rspsi.gui.action`.

# Features & what they do.

## CHATBOX COMMANDS:

/lockmag - Locks the magnifier at the current x/y of your mouse inside
the client area

## MENU ITEMS:

### Refresh Button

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

### View Menu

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

\[ \] Magnifier - Whether the magnifier tool is to be shown

\[ \] Script Editor - Whether the script editor is to be shown: it edits the selected
object's client scripts (`scripts`), and the `scriptComparator`/`scriptOperand` pairs that
decide its state. (It was called the Values Editor.)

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