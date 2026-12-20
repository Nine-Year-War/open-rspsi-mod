package rspsi.gui.action;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.swing.JColorChooser;
import javax.swing.JOptionPane;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Layers;
import rspsi.Launcher;
import rspsi.Media;
import rspsi.Selected;
import rspsi.gui.Workspace;

/**
 * The Edit menu: the clipboard (cut, copy, paste, duplicate), delete (a layer, or a component
 * with the interface's IDs put back in order) and select all; moving,
 * resizing and restyling the selected objects; and reordering and duplicating layers. Also the
 * arrow keys' nudging, and the Interface menu's Align and Distribute, which share their edits
 * (see {@link rspsi.Layers}).
 *
 * <p>Layer operations take the selection in tree order and keep a running offset ({@code stage})
 * for the layers already moved within the same parent, so several layers move as a block.
 */
public class EditActions {

    /** The tool other cache data is edited with (Edit > Cache Editor). */
    private static final String CACHE_EDITOR_JAR = "scape-editor.jar";

    /** The names of the colours Edit > Set > Color can change, in {@link IfType} terms. */
    private static final String[] COLOR_NAMES = {"color", "activeColor", "hoverColor", "activeHoverColor"};

    /** What the selection must be for an action. */
    private enum Check {
        /** Anything. */
        ANY,
        /** Layers only, not the open interface as a whole. */
        LAYERS,
        /** Not a container's own selection or the open interface. */
        NOT_PARENT
    }

    private final Workspace workspace;

    public EditActions(Workspace workspace) {
        this.workspace = workspace;
    }

    /**
     * Whether the selection allows an action, telling the user why not.
     *
     * @param action what the action does, for the message ("move", "resize", ...).
     */
    private boolean check(String action, Check check) {
        if (Editor.topParent() == null) {
            workspace.showMessage("Nothing Loaded.");
            return false;
        }
        if (Editor.selection().isEmpty()) {
            workspace.showMessage("No layer selected.");
            return false;
        }
        for (Selected selected : Editor.selection()) {
            boolean refused = switch (check) {
                case ANY -> false;
                case LAYERS -> selected.layer() < 0;
                case NOT_PARENT -> (selected.component() == selected.parent()) || (selected.component() == Editor.topParent());
            };
            if (refused) {
                workspace.showMessage("Cannot " + action + " Top Parent.");
                return false;
            }
        }
        return true;
    }

    /** The IDs of the selected objects' containers (what layer edits change). */
    private static List<Integer> parentIds() {
        return Editor.selection().stream().map(selected -> selected.parent().id).distinct().toList();
    }

    /** The IDs of the selected objects. */
    private static List<Integer> componentIds() {
        return Editor.selection().stream().map(selected -> selected.component().id).distinct().toList();
    }

    /* The clipboard and the Scene tools' edits (see Layers) */

    /** Edit > Cut. */
    public void cut() {
        if ((Editor.active() != null) && (Layers.cut(Editor.selection()) > 0)) {
            workspace.edited(List.of());
        }
    }

    /** Edit > Copy. */
    public void copy() {
        if (Editor.active() != null) {
            Layers.copy(Editor.selection());
            workspace.menuBar.sync(); // Paste now has something to paste
        }
    }

    /** Edit > Paste: after the selected layer, with new IDs. */
    public void paste() {
        if (Editor.active() == null) {
            workspace.showMessage("Open an interface to paste into.");
            return;
        }
        List<Selected> pasted = Layers.paste(Editor.active(), Editor.selection());
        if (pasted == null) {
            workspace.showMessage("There are not enough free interface IDs to paste into.");
        } else if (!pasted.isEmpty()) {
            workspace.edited(pasted);
        }
    }

    /** Edit > Duplicate: each selected layer again, after itself, with new IDs. */
    public void duplicateLayers() {
        if (Editor.active() == null) {
            return;
        }
        List<Selected> duplicates = Layers.duplicate(Editor.active(), Editor.selection());
        if (duplicates == null) {
            workspace.showMessage("There are not enough free interface IDs to duplicate into.");
        } else if (!duplicates.isEmpty()) {
            workspace.edited(duplicates);
        }
    }

