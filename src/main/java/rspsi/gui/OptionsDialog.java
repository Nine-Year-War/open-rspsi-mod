package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.WindowConstants;

import rspsi.Editor;
import rspsi.Log;
import rspsi.Media;

/**
 * Tools > Options: which media archive (media.jag) interface images come from. Left empty, the
 * cache's own is used.
 */
public class OptionsDialog extends JFrame {

    private final Workspace workspace;
    private final JTextField mediaField = new JTextField("", 30);

    public OptionsDialog(Workspace workspace) {
        super("Options - RSPSi");
        this.workspace = workspace;

        JButton browse = new JButton("Browse...");
        browse.addActionListener(e -> browse());
        JPanel media = new JPanel(new BorderLayout(4, 4));
        media.add(new JLabel("Media.jag location:"), BorderLayout.NORTH);
        media.add(mediaField, BorderLayout.CENTER);
        media.add(browse, BorderLayout.EAST);

        JPanel options = new JPanel(new BorderLayout(0, 18));
        options.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
            BorderFactory.createEmptyBorder(8, 8, 60, 8)));
        options.add(new JLabel("Options:"), BorderLayout.NORTH);
        options.add(media, BorderLayout.CENTER);

        JButton ok = new JButton("OK");
        ok.addActionListener(e -> {
            useMedia(mediaField.getText());
            dispose();
        });
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(ok);
        buttons.add(cancel);

        getContentPane().add(options, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        pack();
        setAlwaysOnTop(true);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(false);
        setVisible(true);
    }

    private void browse() {
        String start = Files.exists(Path.of(mediaField.getText())) ? mediaField.getText() : Editor.lastDirectory;
        FileChooser.open(this, "Browse Media.jag...", start, FileChooser.Kind.ANY,
            file -> mediaField.setText(file.getAbsolutePath()));
    }

    /** Uses the media archive at a path, or the cache's own for an empty path. */
    private void useMedia(String path) {
        if (path.isEmpty()) {
            Media.useCacheArchive();
            return;
        }
        if (!Files.exists(Path.of(path))) {
            workspace.showMessage("Could not find the file: " + path);
            return;
        }
        try {
            Log.info("Setting media: " + path);
            Media.useArchive(Path.of(path));
        } catch (IOException | RuntimeException e) {
            Log.error("Could not read the media archive " + path, e);
            workspace.showMessage("Could not read the media archive " + path + ":\n" + e.getMessage());
        }
    }

}
