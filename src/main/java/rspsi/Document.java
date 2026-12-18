package rspsi;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import client.IfType;

/**
 * One open interface: a tab above the Scene and a root in the Hierarchy. It remembers where it
 * is shown and what is selected in it.
 */
public final class Document {

    /**
     * The interface (a parent) this document edits. Re-pointed by {@link Editor#resync} when its
     * slot holds a new object (after an import, or undoing one).
     */
    public volatile IfType root;

    /** Where it is shown on the game screen. */
    public volatile Region region;

    /**
     * The selected objects, in tree order: never empty (with nothing else selected, the interface
     * itself is). Read by the game loop to draw outlines, so it is replaced, never changed in place.
     */
    public volatile List<Selected> selection;

    /** In the Fullscreen region, the interface shown over it (chosen with the region), or -1. */
    public volatile int overlayID = -1;

    /**
     * Whether it stays on the game screen, in its region, while another interface is active (its
     * tab's "Keep Shown"), so interfaces the game shows together can be edited together.
     */
    public volatile boolean keepShown;

    /** Where the Scene was scrolled to when another tab was last chosen (when zoomed in). */
    public java.awt.Point sceneScroll = new java.awt.Point();

    /** Whether it has been edited since it was opened or last saved. */
    public boolean dirty;

    /**
     * Components hidden in the Scene while editing (the Hierarchy's eye icons), by ID: not drawn
     * and not clickable. A view setting only: not saved, and not part of undo.
     */
    public volatile Set<Integer> hidden = Set.of();

    /** Shows or hides a component in the Scene. */
    public void setHidden(int id, boolean hide) {
        Set<Integer> changed = new HashSet<>(hidden);
        if (hide) {
            changed.add(id);
        } else {
            changed.remove(id);
        }
        hidden = Set.copyOf(changed);
    }

    public Document(IfType root, Region region) {
        this.root = root;
        this.region = region;
        this.selection = List.of(Selected.whole(root));
    }

    /** The tab title: the ID, and the interface's first text if it has one (usually its title). */
    public String title() {
        String text = titleOf(root);
        return (text == null) ? Integer.toString(root.id) : root.id + " " + text;
    }

    /** An interface's first text, which in most is its title, or null if it has none. */
    public static String titleOf(IfType iface) {
        return firstText(iface, 0);
    }

    /** A shallow search for the first non-empty text, which in most interfaces is the title. */
    private static String firstText(IfType iface, int depth) {
        if ((iface.childID == null) || (depth > 2)) {
            return null;
        }
        for (int childID : iface.childID) {
            IfType child = Interfaces.get(childID);
            if ((child != null) && (child.type == IfType.TYPE_TEXT) && (child.text != null)) {
                // Colour tags (@red@) and placeholders the server fills in (%1) are not titles.
                String text = child.text.replaceAll("@...@", "").replaceAll("%\\d", "").trim();
                if (text.chars().filter(Character::isLetter).count() >= 3) {
                    return (text.length() > 28) ? text.substring(0, 27) + "\u2026" : text;
                }
            }
        }
        for (int childID : iface.childID) {
            IfType child = Interfaces.get(childID);
            if ((child != null) && (child.type == IfType.TYPE_PARENT)) {
                String text = firstText(child, depth + 1);
                if (text != null) {
                    return text;
                }
            }
        }
        return null;
    }

}
