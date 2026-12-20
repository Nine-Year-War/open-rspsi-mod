# Tests

The editor's tests are harnesses: small programs that load the cache (or start the editor), do
something, and print one line per check, `PASS ...` or `FAIL ...`. Gradle runs each one as its own
program, in a sandbox folder of its own, and fails the build if any check fails.

## Running them

You need a 317 cache in `.file_store/.cache/`, as for running the editor. The tests never write to
it: each harness gets a fresh copy. They use the game's standard interfaces, so the cache needs
them: the bank (5292), trade (2851), skills (3917) and equipment (1644) among others. Your own edits
to other interfaces don't matter.

```
./gradlew headlessTests    # the logic, without a window (about 15 seconds)
./gradlew liveTests        # the editor itself, driven by mouse and key events (about 8 minutes)
./gradlew allTests         # both
```

Options:

- `-Ptests=ComponentMenuTest,HistoryTest` runs only those harnesses.
- `-PtestCache=<folder>` uses a cache from another folder.

Each harness prints a summary line, for example:

```
ok   ComponentDeleteTest           98 passed, 0 failed (1s)
FAIL LibraryDragTest               10 passed, 2 failed (19s)
       FAIL dragging over the Hierarchy marks the row : null
```

A harness also fails if the editor logs an error (a `SEVERE:` line) while it runs, even one the
editor carried on from, as it does when a frame fails to draw.

The full output of each run is in `build/test-runs/<name>/test.log`. The sandbox the harness ran in
is next to it, with anything it wrote: projects, backups, exported files and screenshots.

The live tests open the editor's window, but do not take the keyboard. Key presses go straight
to the Scene or the Hierarchy rather than through the window focus, so you can keep working while
they run. They use their own settings (see `rspsi.Settings`), so your window layout, tool and
recent projects are left alone.

## The harnesses

`tests/src/rspsi/test/`:

- `Harness`: what every harness shares. It has `check`, `finish` (the exit code), a watchdog that
  fails a harness that hangs, and loading the cache without the editor.
- `LiveHarness`: for harnesses that drive the editor. It starts the editor with fresh settings, and
  has mouse, right-click and Control-click helpers, key presses, menus and popups, Hierarchy rows,
  and answers to dialogs, queued in order.

`headless/` (no window):

| Harness | What it checks |
|---|---|
| `ComponentDeleteTest` | Delete Component, in every case. Renumbering the interface's IDs; layers, hover delegates and inventory scripts following the moves; shared components; nested tabs; deleting everything; exact undo and redo. |
| `ComponentAddTest` | Adding components: the IDs they take, paste and duplicate IDs, no free ID, positions out of range, existing interfaces never inside themselves, and every kind saving and loading back. |
| `ComponentProjectTest` | Deleted and renumbered components through a Project: saved, reopened over the cache, and applied to it. |
| `HistoryTest` | Undo and redo restore every interface exactly, for each kind of edit. |
| `ToolkitTest` | Snapping, nudging, the clipboard, duplicate, delete, align and distribute. |
| `ExportTest` | Saving every interface: it reloads to the same bytes, through a file and through the game client's own loader. With `-Drspsi.test.exportSha=<prefix>` it also compares the export to a known one. |
| `CacheRoundTripTest` | Positions and sizes written to the cache, read back by the client, including the format's limits. |
| `FixesTest` | Past bug fixes, and every Inspector property writing what it reads. |
| `MediaTest` | Reading sprites from the media archive. |
| `AssetsTest` | Adding and removing sprites in the media archive, read back by the client. |
| `ProjectTest` | Projects: changes against the cache, saving and reading, reopening, and applying with backups. |

`live/` (the editor's window):

| Harness | What it checks |
|---|---|
| `ComponentMenuTest` | The right-click menu in the Scene and the Hierarchy (and Control-click on macOS): every Add item, the Library choosers, both deletes, Shift+Delete and Delete, the Edit menu, hidden layers and other tabs after a renumbering, Preview, and undoing everything. |
| `InterfacesDrawTest` | Every interface in the cache, opened and drawn: no errors, the character design's model shows, and drawing changes nothing that would be saved. |
| `SelectionChangesNothingTest` | Selecting every row of five interfaces changes nothing. |
| `SceneSelectionTest` | Selecting in the Scene, the Hierarchy's eyes and search, moving layers, Preview. |
| `HierarchyTest` | Dragging layers in the Hierarchy with mouse events, regions, nested tabs, Keep Shown, and keys while typing. |
| `SceneToolsTest` | The Scene tools (Q, W, E, R), snapping, nudging, the clipboard keys, align, and panning. |
| `LibraryTest` | The Library, the asset Inspector and the Sprite Previewer. |
| `LibraryDragTest` | Dragging from the Library into the Scene, the Hierarchy and the Inspector. |
| `ProjectLiveTest` | Projects through the editor: the Project tab, asset changes, save, open, and Apply with progress. |

## Writing one

Put it in `headless/` or `live/`, in a class whose name ends in `Test`, and give it a `main`.
Gradle finds it from there.

- **A headless harness** extends `Harness`. It calls `watchdog(seconds)` and
  `loadInterfaces(false)`, then `check(...)` for each thing it verifies, and ends with `finish()`.
- **A live harness** extends `LiveHarness`. It calls `startEditor(seconds)`, and drives the editor
  with `rightClick`, `key`, `choose(menu, "Add", "Box")` and the other helpers. For each dialog the
  next step will open, queue an answer first: `answers.add(button("OK"))`.

Compare whole states with `all()`, which returns every interface encoded. A harness that undoes
everything it did should end with the same bytes it started with.
