package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * Runs heavy work (applying a project to the cache, opening one, bulk changes) while showing a
 * progress bar, with the editor's window frozen: the dialog is modal and cannot be closed, so
 * nothing else can be done until the work is finished. The work runs on a thread of its own, so
 * the bar keeps moving.
 */
final class ProgressDialog {

    /** Work that reports how far it has got. */
    interface Task<T> {
        T run(Progress progress) throws Exception;
    }

    /** Told how far the work has got: what it is doing, and how many of how many steps are done. */
    interface Progress {
        void step(String doing, int done, int total);
    }

    private ProgressDialog() {
    }

    /**
     * Runs work with a progress bar, the window frozen until it is done. Returns its result, or
     * throws what it threw. Called on the event dispatch thread.
     */
    static <T> T run(Window owner, String title, Task<T> task) throws Exception {
        JDialog dialog = new JDialog(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        JLabel doing = new JLabel("Starting...");
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);
        bar.setStringPainted(false);
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        panel.add(doing, BorderLayout.NORTH);
        panel.add(bar, BorderLayout.CENTER);
        panel.setPreferredSize(new Dimension(440, 80));
        dialog.getContentPane().add(panel);
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(owner);

        Object[] result = new Object[1];
        Exception[] failure = new Exception[1];
        Progress progress = (text, done, total) -> SwingUtilities.invokeLater(() -> {
            doing.setText(text);
            if (total > 0) {
                bar.setIndeterminate(false);
                bar.setMaximum(total);
                bar.setValue(done);
            }
        });
        Thread worker = new Thread(() -> {
            try {
                result[0] = task.run(progress);
            } catch (Exception e) {
                failure[0] = e;
            } catch (Error e) {
                failure[0] = new RuntimeException(e);
            } finally {
                SwingUtilities.invokeLater(dialog::dispose);
            }
        }, title);
        worker.setDaemon(true);
        // Started once the dialog is up (setVisible blocks until it is disposed).
        SwingUtilities.invokeLater(worker::start);
        dialog.setVisible(true);
        worker.join();
        if (failure[0] != null) {
            throw failure[0];
        }
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }

}
