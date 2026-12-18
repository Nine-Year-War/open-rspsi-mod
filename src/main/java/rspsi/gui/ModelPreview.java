package rspsi.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import rspsi.library.Asset;
import rspsi.library.Previews;

/**
 * A model drawn by the game client, turnable: drag to turn it, the mouse wheel to zoom,
 * double-click to look again from the start.
 */
final class ModelPreview extends JComponent {

    static final int WIDTH = 260;
    static final int HEIGHT = 200;

    private Asset asset;
    private Previews.View view = Previews.View.DEFAULT;
    private BufferedImage image;
    private String message = " ";
    /** A drawing is under way; and whether the view changed meanwhile (draw again when it is done). */
    private boolean drawing;
    private boolean again;
    private Point dragFrom;
    private Previews.View dragView;

    ModelPreview() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setMinimumSize(new Dimension(WIDTH, HEIGHT));
        setToolTipText("Drag to turn, mouse wheel to zoom, double-click to reset");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                dragFrom = e.getPoint();
                dragView = view;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if ((dragFrom == null) || (asset == null)) {
                    return;
                }
                int dx = e.getX() - dragFrom.x;
                int dy = e.getY() - dragFrom.y;
                setView(new Previews.View(dragView.zoom(), Math.clamp(dragView.pitch() + (dy * 4), 0, 512), dragView.yaw() - (dx * 4)));
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    setView(Previews.View.DEFAULT);
                }
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if ((asset != null) && (view.zoom() > 0)) {
                    setView(new Previews.View(Math.max(16, (int) Math.round(view.zoom() * Math.pow(1.1, e.getPreciseWheelRotation()))),
                        view.pitch(), view.yaw()));
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    /** Shows an asset's model, from the start. */
    void show(Asset asset) {
        this.asset = asset;
        image = null;
        message = "Loading...";
        view = Previews.View.DEFAULT;
        draw();
        repaint();
    }

    private void setView(Previews.View view) {
        this.view = view;
        draw();
    }

    private void draw() {
        if (asset == null) {
            return;
        }
        if (drawing) {
            again = true;
            return;
        }
        drawing = true;
        Asset drawn = asset;
        Previews.model(asset, WIDTH, HEIGHT, view).whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
            drawing = false;
            if (drawn != asset) {
                draw(); // another asset was chosen meanwhile
                return;
            }
            if (error != null) {
                rspsi.Log.error("Could not draw " + drawn.title(), error);
            }
            if ((result == null) || (error != null)) {
                image = null;
                message = "No model to show";
            } else {
                image = result.image();
                if (view.zoom() == 0) {
                    view = new Previews.View(result.zoom(), view.pitch(), view.yaw());
                }
            }
            repaint();
            if (again) {
                again = false;
                draw();
            }
        }));
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(new Color(Previews.BACKGROUND));
        g.fillRect(0, 0, getWidth(), getHeight());
        if (image != null) {
            g.drawImage(image, (getWidth() - image.getWidth()) / 2, (getHeight() - image.getHeight()) / 2, null);
        } else {
            g.setColor(Color.LIGHT_GRAY);
            g.drawString(message, 10, getHeight() / 2);
        }
    }

}
