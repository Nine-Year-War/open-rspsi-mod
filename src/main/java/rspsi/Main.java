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

    /**
     * This version of the editor ("2.5.6S"), from the build (see version.properties), or "dev"
     * when run from classes the build did not make.
     */
    public static final String VERSION = readVersion();

    private Main() {
    }

    private static String readVersion() {
        try (java.io.InputStream in = Main.class.getResourceAsStream("version.properties")) {
            if (in != null) {
                java.util.Properties properties = new java.util.Properties();
                properties.load(in);
                String version = properties.getProperty("version", "");
                if (!version.isBlank() && !version.contains("$")) {
                    return version;
                }
            }
        } catch (java.io.IOException e) {
            // no version to show
        }
        return "dev";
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
