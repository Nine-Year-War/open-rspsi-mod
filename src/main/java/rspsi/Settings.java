package rspsi;

import java.awt.Rectangle;
import java.util.prefs.Preferences;

import rspsi.scene.Tool;

/**
 * Remembered between runs (in the user's Java preferences): the window's size and place, the
 * panels' sizes, the zoom, and the Scene tool and snapping.
 *
 * <p>Started with {@code -Drspsi.settings=name}, the editor keeps them apart, under that name, and
 * leaves the user's own alone. The test harnesses (tests/) run that way.
 */
public final class Settings {

    /** The system property naming a separate set of settings. */
    public static final String SEPARATE_PROPERTY = "rspsi.settings";

    private static final Preferences PREFERENCES = node();

    private Settings() {
    }

    /** The user's settings, or a separate set if {@link #SEPARATE_PROPERTY} names one. */
    private static Preferences node() {
        String name = System.getProperty(SEPARATE_PROPERTY, "").replaceAll("[^A-Za-z0-9_-]", "");
        return name.isEmpty() ? Preferences.userNodeForPackage(Settings.class) : Preferences.userRoot().node("rspsi-" + name);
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

    /** The Scene tool last picked. */
    public static Tool tool() {
        try {
            return Tool.valueOf(PREFERENCES.get("tool", Tool.SELECT.name()));
        } catch (IllegalArgumentException e) {
            return Tool.SELECT;
        }
    }

    public static void setTool(Tool tool) {
        PREFERENCES.put("tool", tool.name());
    }

    /** Whether moving and resizing snap (to the grid, the container and neighbours). On by default. */
    public static boolean snap() {
        return PREFERENCES.getBoolean("snap", true);
    }

    public static void setSnap(boolean snap) {
        PREFERENCES.putBoolean("snap", snap);
    }

    /** The snapping grid's spacing in pixels (1 is no grid). */
    public static int grid() {
        return Math.clamp(PREFERENCES.getInt("grid", 4), 1, 64);
    }

    public static void setGrid(int grid) {
        PREFERENCES.putInt("grid", grid);
    }

    /** Sprite group names the editor has learnt (the media archive stores only their hashes). */
    public static java.util.List<String> spriteNames() {
        String names = PREFERENCES.get("spriteNames", "");
        return names.isEmpty() ? java.util.List.of() : java.util.List.of(names.split(","));
    }

    public static void setSpriteNames(java.util.Collection<String> names) {
        PREFERENCES.put("spriteNames", String.join(",", names));
    }

    /** Projects opened or saved lately, most recent first. */
    public static java.util.List<java.nio.file.Path> recentProjects() {
        String paths = PREFERENCES.get("recentProjects", "");
        java.util.List<java.nio.file.Path> recent = new java.util.ArrayList<>();
        for (String path : paths.split("\n")) {
            if (!path.isBlank()) {
                recent.add(java.nio.file.Path.of(path));
            }
        }
        return recent;
    }

    /** Puts a project first among the recent ones (keeping eight). */
    public static void addRecentProject(java.nio.file.Path folder) {
        java.util.List<java.nio.file.Path> recent = new java.util.ArrayList<>(recentProjects());
        java.nio.file.Path absolute = folder.toAbsolutePath().normalize();
        recent.remove(absolute);
        recent.add(0, absolute);
        while (recent.size() > 8) {
            recent.remove(recent.size() - 1);
        }
        PREFERENCES.put("recentProjects", String.join("\n", recent.stream().map(java.nio.file.Path::toString).toList()));
    }

}
