package rspsi.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;

import javax.swing.Icon;
import javax.swing.UIManager;

import rspsi.Layers;
import rspsi.scene.Tool;

/**
 * The toolbar's icons, drawn rather than loaded, in the text colour so they suit the look and
 * feel: the four Scene tools, and aligning and distributing.
 */
final class Icons {

    private static final int SIZE = 18;

    private interface Painter {
        void paint(Graphics2D g);
    }

    private Icons() {
    }

    private static Icon of(Painter painter) {
        return new Icon() {
            @Override
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.translate(x, y);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color color = UIManager.getColor("Label.foreground");
                g.setColor(((component != null) && !component.isEnabled()) ? Color.GRAY : ((color != null) ? color : Color.DARK_GRAY));
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                painter.paint(g);
                g.dispose();
            }

            @Override
            public int getIconWidth() {
                return SIZE;
            }

            @Override
            public int getIconHeight() {
                return SIZE;
            }
        };
    }

    /** A Scene tool's icon. */
    static Icon tool(Tool tool) {
        return switch (tool) {
            case SELECT -> of(g -> {
                Polygon arrow = new Polygon(new int[]{5, 5, 8, 10, 12, 10, 14}, new int[]{2, 15, 12, 16, 15, 11, 11}, 7);
                g.fill(arrow);
            });
            case MOVE -> of(g -> {
                g.drawLine(9, 2, 9, 16);
                g.drawLine(2, 9, 16, 9);
                g.fill(new Polygon(new int[]{9, 6, 12}, new int[]{1, 5, 5}, 3));
                g.fill(new Polygon(new int[]{9, 6, 12}, new int[]{17, 13, 13}, 3));
                g.fill(new Polygon(new int[]{1, 5, 5}, new int[]{9, 6, 12}, 3));
                g.fill(new Polygon(new int[]{17, 13, 13}, new int[]{9, 6, 12}, 3));
            });
            case ROTATE -> of(g -> {
                g.draw(new Arc2D.Double(3, 3, 12, 12, 60, 280, Arc2D.OPEN));
                g.fill(new Polygon(new int[]{12, 17, 12}, new int[]{1, 4, 7}, 3));
            });
            case RESIZE -> of(g -> {
                g.drawRect(4, 4, 10, 10);
                g.fillRect(2, 2, 4, 4);
                g.fillRect(12, 2, 4, 4);
                g.fillRect(2, 12, 4, 4);
                g.fillRect(12, 12, 4, 4);
            });
        };
    }

    /** An Align icon: a line, and two bars lined up against it. */
    static Icon align(Layers.Align align) {
        return of(g -> {
            switch (align) {
                case LEFT -> {
                    g.drawLine(3, 2, 3, 16);
                    g.fillRect(5, 4, 10, 4);
                    g.fillRect(5, 10, 6, 4);
                }
                case CENTRE -> {
                    g.drawLine(9, 2, 9, 16);
                    g.fillRect(3, 4, 12, 4);
                    g.fillRect(5, 10, 8, 4);
                }
                case RIGHT -> {
                    g.drawLine(15, 2, 15, 16);
                    g.fillRect(3, 4, 10, 4);
                    g.fillRect(7, 10, 6, 4);
                }
                case TOP -> {
                    g.drawLine(2, 3, 16, 3);
                    g.fillRect(4, 5, 4, 10);
                    g.fillRect(10, 5, 4, 6);
                }
                case MIDDLE -> {
                    g.drawLine(2, 9, 16, 9);
                    g.fillRect(4, 3, 4, 12);
                    g.fillRect(10, 5, 4, 8);
                }
                case BOTTOM -> {
                    g.drawLine(2, 15, 16, 15);
                    g.fillRect(4, 3, 4, 10);
                    g.fillRect(10, 7, 4, 6);
                }
            }
        });
    }

    /** A Distribute icon: three bars, evenly spaced across or down. */
    static Icon distribute(boolean horizontal) {
        return of(g -> {
            if (horizontal) {
                g.drawLine(1, 2, 1, 16);
                g.drawLine(17, 2, 17, 16);
                g.fillRect(3, 5, 3, 8);
                g.fillRect(8, 3, 3, 12);
                g.fillRect(13, 6, 3, 6);
            } else {
                g.drawLine(2, 1, 16, 1);
                g.drawLine(2, 17, 16, 17);
                g.fillRect(5, 3, 8, 3);
                g.fillRect(3, 8, 12, 3);
                g.fillRect(6, 13, 6, 3);
            }
        });
    }

}
