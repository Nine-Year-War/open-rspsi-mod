package rspsi;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import rspsi.gui.ConsolePanel;
import rspsi.gui.Workspace;

/**
 * Starts RSPSi, the RuneScape private server interface editor.
 *
 * @author Benjamin
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        ConsolePanel.install(); // before anything logs, so the Console sees everything
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
                Log.warn("Could not use the system look and feel", e);
            }
            Editor.workspace = new Workspace();
        });
    }

}
