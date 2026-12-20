# RSPSi 2.5.6S

RSPSi is an interface editor for RuneScape private servers of the 317 to 377 era. Version 2.5.6S
brings Benjar's RSPSi V2 into the style of a modern game-engine editor:
- **Workspace:** several interfaces open at once, with a Hierarchy, a Scene and an Inspector.
- **Scene tools:** Q, W, E and R tools with snapping, and undo for everything.
- **Library:** the whole cache, searchable, with 3D previews.
- **Projects:** keep your work apart from the cache until you choose to apply it.
- **Component menu:** right-click to add any kind of component, or to delete components and keep
  the interface's IDs in order.

The editor runs the game client itself, so an interface looks exactly as the game will draw it.

## Quick start

1. Install a JDK, version 17 or newer. Gradle uses it to start, then downloads JDK 27 for the
   editor if you don't have it.
2. Put a standard 317 to 377 cache (`main_file_cache.dat`, `.idx0` to `.idx4`) in
   `.file_store/.cache/`.
3. Run `./gradlew run` (on Windows, `gradlew.bat run`).

**[docs/INSTRUCTIONS.md](docs/INSTRUCTIONS.md)** explains everything in detail: the window, the
tools, the Library, Projects, every menu and shortcut, and the code layout.
**[docs/CHANGELOG.md](docs/CHANGELOG.md)** lists every change, version by version.
**[tests/README.md](tests/README.md)** explains the tests (`./gradlew allTests`).

## Versions

**RSPSi V2** (the starting point). Benjar's Swing interface editor, built around an embedded 317
game client. It has a layer tree, a property sheet, a Values Editor for client scripts and a
Magnifier, and it loads and saves interfaces from the cache, .dat files and .rsi exports.

**0.0.x: modernisation.**
- **Build:** Gradle 9.9.4 and JDK 27.
- **Bug fixes:** menus, saving, Refresh and the Values Editor.
- **Client:** moved onto the readable old_scape 317 client.
- **Code:** restructured and documented in that client's style.

**0.1.0: layout and foundations (Phase 1).**
- **Layout:** an engine-style window, with several interfaces open in tabs.
- **Inspector:** properties grouped into sections, with the Values Editor as its Scripts tab.
- **Editing:** undo and redo for every change, and the Scene can be zoomed.
- **Window:** a Console, a status bar, and the layout remembered between runs.

**0.2.0: selecting in the Scene (Phase 2).**
- **Selecting:** click, Shift- or Cmd-click, box select, and Alt-click to cycle through stacked
  components, kept in step with the Hierarchy.
- **Hierarchy:** an eye on each layer to hide it, drag to reorder layers or move them into a
  container, and a search box.
- **Preview mode:** try the interface as a player would.

**0.2.1: review.**
- **Fixed:** dragging layers in the Hierarchy with a real mouse.
- **Added:** Keep Shown, to show interfaces from different regions together.
- **Fixed:** several smaller bugs.

**0.3.0: the toolkit (Phase 3).**
- **Tools:** Select, Move, Rotate and Resize (Q, W, E, R) with handles on the selection.
- **Snapping:** to the container, to neighbours and to a grid, with guide lines.
- **Layout:** nudging with the arrow keys, align and distribute.
- **Clipboard:** cut, copy, paste and duplicate, across interfaces.

**0.3.1: format limits.** Positions and sizes are kept to what the interface format can store.

**0.4.0: the Library (Phase 4).**
- **Library:** every category in the cache, with search.
- **Inspector:** read-only definitions, "where used", and client-drawn previews.
- **Sprite Previewer:** a sprite group up close.
- **Drag and drop:** from the Library into the Scene, the Hierarchy or the Inspector.
- **Assets:** adding and removing assets in the cache.

**0.5.0: Projects (Phase 5).**
- **Projects:** your work is kept apart from the cache, saved as a folder, and autosaved.
- **Project tab:** marks each interface new, changed, deleted or unchanged against the cache, and
  can revert one.
- **Asset changes:** sprites, models, songs and map files are changed through the project.
- **Apply to Cache:** writes the project, with backups and a progress bar.

**2.5.5F: release.**
- **Tidy-up:** names and packages made consistent, unused code removed, no change in behaviour.
- **Documentation:** new docs (this README, the instructions and the changelog).
- **Next:** Phase 6 reworks the workspace layout and help, and adds prefabs.

**2.5.6S: maintenance.**
- **Component menu:** right-click a component to add any kind of component where you clicked, or
  to delete components and renumber the interface's IDs so they stay in order.
- **Tests:** the test suite is part of the project, run by Gradle (`./gradlew allTests`).
- **Maintenance:** the version shows in the window title and Help, and the docs match the code.

## Credits

RSPSi was created by **Benjar (Benjamin Rea)**. His original credits:
- Robin Spud - for being super sexy and helping me out.
- Peter - Reference of his interface editor, basic design layout idea.
- FileChooserDemo2.java - ImagePreview.java
- Advocatus - Gradle Build + Updates
- Crazy Panda - Scape-Editor
- Snow Essence - Backup & Refresh Options for Scape Editor. Added Title Plugin to Scape-Editor
- Thing1 - For his kind words & encouragement =)

The game client comes from the old_scape project.

## Licence

RSPSi V2 did not come with a licence file, and this repository doesn't have one yet. Until one is
added, please ask before reusing the code in other projects.
