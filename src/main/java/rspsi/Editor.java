package rspsi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import client.IfType;
import client.Image24;
import rspsi.gui.Workspace;

/**
 * The editor's state: the open interfaces ({@link Document}s), which one is active, and the view
 * options.
 *
 * <p>Changed on the event dispatch thread. The game loop reads the active document and the view
 * options to draw outlines, so those are volatile.
 */
public final class Editor {

    /** The editor window, which is also the game client. */
    public static Workspace workspace;

    private static final List<Document> documents = new ArrayList<>();
    private static volatile Document active;
    /** The documents on the game screen now: the active one and any kept shown with it. */
    private static volatile List<Document> displayed = List.of();

    /** The region new documents open in: the last one chosen. */
    private static Region defaultRegion = Region.VIEWPORT;

    /** View > Outline: draw a box around the selected objects. */
    public static volatile boolean outline = true;
    /** View > Shaded: also shade inside the outline. */
    public static volatile boolean shaded;
    /** View > Reference: draw the reference image over the open interface. */
    public static volatile boolean showReference;
    /** View > Set Reference: an image to compare the interface against, or null. */
    public static volatile Image24 reference;

    /** The folder file choosers open in: the last one a file was loaded from or saved to. */
    public static String lastDirectory = "./";
    /** The last reference image chosen. */
    public static String referencePath = "./";

    private Editor() {
    }

    /* Documents */

    /** The open documents, in tab order. */
    public static List<Document> documents() {
        return Collections.unmodifiableList(documents);
    }

    /** The active document, or null if none is open. */
    public static Document active() {
        return active;
    }

    /** The active document's interface, or null if none is open. */
    public static IfType topParent() {
        Document document = active;
        return (document == null) ? null : document.root;
    }

    /** The active document's selection (empty if none is open). */
    public static List<Selected> selection() {
        Document document = active;
        return (document == null) ? List.of() : document.selection;
    }

    /** The first selected object (the open interface if nothing else is selected), or null. */
    public static Selected firstSelected() {
        List<Selected> selected = selection();
        return selected.isEmpty() ? null : selected.get(0);
    }

    /** Selects objects in the active document; with none, the interface itself is selected. */
    public static void select(List<Selected> selected) {
        Document document = active;
        if (document != null) {
            document.selection = selected.isEmpty() ? List.of(Selected.whole(document.root)) : List.copyOf(selected);
        }
    }

    /** The document editing an interface, or null if it is not open. */
    public static Document find(IfType root) {
        for (Document document : documents) {
            if (document.root == root) {
                return document;
            }
        }
        return null;
    }

    /** Opens an interface in a new tab (or switches to its tab if it is open) and shows it. */
    public static void open(int id) {
        IfType iface = Interfaces.get(id);
        if (iface == null) {
            return;
        }
        Document document = find(iface);
        if (document == null) {
            document = new Document(iface, defaultRegion);
            documents.add(document);
        }
        // What is opened is worked on in the project (its top interface).
        rspsi.project.Project.current().addInterface((Interfaces.get(iface.parentID) != null) ? iface.parentID : iface.id);
        activate(document);
    }

    /** Makes a document the active one, showing its interface in its region. */
    public static void activate(Document document) {
        if ((active != null) && (active != document)) {
            workspace.rememberSceneScroll(active);
        }
        active = document;
        display();
        workspace.documentsChanged();
        if (document != null) {
            workspace.restoreSceneScroll(document);
        }
    }

    /** Closes a document, activating its neighbour. */
    public static void close(Document document) {
        int index = documents.indexOf(document);
        if (index == -1) {
            return;
        }
        documents.remove(index);
        if (active == document) {
            activate(documents.isEmpty() ? null : documents.get(Math.min(index, documents.size() - 1)));
        } else {
            workspace.documentsChanged();
        }
    }

    /** Closes every document, as when every interface is replaced. */
    public static void closeAll() {
        documents.clear();
        activate(null);
    }

