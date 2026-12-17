package rspsi.gui;

import java.awt.BorderLayout;
import java.awt.Font;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;

import javax.swing.JPanel;

/**
 * The Console tab: everything the editor and the client print (standard output and error,
 * including log messages), as it would appear in a terminal. It keeps the last
 * {@link #MAX_LINES} lines.
 */
public class ConsolePanel extends JPanel {

    private static final int MAX_LINES = 5000;

    /** Output printed before the panel existed (from startup), shown when it is created. */
    private static final StringBuilder pending = new StringBuilder();
    private static ConsolePanel instance;

    private final JTextArea text = new JTextArea();

    public ConsolePanel() {
        super(new BorderLayout());
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        add(new JScrollPane(text), BorderLayout.CENTER);
        synchronized (pending) {
            instance = this;
            append(pending.toString());
            pending.setLength(0);
        }
    }

    /**
     * Copies standard output and error to the Console as well as the terminal. Call first thing,
     * before anything logs: the JDK's log handler keeps the error stream it first sees.
     */
    public static void install() {
        System.setOut(tee(System.out));
        System.setErr(tee(System.err));
    }

    private static PrintStream tee(PrintStream terminal) {
        OutputStream both = new OutputStream() {
            private final ByteArrayOutputStream line = new ByteArrayOutputStream();

            @Override
            public synchronized void write(int b) {
                terminal.write(b);
                line.write(b);
                if (b == '\n') {
                    flushLine();
                }
            }

            @Override
            public synchronized void write(byte[] bytes, int offset, int length) {
                terminal.write(bytes, offset, length);
                for (int i = offset; i < (offset + length); i++) {
                    line.write(bytes[i]);
                    if (bytes[i] == '\n') {
                        flushLine();
                    }
                }
            }

            @Override
            public synchronized void flush() {
                terminal.flush();
            }

            private void flushLine() {
                String text = line.toString(StandardCharsets.UTF_8);
                line.reset();
                post(text);
            }
        };
        return new PrintStream(both, true, StandardCharsets.UTF_8);
    }

    private static void post(String text) {
        synchronized (pending) {
            if (instance == null) {
                pending.append(text);
                return;
            }
        }
        SwingUtilities.invokeLater(() -> instance.append(text));
    }

    private void append(String line) {
        text.append(line);
        Document document = text.getDocument();
        int excess = text.getLineCount() - MAX_LINES;
        if (excess > 0) {
            try {
                document.remove(0, text.getLineEndOffset(excess - 1));
            } catch (BadLocationException e) {
                // cannot happen: the offset comes from the text itself
            }
        }
        text.setCaretPosition(document.getLength());
    }

}
