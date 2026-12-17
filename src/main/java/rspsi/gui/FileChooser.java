package rspsi.gui;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Image;
import java.beans.PropertyChangeEvent;
import java.io.File;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileFilter;


/**
 * Chooses a file in a dialog that does not block the editor.
 */
public final class FileChooser {

    /** The kinds of file the editor opens and saves. */
    public enum Kind {
        IMAGE("All Image Types (*.bmp, *.jfif, *.jpg, *.jpe, *.jpeg, *.gif, *.png, *.tif, *.tiff, *.tga)",
            Set.of("bmp", "jfif", "jpg", "jpe", "jpeg", "gif", "png", "tif", "tiff", "tga")),
        EXPORTED_INTERFACE("Rspsi File Types (*.rsi)", Set.of("rsi")),
        INTERFACE_DATA("Data File Types (*.dat)", Set.of("dat")),
        ANY("All File Types (*.*)", Set.of());

        final String description;
        final Set<String> extensions;

        Kind(String description, Set<String> extensions) {
            this.description = description;
            this.extensions = extensions;
        }

        boolean accepts(File file) {
            if (extensions.isEmpty() || file.isDirectory()) {
                return true;
            }
            String name = file.getName().toLowerCase();
            return extensions.contains(name.substring(name.lastIndexOf('.') + 1));
        }
    }

    private FileChooser() {
    }

    /** Shows a dialog to open a file. */
    public static void open(Frame owner, String title, String directory, Kind kind, Consumer<File> onChosen) {
        show(owner, title, directory, kind, false, onChosen, () -> {
        });
    }

    /** Shows a dialog to save a file. */
    public static void save(Frame owner, String title, String directory, Kind kind, Consumer<File> onChosen) {
        show(owner, title, directory, kind, true, onChosen, () -> {
        });
    }

    /**
     * Shows a file dialog.
     *
     * @param onChosen called with the chosen file.
     * @param onCancelled called if the dialog is cancelled.
     */
    public static void show(Frame owner, String title, String directory, Kind kind, boolean save,
                            Consumer<File> onChosen, Runnable onCancelled) {
        JFileChooser chooser = new JFileChooser(directory);
        chooser.setDialogTitle(title);
        chooser.setDialogType(save ? JFileChooser.SAVE_DIALOG : JFileChooser.OPEN_DIALOG);
        chooser.setMultiSelectionEnabled(false);
        chooser.setPreferredSize(new Dimension(750, 375));
        chooser.setFileFilter(new FileFilter() {
            @Override
            public boolean accept(File file) {
                return kind.accepts(file);
            }

            @Override
            public String getDescription() {
                return kind.description;
            }
        });
        if (kind == Kind.IMAGE) {
            chooser.setAccessory(new ImagePreview(chooser));
        }

        JDialog dialog = new JDialog(owner);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setPreferredSize(new Dimension(750, 375));
        dialog.setTitle(title);
        dialog.getContentPane().add(chooser);

        chooser.addActionListener(event -> {
            dialog.dispose();
            if (JFileChooser.APPROVE_SELECTION.equals(event.getActionCommand())) {
                onChosen.accept(chooser.getSelectedFile());
            } else {
                onCancelled.run();
            }
        });

        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
    }

    /** A thumbnail of the selected image, beside the file list. */
    private static final class ImagePreview extends JComponent {

        private static final int THUMBNAIL_WIDTH = 90;

        private ImageIcon thumbnail;
        private File file;

        ImagePreview(JFileChooser chooser) {
            setPreferredSize(new Dimension(100, 50));
            chooser.addPropertyChangeListener(this::selectionChanged);
        }

        private void selectionChanged(PropertyChangeEvent event) {
            String property = event.getPropertyName();
            if (JFileChooser.DIRECTORY_CHANGED_PROPERTY.equals(property)) {
                file = null; // a new folder: no image selected
            } else if (JFileChooser.SELECTED_FILE_CHANGED_PROPERTY.equals(property)) {
                file = (File) event.getNewValue();
            } else {
                return;
            }
            thumbnail = null;
            if (isShowing()) {
                loadThumbnail();
                repaint();
            }
        }

        private void loadThumbnail() {
            if (file == null) {
                thumbnail = null;
                return;
            }
            ImageIcon icon = new ImageIcon(file.getPath());
            thumbnail = (icon.getIconWidth() > THUMBNAIL_WIDTH)
                ? new ImageIcon(icon.getImage().getScaledInstance(THUMBNAIL_WIDTH, -1, Image.SCALE_DEFAULT))
                : icon;
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (thumbnail == null) {
                loadThumbnail();
            }
            if (thumbnail != null) {
                int x = Math.max(5, (getWidth() / 2) - (thumbnail.getIconWidth() / 2));
                int y = Math.max(0, (getHeight() / 2) - (thumbnail.getIconHeight() / 2));
                thumbnail.paintIcon(this, g, x, y);
            }
        }

    }

}