    /**
     * Re-points every open document and selection at the interfaces now in
     * {@link IfType#instances}, by ID. Edits that replace interface objects (an import, or undoing
     * one) leave them pointing at objects no longer used. A document whose interface is gone is
     * closed.
     */
    public static void resync() {
        boolean closed = false;
        for (Document document : List.copyOf(documents)) {
            IfType root = Interfaces.get(document.root.id);
            if (root == null) {
                documents.remove(document);
                closed = true;
                continue;
            }
            document.root = root;
            List<Selected> selection = new ArrayList<>();
            for (Selected selected : document.selection) {
                IfType component = Interfaces.get(selected.component().id);
                IfType parent = Interfaces.get(selected.parent().id);
                boolean valid = (component != null) && (parent != null) && (selected.isWhole()
                    || ((parent.childID != null) && (selected.layer() < parent.childID.length)
                    && (parent.childID[selected.layer()] == component.id)));
                if (valid) {
                    selection.add(selected.isWhole() ? Selected.whole(component)
                        : new Selected(component, parent, selected.layer(), selected.parentLayer()));
                }
            }
            document.selection = selection.isEmpty() ? List.of(Selected.whole(root)) : List.copyOf(selection);
        }
        if (closed && !documents.contains(active)) {
            active = documents.isEmpty() ? null : documents.get(0);
        }
    }

    /** Marks the open documents that contain any of these interfaces as edited. */
    public static void markEdited(Iterable<Integer> ids) {
        for (Document document : documents) {
            for (int id : ids) {
                if (Interfaces.contains(document.root, id)) {
                    document.dirty = true;
                    break;
                }
            }
        }
    }

    /** Marks every document as saved (after the interfaces were written to the cache or a file). */
    public static void markAllSaved() {
        for (Document document : documents) {
            document.dirty = false;
        }
        workspace.documentsChanged();
    }

    /**
     * Moves the active interface to another region of the game screen (the toolbar's Region list,
     * View > Set Region). For the Fullscreen region, asks for an optional interface to show over
     * it, which the document remembers.
     */
    public static void show(Region newRegion) {
        Document document = active;
        defaultRegion = newRegion;
        if (document == null) {
            return;
        }
        document.region = newRegion;
        document.overlayID = -1;
        if (newRegion == Region.FULLSCREEN) {
            String[] input = workspace.promptForNumbers("Set Region",
                new String[]{"Set Overlay Interface: (not needed)"}, Workspace.RELATIVE);
            if (input != null) {
                IfType overlay = Interfaces.get(Integer.parseInt(input[0]));
                if (overlay == null) {
                    workspace.showMessage("Overlay Interface is null, cannot load.");
                } else {
                    if (overlay.type != IfType.TYPE_PARENT) {
                        workspace.showMessage("Must load a parent/container.\nLoaded parent of " + overlay.parentID + ".");
                    }
                    document.overlayID = overlay.parentID;
                }
            }
        }
        display();
    }

    /**
     * Puts the active interface on the game screen in its region, along with any other open
     * interfaces kept shown ({@link Document#keepShown}) in other regions, as the game would show
     * a bank with the inventory beside it. The active one wins a region two want. Fullscreen
     * covers the whole screen, so it is shown alone (with its overlay).
     */
    public static void display() {
        // Under the lock a frame is drawn with, so no frame sees the regions half changed.
        synchronized (Interfaces.LOCK) {
            workspace.clearAllInterfaces();
            Document document = active;
            if (document == null) {
                displayed = List.of();
                return;
            }
            List<Document> others = shownWith(document);
            for (Document other : others) {
                put(other.region, other.root.parentID);
            }
            put(document.region, document.root.parentID);
            List<Document> all = new ArrayList<>(others);
            all.add(document);
            displayed = List.copyOf(all);
            if ((document.region == Region.FULLSCREEN) && (document.overlayID != -1)) {
                workspace.viewportInterfaceID = document.overlayID;
            }
            workspace.updateInterfaces();
        }
    }

    /** The documents on the game screen now (see {@link #display}); safe to read from the game loop. */
    public static List<Document> displayed() {
        return displayed;
    }

    /** The other documents shown along with one: those kept shown, in other regions than it. */
    public static List<Document> shownWith(Document document) {
        List<Document> shown = new ArrayList<>();
        if ((document == null) || (document.region == Region.FULLSCREEN)) {
            return shown;
        }
        for (Document other : documents) {
            if ((other != document) && other.keepShown && (other.region != Region.FULLSCREEN)
                && (other.region != document.region)) {
                shown.add(other);
            }
        }
        return shown;
    }

    private static void put(Region region, int id) {
        switch (region) {
            case VIEWPORT -> workspace.viewportInterfaceID = id;
            case SIDEBAR -> workspace.sidebarInterfaceID = id;
            case CHAT -> workspace.chatInterfaceID = id;
            case FULLSCREEN -> workspace.fullscreenInterfaceID = id;
        }
    }

}
