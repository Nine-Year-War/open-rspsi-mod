package rspsi;

/**
 * Where on the game screen the open interface is shown (View > Set Region).
 */
public enum Region {

    /** The 3D viewport, where most interfaces (banks, shops) open. */
    VIEWPORT("Screen"),
    /** The sidebar, in place of the tabs (inventory-style interfaces). */
    SIDEBAR("Inventory"),
    /** The chat box (dialogues). */
    CHAT("Chatbox"),
    /** The whole game screen, which the editor draws itself; see {@code Workspace#draw}. */
    FULLSCREEN("Fullscreen");

    /** The name shown in the editor. */
    public final String label;

    Region(String label) {
        this.label = label;
    }

    /** The regions' names, in order, for a chooser. */
    public static String[] labels() {
        Region[] regions = values();
        String[] labels = new String[regions.length];
        for (int i = 0; i < regions.length; i++) {
            labels[i] = regions[i].label;
        }
        return labels;
    }

}
