package rspsi.gui;

import java.awt.Component;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

import rspsi.Editor;
import rspsi.History;
import rspsi.scene.Tool;

/**
 * The editor's keyboard shortcuts, for the whole window. They are caught before any component
 * sees them: the game screen is an AWT canvas, which Swing's menu shortcuts do not reach, and
 * handling them here means a shortcut never runs twice.
 *
 * <p>Anywhere in the window (but see the text field rule below):
 * <ul>
 * <li>Cmd/Ctrl+Z undo; Shift+Cmd/Ctrl+Z and Ctrl+Y redo</li>
 * <li>Cmd/Ctrl+S save the project (Shift: save as); Cmd/Ctrl+O open an interface</li>
 * <li>Cmd/Ctrl+W close the active interface; Cmd/Ctrl+1, 2, 3 zoom; Cmd/Ctrl+P Preview;
 * Cmd/Ctrl+F search the Hierarchy</li>
 * </ul>
 * In the Scene or the Hierarchy (as in Unity, so the keys still type in text fields):
 * <ul>
 * <li>Q, W, E, R pick the Select, Move, Rotate and Resize tools</li>
 * <li>Delete or Backspace deletes the selected layers</li>
 * <li>Cmd/Ctrl+C, X, V, D, A copy, cut, paste, duplicate and select all</li>
 * </ul>
 * In the Scene while editing:
 * <ul>
 * <li>the arrow keys nudge the selection 1 pixel (Shift: 10)</li>
 * <li>Space held: dragging pans the Scene</li>
 * <li>Escape cancels a drag, or else selects the interface itself (deselects)</li>
 * </ul>
 * While typing in a text field, Cmd/Ctrl+Z and Y do nothing to the interfaces, and the clipboard
 * keys are the text field's.
 */
public final class Shortcuts implements KeyEventDispatcher {

    private final Workspace workspace;

    private Shortcuts(Workspace workspace) {
        this.workspace = workspace;
    }

    /** Starts handling the shortcuts for the workspace's window. */
    public static void install(Workspace workspace) {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(new Shortcuts(workspace));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        Window window = SwingUtilities.getWindowAncestor(event.getComponent());
        if ((event.getComponent() != workspace.getWindow()) && (window != workspace.getWindow())) {
            return false; // a dialog of its own, such as a file chooser
        }
        Component focus = event.getComponent();
        boolean scene = focus == workspace;
        boolean tree = focus == workspace.hierarchy.getTree();

        if (event.getID() == KeyEvent.KEY_RELEASED) {
            if (event.getKeyCode() == KeyEvent.VK_SPACE) {
                workspace.setSpaceDown(false);
            }
            return false;
        }
        if (event.getID() == KeyEvent.KEY_TYPED) {
            // The letters picked a tool: they must not also jump to a row in the Hierarchy.
            return tree && ("qwerQWER".indexOf(event.getKeyChar()) >= 0) && ((event.getModifiersEx() & EditorMenuBar.MENU_MASK) == 0);
        }
        if (event.getID() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        if ((event.getModifiersEx() & EditorMenuBar.MENU_MASK) == 0) {
            return plainKey(event, scene, tree);
        }

        boolean shift = (event.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0;
        boolean typing = event.getComponent() instanceof JTextComponent; // the key's component: the one with the keyboard
        int key = event.getKeyCode();
        if ((typing && ((key == KeyEvent.VK_Z) || (key == KeyEvent.VK_Y))) || workspace.sceneMouse.isDragging()) {
            return true; // not the interface's undo while typing (nor Edit > Undo's shortcut), nor mid-drag
        }
        boolean layers = (scene || tree) && !workspace.isPreview() && (Editor.active() != null);
        switch (key) {
            case KeyEvent.VK_Z -> {
                if (shift) {
                    History.redo();
                } else {
                    History.undo();
                }
            }
            case KeyEvent.VK_Y -> History.redo();
            case KeyEvent.VK_W -> {
                if (Editor.active() != null) {
                    Editor.close(Editor.active());
                }
            }
            case KeyEvent.VK_1, KeyEvent.VK_2, KeyEvent.VK_3 -> workspace.setZoom(key - KeyEvent.VK_0);
            case KeyEvent.VK_P -> workspace.setPreview(!workspace.isPreview());
            case KeyEvent.VK_S -> {
                if (shift) {
                    workspace.projectActions.saveAs();
                } else {
                    workspace.projectActions.save();
                }
            }
            case KeyEvent.VK_O -> workspace.menuBar.fileActions.loadFromCache();
            case KeyEvent.VK_F -> workspace.hierarchy.focusSearch();
            case KeyEvent.VK_C, KeyEvent.VK_X, KeyEvent.VK_V, KeyEvent.VK_D, KeyEvent.VK_A -> {
                if (!layers) {
                    return false; // the focused component's own (a text field's copy, say), or the menu's
                }
                var actions = workspace.menuBar.editActions;
                switch (key) {
                    case KeyEvent.VK_C -> actions.copy();
                    case KeyEvent.VK_X -> actions.cut();
                    case KeyEvent.VK_V -> actions.paste();
                    case KeyEvent.VK_D -> actions.duplicateLayers();
                    default -> actions.selectAll();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Keys without Cmd/Ctrl: only in the Scene (while editing) or the Hierarchy. */
    private boolean plainKey(KeyEvent event, boolean scene, boolean tree) {
        if (!(scene || tree) || (scene && workspace.isPreview()) || (Editor.active() == null)) {
            return false;
        }
        int key = event.getKeyCode();
        boolean shift = (event.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0;
        boolean plain = (event.getModifiersEx() & ~InputEvent.SHIFT_DOWN_MASK) == 0;
        if (!plain) {
            return false;
        }
        for (Tool tool : Tool.values()) {
            if ((key == tool.key) && !shift) {
                workspace.setTool(tool);
                return true;
            }
        }
        if (workspace.sceneMouse.isDragging()) {
            if (key == KeyEvent.VK_ESCAPE) {
                workspace.sceneMouse.cancel();
            }
            return true; // nothing else mid-drag
        }
        switch (key) {
            case KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE -> {
                if (shift) {
                    workspace.menuBar.editActions.deleteComponents();
                } else {
                    workspace.menuBar.editActions.delete();
                }
                return true;
            }
            default -> {
            }
        }
        if (!scene) {
            return false; // the Hierarchy keeps its own arrows and Escape
        }
        int step = shift ? 10 : 1;
        switch (key) {
            case KeyEvent.VK_ESCAPE -> workspace.deselect();
            case KeyEvent.VK_LEFT -> workspace.menuBar.editActions.nudge(-step, 0);
            case KeyEvent.VK_RIGHT -> workspace.menuBar.editActions.nudge(step, 0);
            case KeyEvent.VK_UP -> workspace.menuBar.editActions.nudge(0, -step);
            case KeyEvent.VK_DOWN -> workspace.menuBar.editActions.nudge(0, step);
            case KeyEvent.VK_SPACE -> workspace.setSpaceDown(true);
            default -> {
                return false;
            }
        }
        return true;
    }

}