    /** Edit > Delete: takes the selected layers out of their containers. */
    public void delete() {
        if ((Editor.active() != null) && Layers.delete(Editor.selection())) {
            workspace.edited(List.of());
        }
    }

    /**
     * Edit > Delete Component: deletes the selected components, and everything inside them, from
     * the interface (not only their layers, as Delete does). It offers to put the interface's
     * IDs back in order, as if the deleted components had never been there: the later ones move
     * down, and everything that refers to them follows.
     */
    public void deleteComponents() {
        Document document = Editor.active();
        if (document == null) {
            return;
        }
        Layers.Deletion plan = Layers.planDelete(document, Editor.selection(), true);
        if (plan.isEmpty()) {
            workspace.showMessage("Select the components to delete (not the interface itself).");
            return;
        }
        if (plan.removed().isEmpty()) {
            if (workspace.confirm("The selected layers show components of another interface, which stay there."
                + "\nTake the layers out of this interface?", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                delete();
            }
            return;
        }

        StringBuilder message = new StringBuilder();
        message.append(describeRemoved(plan));
        boolean renumbers = !plan.moved().isEmpty();
        if (renumbers) {
            message.append("\n\nTo keep interface ").append(plan.top().id).append("'s IDs in order, the components after ")
                .append(plan.removed().size() == 1 ? "it" : "them").append(" move down:\n");
            List<String> ranges = ranges(plan.moved());
            for (int i = 0; i < Math.min(ranges.size(), 8); i++) {
                message.append("    ").append(ranges.get(i)).append('\n');
            }
            if (ranges.size() > 8) {
                message.append("    and ").append(ranges.size() - 8).append(" more\n");
            }
            message.append("\nServer code that uses the moved IDs (to set text, items or models,"
                + "\nor to handle clicks) must be changed to match.");
        }
        Object[] options = renumbers ? new Object[]{"Delete and Renumber", "Delete, Keep IDs", "Cancel"}
            : new Object[]{"Delete", "Cancel"};
        int choice = JOptionPane.showOptionDialog(workspace, message.toString(), "Delete Component",
            JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if ((choice < 0) || (choice == (options.length - 1))) {
            return;
        }
        Layers.Deletion chosen = (renumbers && (choice == 1)) ? Layers.planDelete(document, Editor.selection(), false) : plan;
        Layers.deleteComponents(document, chosen);
        workspace.edited(List.of());
    }

    /** "Delete text 1236 and the 2 components inside it?" */
    private static String describeRemoved(Layers.Deletion plan) {
        List<Selected> own = plan.layers().stream().filter(layer -> plan.removed().contains(layer.component().id)).toList();
        int shared = plan.layers().size() - own.size();
        int inside = plan.removed().size() - own.size();
        String what;
        if (own.size() == 1) {
            IfType component = own.get(0).component();
            what = IfTypeBean.typeName(component.type).toLowerCase(java.util.Locale.ROOT) + " " + component.id;
        } else {
            what = own.size() + " components";
        }
        StringBuilder text = new StringBuilder("Delete ").append(what);
        if (inside > 0) {
            text.append(" and the ").append(inside).append((inside == 1) ? " component" : " components")
                .append(" inside ").append((own.size() == 1) ? "it" : "them");
        }
        text.append('?');
        if (shared > 0) {
            text.append("\n(").append(shared).append((shared == 1) ? " layer shows" : " layers show")
                .append(" another interface's component: only the layer is taken out.)");
        }
        return text.toString();
    }

    /** Moves as ranges: "1237-1250 become 1236-1249", "1260 becomes 1258". */
    private static List<String> ranges(java.util.Map<Integer, Integer> moved) {
        List<Integer> from = new ArrayList<>(moved.keySet());
        Collections.sort(from);
        List<String> ranges = new ArrayList<>();
        int i = 0;
        while (i < from.size()) {
            int j = i;
            while (((j + 1) < from.size()) && (from.get(j + 1) == (from.get(j) + 1))
                && (moved.get(from.get(j + 1)) == (moved.get(from.get(j)) + 1))) {
                j++;
            }
            int a = from.get(i);
            int b = from.get(j);
            ranges.add((a == b) ? a + " becomes " + moved.get(a)
                : a + "-" + b + " become " + moved.get(a) + "-" + moved.get(b));
            i = j + 1;
        }
        return ranges;
    }

    /** Edit > Select All: every layer of the container the selection is in. */
    public void selectAll() {
        if (Editor.active() != null) {
            workspace.edited(Layers.all(Editor.active(), Editor.selection()));
        }
    }

    /** The arrow keys: moves the selected layers by a few pixels. */
    public void nudge(int dx, int dy) {
        if (Editor.active() != null) {
            Layers.nudge(Editor.selection(), dx, dy);
            workspace.edited(null);
        }
    }

    /** Interface > Align: lines the selected layers up (a single one, in its container). */
    public void align(Layers.Align align) {
        if ((Editor.active() != null) && Layers.align(workspace.sceneLayout(), Editor.selection(), align)) {
            workspace.edited(null);
        }
    }

    /** Interface > Distribute: spaces three or more selected layers evenly. */
    public void distribute(boolean horizontal) {
        if (Editor.active() == null) {
            return;
        }
        if (Layers.distribute(workspace.sceneLayout(), Editor.selection(), horizontal)) {
            workspace.edited(null);
        } else {
            workspace.showMessage("Select three or more layers to distribute.");
        }
    }

    /** Edit > Move: sets or changes (with + or -) the selected layers' positions. */
    public void move() {
        if (!check("move", Check.LAYERS)) {
            return;
        }
        String[] position = workspace.promptForNumbers("Move",
            new String[]{"X: (use +/- for relative movement)", "Y: (use +/- for relative movement)"}, Workspace.RELATIVE);
        if (position == null) {
            return;
        }

        History.record("Move", parentIds(), () -> {
            for (Selected selected : Editor.selection()) {
                IfType parent = selected.parent();
                int layer = selected.layer();
                parent.childX[layer] = Interfaces.position(Workspace.applyRelative(parent.childX[layer], position[0]));
                parent.childY[layer] = Interfaces.position(Workspace.applyRelative(parent.childY[layer], position[1]));
            }
        });

        workspace.propertyPanel.update();
        workspace.hierarchy.update();
    }

    /** Edit > Resize: sets or changes (with + or -) the selected objects' sizes. */
    public void resize() {
        if (!check("resize", Check.ANY)) {
            return;
        }
        String[] size = workspace.promptForNumbers("Resize",
            new String[]{"Width: (use +/- for relative change)", "Height: (use +/- for relative change)"}, Workspace.RELATIVE);
        if (size == null) {
            return;
        }

        History.record("Resize", componentIds(), () -> {
            for (Selected selected : Editor.selection()) {
                IfType component = selected.component();
                component.width = Interfaces.size(Workspace.applyRelative(component.width, size[0]));
                component.height = Interfaces.size(Workspace.applyRelative(component.height, size[1]));
            }
        });
        workspace.propertyPanel.update();
    }

    /** Edit > Cache Editor: starts the cache editor. */
    public void openCacheEditor() {
        try {
            Launcher.startJar(CACHE_EDITOR_JAR);
        } catch (IOException e) {
            workspace.showMessage("Could not start the cache editor: " + e.getMessage());
        }
    }

    /** Edit > Set > Bounds(): sizes texts and images to their content. */
    public void fitBounds() {
        if (!check("set bounds of", Check.ANY)) {
            return;
        }
        History.record("Fit bounds", componentIds(), () -> {
            for (Selected selected : Editor.selection()) {
                Interfaces.fitBounds(selected.component());
            }
        });
        workspace.propertyPanel.update();
    }

    /** Edit > Set > Font. */
    public void setFont() {
        if (!check("change font of", Check.NOT_PARENT)) {
            return;
        }
        int maxFontId = Media.fonts.length - 1;
        String[] input = workspace.promptForNumbers("Set Font", new String[]{"Font ID: (0 to " + maxFontId + ")"}, Workspace.INTEGER);
        if (input == null) {
            return;
        }
        int fontId = Integer.parseInt(input[0]);
        if ((fontId < 0) || (fontId > maxFontId)) {
            workspace.showMessage("The font ID must be from 0 to " + maxFontId + ".");
            return;
        }

        History.record("Set font", componentIds(), () -> {
            for (Selected selected : Editor.selection()) {
                new IfTypeBean(selected.component()).setFontID(fontId);
            }
        });
        workspace.propertyPanel.update();
    }

    /** Edit > Set > Color: sets one of the selected objects' colours. */
    public void setColor() {
        if (!check("change color of", Check.NOT_PARENT)) {
            return;
        }
        int which = JOptionPane.showOptionDialog(workspace, "Color Type:", "Set Color", JOptionPane.DEFAULT_OPTION,
            JOptionPane.QUESTION_MESSAGE, null, COLOR_NAMES, COLOR_NAMES[0]);
        if (which == JOptionPane.CLOSED_OPTION) {
            return;
        }
        Color color = JColorChooser.showDialog(workspace, "Choose Color", new Color(0));
        if (color == null) {
            return;
        }

        History.record("Set " + COLOR_NAMES[which], componentIds(), () -> {
            for (Selected selected : Editor.selection()) {
                IfTypeBean bean = new IfTypeBean(selected.component());
                switch (which) {
                    case 0 -> bean.setColor(color);
                    case 1 -> bean.setActiveColor(color);
                    case 2 -> bean.setHoverColor(color);
                    case 3 -> bean.setActiveHoverColor(color);
                    default -> {
                    }
                }
            }
        });
        workspace.propertyPanel.update();
    }

    /* Layers */

    /** Edit > Layer > Move To Top: the selected layers go to the bottom-most layers (drawn first). */
    public void moveToTop() {
        if (!check("move", Check.LAYERS)) {
            return;
        }
        List<Selected> selection = Editor.selection();
        History.record("Move to top", parentIds(), () -> {
            int stage = 0;
            for (int i = 0; i < selection.size(); i++) {
                Selected selected = selection.get(i);
                if ((i > 0) && (selected.parent() != selection.get(i - 1).parent())) {
                    stage = 0;
                }
                Interfaces.moveChild(selected.parent(), selected.layer(), stage);
                stage++;
            }
        });
        workspace.hierarchy.update();
    }

    /**
     * Edit > Layer > Move To...: the selected layers go to a layer, or, for "+n" or "-n", each
     * moves n layers up or down.
     */
    public void moveTo() {
        if (!check("move", Check.LAYERS)) {
            return;
        }
        String[] input = workspace.promptForNumbers("Move Layer To", new String[]{"Layer: (use +/- for relative movement)"}, Workspace.RELATIVE);
        if (input == null) {
            return;
        }
        if (input[0].startsWith("+") || input[0].startsWith("-")) {
            moveBy(Integer.parseInt(input[0]));
            return;
        }

        int to = Integer.parseInt(input[0]);
        if (to < 0) {
            workspace.showMessage("Destination layer must be greater than -1.");
            return;
        }
        List<Selected> selection = Editor.selection();
        for (Selected selected : selection) {
            if (to >= selected.parent().childID.length) {
                workspace.showMessage("Destination layer must not exceed container size.");
                return;
            }
        }

        History.record("Move to layer " + to, parentIds(), () -> {
            int stage = 0;
            int parentStage = 0;
            for (int i = 0; i < selection.size(); i++) {
                Selected selected = selection.get(i);
                IfType parent = selected.parent();
                int from = selected.layer();

                if ((i > 0) && (parent != selection.get(i - 1).parent())) {
                    stage = 0;
                }
                if ((selection.size() > (i + 1)) && (selected.parentLayer() != selection.get(i + 1).parentLayer())) {
                    parentStage++;
                }
                if ((to > from) && (selection.size() > 1)) {
                    parentStage--;
                }

                if (to < from) {
                    Interfaces.moveChild(parent, from, to + stage);
                } else {
                    Interfaces.moveChild(parent, from - stage, to - parentStage);
                }
                stage++;
            }
        });
        workspace.hierarchy.update();
    }

    /**
     * Moves each selected layer {@code delta} layers (up for positive). Nothing moves if any layer
     * would leave its container. Layers are moved from the far end of the move first, so each
     * lands {@code delta} from where it was and the selected layers keep their order.
     */
    private void moveBy(int delta) {
        if (delta == 0) {
            return;
        }
        List<Selected> selection = Editor.selection();
        for (Selected selected : selection) {
            int to = selected.layer() + delta;
            int last = selected.parent().childID.length - 1;
            if ((to < 0) || (to > last)) {
                workspace.showMessage("Moving layer " + selected.layer() + " by " + delta
                    + " would take it outside its container (layers 0 to " + last + ").");
                return;
            }
        }

        List<Selected> order = new ArrayList<>(selection);
        order.sort(Comparator.comparingInt(Selected::layer));
        if (delta > 0) {
            Collections.reverse(order);
        }
        History.record("Move by " + delta, parentIds(), () -> {
            for (Selected selected : order) {
                Interfaces.moveChild(selected.parent(), selected.layer(), selected.layer() + delta);
            }
        });
        workspace.hierarchy.update();
    }

    /** Edit > Layer > Move To Bottom: the selected layers go to the top-most layer (drawn last). */
    public void moveToBottom() {
        if (!check("move", Check.LAYERS)) {
            return;
        }
        List<Selected> selection = Editor.selection();
        History.record("Move to bottom", parentIds(), () -> {
            int stage = 0;
            for (int i = 0; i < selection.size(); i++) {
                Selected selected = selection.get(i);
                IfType parent = selected.parent();
                if ((i > 0) && (parent != selection.get(i - 1).parent())) {
                    stage = 0;
                }
                Interfaces.moveChild(parent, selected.layer() - stage, parent.childID.length - 1);
                stage++;
            }
        });
        workspace.hierarchy.update();
    }

    /**
     * Edit > Layer > Duplicate As...: copies each selected object to an ID asked for (replacing
     * any interface there) and adds the copy as the layer after it, at the same position. The copy
     * of a container shares its children; Edit > Duplicate copies them too, with new IDs.
     */
    public void duplicateAs() {
        if (!check("duplicate self /", Check.NOT_PARENT)) {
            return;
        }
        List<Selected> selection = Editor.selection();
        for (int i = 0; i < selection.size(); i++) {
            String[] input = workspace.promptForNumbers("Duplicate",
                new String[]{"New Duplicate ID: (Next free interface: " + Interfaces.nextFreeId() + ")"}, Workspace.RELATIVE);
            if (input == null) {
                return;
            }

            int id = Integer.parseInt(input[0]);
            if (!Interfaces.isId(id)) {
                workspace.showMessage("The ID must be from 0 to " + Interfaces.maxId() + ".");
                return;
            }
            if ((Interfaces.get(id) != null) && (workspace.confirm("Interface " + id + " is in use. Replace it with the duplicate?",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)) {
                return;
            }

            Selected selected = selection.get(i);
            IfType parent = selected.parent();
            int layer = selected.layer() + 1;
            int offset = i;
            History.record("Duplicate as " + id, List.of(parent.id, id), () -> {
                synchronized (Interfaces.LOCK) {
                    IfType.instances[id] = Interfaces.copy(selected.component(), id);
                    Interfaces.insertChild(parent, layer, id, parent.childX[(layer - 1) + offset], parent.childY[(layer - 1) + offset]);
                }
            });
        }
        workspace.hierarchy.update();
    }

}
