package rspsi;

import java.awt.Rectangle;
import java.util.prefs.Preferences;

/**
 * Remembered between runs (in the user's Java preferences): the window's size and place, the
 * panels' sizes and the zoom.
 */
public final class Settings {

    private static final Preferences PREFERENCES = Preferences.userNodeForPackage(Settings.class);

    private Settings() {
    }

    /** The window's last bounds, or null the first time. */
    public static Rectangle windowBounds() {
        int width = PREFERENCES.getInt("window.width", -1);
        if (width <= 0) {
            return null;
        }
        return new Rectangle(PREFERENCES.getInt("window.x", 0), PREFERENCES.getInt("window.y", 0),
            width, PREFERENCES.getInt("window.height", 0));
    }

    public static void setWindowBounds(Rectangle bounds) {
        PREFERENCES.putInt("window.x", bounds.x);
        PREFERENCES.putInt("window.y", bounds.y);
        PREFERENCES.putInt("window.width", bounds.width);
        PREFERENCES.putInt("window.height", bounds.height);
    }

    /** A split pane's last divider position, or {@code fallback} the first time. */
    public static int divider(String name, int fallback) {
        return PREFERENCES.getInt("divider." + name, fallback);
    }

    public static void setDivider(String name, int position) {
        PREFERENCES.putInt("divider." + name, position);
    }

    /** The Scene's zoom (1, 2 or 3). */
    public static int zoom() {
        return Math.clamp(PREFERENCES.getInt("zoom", 1), 1, 3);
    }

    public static void setZoom(int zoom) {
        PREFERENCES.putInt("zoom", zoom);
    }

}
