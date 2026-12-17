package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Point;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import client.IfType;
import rspsi.Document;
import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Region;
import rspsi.SceneLayout;
import rspsi.Selected;

/**
 * The bar along the bottom of the window: what is selected, where the mouse is in the open
 * interface's coordinates and what it is over, and what Undo would undo.
 */
public class StatusBar extends JPanel {

    /** How often the bar refreshes, in milliseconds. */
    private static final int REFRESH_DELAY = 100;

    private final Workspace workspace;
    private final JLabel selection = new JLabel(" ");
    private final JLabel mouse = new JLabel(" ");
    private final JLabel history = new JLabel(" ");

    public StatusBar(Workspace workspace) {
        super(new BorderLayout(16, 0));
        this.workspace = workspace;
        setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));

        JPanel right = new JPanel(new BorderLayout(16, 0));
        right.add(mouse, BorderLayout.WEST);
        right.add(history, BorderLayout.EAST);
        add(selection, BorderLayout.CENTER);
        add(right, BorderLayout.EAST);

        new Timer(REFRESH_DELAY, e -> refresh()).start();
    }

    private void refresh() {
        Document document = Editor.active();
        selection.setText((document == null) ? "No interface open. File > Load > From Cache, or File > New." : describe(document));

        Point point = (document == null) ? null : mouseInInterface(document.region);
        SceneLayout.Placed hovered = workspace.getHovered();
        mouse.setText(((point == null) ? "" : "mouse " + point.x + ", " + point.y)
            + ((hovered == null) ? "" : "  over " + IfTypeBean.typeName(hovered.selected().component().type)
                + " " + hovered.selected().component().id));

        String undo = History.undoName();
        history.setText((undo == null) ? "" : "Undo: " + undo);
    }

    private static String describe(Document document) {
        List<Selected> selected = document.selection;
        if (selected.size() > 1) {
            return selected.size() + " objects selected in " + document.root.id;
        }
        Selected first = selected.get(0);
        IfType component = first.component();
        String type = IfTypeBean.typeName(component.type);
        if (first.isWhole()) {
            return type + " " + component.id + "  " + component.width + " x " + component.height
                + "  (" + document.region.label + ")";
        }
        return type + " " + component.id + "  layer " + first.layer() + " of " + first.parent().id
            + "  at " + first.parent().childX[first.layer()] + ", " + first.parent().childY[first.layer()]
            + "  " + component.width + " x " + component.height;
    }

    /**
     * The mouse position relative to the open interface's top-left corner, or null if the mouse
     * is not over the game. The client draws each region at a fixed place on its screen.
     */
    private Point mouseInInterface(Region region) {
        Point scene = workspace.scenePoint;
        if (scene == null) {
            return null;
        }
        int x = scene.x;
        int y = scene.y;
        Point origin = switch (region) {
            case VIEWPORT -> new Point(4, 4);
            case SIDEBAR -> new Point(553, 205);
            case CHAT -> new Point(17, 357);
            case FULLSCREEN -> new Point(0, 10);
        };
        return new Point(x - origin.x, y - origin.y);
    }

}
