package rspsi.scene;

import java.awt.event.KeyEvent;

/**
 * The Scene's tools, picked with one key as in Unity. Every tool can select (click, Shift/Cmd-click,
 * Alt-click, box); the others also change what is selected.
 */
public enum Tool {

    /** Select only. */
    SELECT("Select", KeyEvent.VK_Q, "Click to select; drag on empty space to select with a box"),
    /** Drag the selection, or its arrows to move along one axis. */
    MOVE("Move", KeyEvent.VK_W, "Drag the selection to move it, or an arrow to move along one axis; arrow keys nudge"),
    /** Turn models: drag to turn, mouse wheel to zoom. */
    ROTATE("Rotate", KeyEvent.VK_E, "Models only: drag to turn (yaw and pitch), mouse wheel to zoom"),
    /** Drag the handles to resize; drag the selection to move it. */
    RESIZE("Resize", KeyEvent.VK_R, "Drag a handle to resize (Shift keeps the shape); double-click a handle to fit the content");

    /** The tool's name. */
    public final String label;
    /** The key that picks it. */
    public final int key;
    /** What it does, for its tooltip. */
    public final String help;

    Tool(String label, int key, String help) {
        this.label = label;
        this.key = key;
        this.help = help;
    }

    /** The key's letter, such as "W". */
    public String keyName() {
        return KeyEvent.getKeyText(key);
    }

}
