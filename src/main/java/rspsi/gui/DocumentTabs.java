package rspsi.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import rspsi.Document;
import rspsi.Editor;
import rspsi.Region;

/**
 * The tab strip above the Scene: one tab per open interface, with a close button, and "*" while
 * it has unsaved edits. Clicking a tab shows that interface; right-clicking offers Keep Shown
 * (stay on the game screen beside the others, like a bank with the inventory), Close and Close
 * Others. (A plain strip rather than a
 * {@code JTabbedPane}, which would add an empty content band under the tabs.)
 */
public class DocumentTabs extends JPanel {

    private static final Color SELECTED = UIManager.getColor("TabbedPane.selected") != null
        ? UIManager.getColor("TabbedPane.selected") : Color.WHITE;

    /** The documents the tabs show, in tab order. */
    private final List<Document> shown = new ArrayList<>();
    private final List<Tab> tabs = new ArrayList<>();

    /** A tab's height, which the strip keeps even when empty, so the Scene does not move. */
    private final int tabHeight;

    public DocumentTabs() {
        super(new FlowLayout(FlowLayout.LEFT, 2, 2));
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Color.GRAY));
        add(new Tab(null));
        tabHeight = getPreferredSize().height;
        removeAll();
    }

    @Override
    public java.awt.Dimension getPreferredSize() {
        java.awt.Dimension size = super.getPreferredSize();
        size.height = Math.max(size.height, tabHeight);
        return size;
    }

    /** Matches the tabs to the open documents and highlights the active one. */
    public void sync() {
        List<Document> documents = Editor.documents();
        if (!shown.equals(documents)) {
            removeAll();
            shown.clear();
            tabs.clear();
            for (Document document : documents) {
                Tab tab = new Tab(document);
                tabs.add(tab);
                shown.add(document);
                add(tab);
            }
            revalidate();
            repaint();
        }
        for (Tab tab : tabs) {
            tab.refresh();
        }
    }

    /** One tab: the interface's title and a close button. */
    private static final class Tab extends JPanel {

        private final Document document;
        private final JLabel title = new JLabel();

        Tab(Document document) {
            super(new FlowLayout(FlowLayout.LEFT, 6, 2));
            this.document = document;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.isPopupTrigger()) {
                        showMenu(e);
                    } else if (SwingUtilities.isLeftMouseButton(e) && (Editor.active() != document)) {
                        Editor.activate(document);
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.isPopupTrigger()) {
                        showMenu(e);
                    }
                }
            });

            JLabel close = new JLabel("\u00d7");
            close.setToolTipText("Close (\u2318W / Ctrl+W)");
            close.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    Editor.close(document);
                }
            });
            title.setText(" "); // measured before the first refresh, so it needs a line of text
            setBorder(BorderFactory.createLineBorder(new Color(0, 0, 0, 0)));
            add(title);
            add(close);
        }

        /** The tab's right-click menu: Keep Shown, Close and Close Others. */
        private void showMenu(MouseEvent e) {
            JPopupMenu menu = new JPopupMenu();
            JCheckBoxMenuItem keep = new JCheckBoxMenuItem("Keep Shown", document.keepShown);
            keep.setToolTipText("Keep it on the game screen in its region while other interfaces are edited");
            keep.setEnabled(document.region != Region.FULLSCREEN);
            keep.addActionListener(event -> {
                document.keepShown = keep.isSelected();
                Editor.display();
                Editor.workspace.documentsChanged();
            });
            menu.add(keep);
            menu.addSeparator();
            JMenuItem close = new JMenuItem("Close");
            close.addActionListener(event -> Editor.close(document));
            menu.add(close);
            JMenuItem closeOthers = new JMenuItem("Close Others");
            closeOthers.setEnabled(Editor.documents().size() > 1);
            closeOthers.addActionListener(event -> {
                for (Document other : List.copyOf(Editor.documents())) {
                    if (other != document) {
                        Editor.close(other);
                    }
                }
                Editor.activate(document);
            });
            menu.add(closeOthers);
            menu.show(this, e.getX(), e.getY());
        }

        void refresh() {
            if (document == null) {
                return; // the sample tab measured for the strip's height
            }
            boolean active = Editor.active() == document;
            title.setText((document.dirty ? "* " : "") + document.title()
                + (document.keepShown ? "  \u00b7 " + document.region.label : ""));
            title.setFont(title.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN));
            setToolTipText("Interface " + document.root.id + " in the " + document.region.label + " region"
                + (document.keepShown ? ", kept shown while others are edited" : "") + ". Right-click for more.");
            setOpaque(active);
            setBackground(SELECTED);
            setBorder(BorderFactory.createLineBorder(active ? Color.GRAY : new Color(0, 0, 0, 0)));
        }

    }

}
