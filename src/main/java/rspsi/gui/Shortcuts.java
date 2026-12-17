package rspsi.gui;

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

import rspsi.Editor;
import rspsi.History;

/**
 * The editor's keyboard shortcuts, for the whole window. They are caught before any component
 * sees them: the game screen is an AWT canvas, which Swing's menu shortcuts do not reach, and
 * handling them here means a shortcut never runs twice.
 *
 * <ul>
 * <li>Cmd/Ctrl+Z undo; Shift+Cmd/Ctrl+Z and Ctrl+Y redo (except while typing in a text field)</li>
 * <li>Cmd/Ctrl+W close the active interface</li>
 * <li>Cmd/Ctrl+1, 2, 3 zoom</li>
 * <li>Cmd/Ctrl+P Preview on or off</li>
 * <li>Cmd/Ctrl+F search the Hierarchy</li>
 * <li>Escape, in the Scene while editing: select the interface itself (deselect)</li>
 * </ul>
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
        if (event.getID() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        Window window = SwingUtilities.getWindowAncestor(event.getComponent());
        if ((event.getComponent() != workspace.getWindow()) && (window != workspace.getWindow())) {
            return false; // a dialog of its own, such as a file chooser
        }
        if ((event.getModifiersEx() & EditorMenuBar.MENU_MASK) == 0) {
            return plainKey(event);
        }

        boolean shift = (event.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0;
        boolean typing = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextComponent;
        if (typing && ((event.getKeyCode() == KeyEvent.VK_Z) || (event.getKeyCode() == KeyEvent.VK_Y))) {
            return true; // not the interface's undo while typing (nor Edit > Undo's shortcut)
        }
        switch (event.getKeyCode()) {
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
            case KeyEvent.VK_1, KeyEvent.VK_2, KeyEvent.VK_3 -> workspace.setZoom(event.getKeyCode() - KeyEvent.VK_0);
            case KeyEvent.VK_P -> workspace.setPreview(!workspace.isPreview());
            case KeyEvent.VK_F -> workspace.layerTree.focusSearch();
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Keys without Cmd/Ctrl, which only count while the Scene has the keyboard and is being edited. */
    private boolean plainKey(KeyEvent event) {
        if ((event.getComponent() != workspace) || workspace.isPreview() || (Editor.active() == null)) {
            return false;
        }
        if ((event.getKeyCode() == KeyEvent.VK_ESCAPE) && (event.getModifiersEx() == 0)) {
            workspace.deselect();
            return true;
        }
        return false;
    }

}
