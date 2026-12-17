package rspsi.gui;

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.SwingUtilities;

import rspsi.Editor;
import rspsi.History;

/**
 * The editor's keyboard shortcuts, for the whole window. They are caught before any component
 * sees them: the game screen is an AWT canvas, which Swing's menu shortcuts do not reach, and
 * handling them here means a shortcut never runs twice.
 *
 * <ul>
 * <li>Cmd/Ctrl+Z undo; Shift+Cmd/Ctrl+Z and Ctrl+Y redo</li>
 * <li>Cmd/Ctrl+W close the active interface</li>
 * <li>Cmd/Ctrl+1, 2, 3 zoom</li>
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
        if ((event.getID() != KeyEvent.KEY_PRESSED) || ((event.getModifiersEx() & EditorMenuBar.MENU_MASK) == 0)) {
            return false;
        }
        Window window = SwingUtilities.getWindowAncestor(event.getComponent());
        if ((event.getComponent() != workspace.getWindow()) && (window != workspace.getWindow())) {
            return false; // a dialog of its own, such as a file chooser
        }

        boolean shift = (event.getModifiersEx() & InputEvent.SHIFT_DOWN_MASK) != 0;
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
            default -> {
                return false;
            }
        }
        return true;
    }

}
