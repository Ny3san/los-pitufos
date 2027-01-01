package dev.pitufos.client.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Icons occupy the two rows before the printable characters. */
public enum Icons {
    COMBAT, MOVEMENT, MISC, VISUAL, DRDONUT, CONFIGS, FRIENDS,
    SETTINGS, GEAR, SEARCH, USER_ADD, ENTER, LOGO, DISC, DOWN, UP, CHECK, KEYBINDS, GLOW, PETAL, WIDGETS, ARROW,
    SPEAR_MACE, EXPLOSIVES, HUD, COSMETICS, BLATANT, APPEARANCE, GRID, LIST, BEDWARS, HG;

    static void draw(Canvas c, Icons icon, int x, int y, int color) {
        UiAtlas.sprite(c, icon.ordinal(), x, y, 9, color);
    }

    void paint(Graphics2D g) {
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (this) {
            case COMBAT, MOVEMENT, VISUAL, CONFIGS, KEYBINDS, APPEARANCE -> picture(g);
            case ARROW -> g.fillPolygon(new int[]{12, 21, 12, 3}, new int[]{2, 21, 16, 21}, 4);
            case MISC -> {
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int row = 0; row < 3; row++) {
                    int y = 5 + row * 7;
                    int knob = row == 1 ? 16 : 8;
                    line(g, 3, y, 21, y);
                    g.fillOval(knob - 3, y - 3, 6, 6);
                }
            }
            case FRIENDS -> {
                g.setComposite(AlphaComposite.SrcOver.derive(0.6f));
                g.fillOval(14, 5, 8, 8);
                shoulders(g, 16);
                g.setComposite(AlphaComposite.SrcOver);
                g.fillOval(4, 2, 10, 10);
                shoulders(g, 9);
            }
            case DRDONUT -> {
                g.fillOval(1, 1, 22, 22);
                g.setComposite(AlphaComposite.Clear);
                g.fillOval(8, 8, 8, 8);
                g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                // sprinkles, each turned another way
                for (int turn : new int[]{20, 100, -30, 60, 0, 125}) {
                    var at = g.getTransform();
                    g.rotate(Math.toRadians(turn), 12, 4.6);
                    g.draw(new java.awt.geom.Line2D.Float(10.8f, 4.6f, 13.2f, 4.6f));
                    g.setTransform(at);
                    g.rotate(Math.PI / 3, 12, 12);
                }
            }
            case SETTINGS -> {
                g.fillOval(9, 2, 13, 13);
                g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                line(g, 5, 19, 14, 10);
                g.setComposite(AlphaComposite.Clear);
                g.fillPolygon(new int[]{18, 13, 13, 17, 23, 23}, new int[]{1, 6, 10, 10, 4, 1}, 6);
                g.fillOval(4, 18, 2, 2);
            }
            case USER_ADD -> {
                g.drawOval(5, 3, 6, 7);
                g.drawArc(1, 13, 14, 14, 0, 180);
                line(g, 16, 11, 22, 11);
                line(g, 19, 8, 19, 14);
            }
            case GEAR -> {
                g.drawOval(8, 8, 8, 8);
                for (int i = 0; i < 8; i++) {
                    g.drawLine(12, 2, 12, 5);
                    g.rotate(Math.PI / 4, 12, 12);
                }
            }
            case SEARCH -> {
                g.drawOval(4, 4, 12, 12);
                line(g, 15, 15, 21, 21);
            }
            case ENTER -> {
                line(g, 20, 6, 20, 14, 5, 14);
                line(g, 10, 9, 5, 14, 10, 19);
            }
            case LOGO -> {
                g.fillPolygon(new int[]{1, 7, 15, 13, 7, 5}, new int[]{17, 1, 19, 24, 11, 17}, 6);
                g.fillPolygon(new int[]{12, 15, 23, 18}, new int[]{7, 1, 17, 17}, 4);
            }
            case DISC -> g.fillOval(0, 0, 24, 24);
            case WIDGETS -> {
                g.fillRoundRect(2, 3, 9, 9, 1, 1);
                g.fillRoundRect(2, 14, 9, 9, 1, 1);
                g.fillRoundRect(13, 14, 9, 9, 1, 1);
                g.fillPolygon(new int[]{17, 23, 17, 11}, new int[]{2, 8, 14, 8}, 4);
            }
            case GLOW -> {
                // smoothstep falloff, like the fog
                float[] at = new float[13];
                Color[] colors = new Color[13];
                for (int i = 0; i < 13; i++) {
                    at[i] = i / 12f;
                    colors[i] = new Color(1, 1, 1, (1 - at[i]) * (1 - at[i]) * (1 + 2 * at[i]));
                }
                g.setPaint(new RadialGradientPaint(12, 12, 12, at, colors));
                g.fillRect(0, 0, 24, 24);
            }
            case PETAL -> {
                Path2D petal = new Path2D.Float();
                petal.moveTo(12, 22);
                petal.curveTo(1, 16, 3, 5, 9, 2);
                petal.lineTo(12, 6);
                petal.lineTo(15, 2);
                petal.curveTo(21, 5, 23, 16, 12, 22);
                g.setPaint(new java.awt.GradientPaint(0, 2, Color.WHITE, 0, 22, new Color(255, 214, 236)));
                g.fill(petal);
            }
            case SPEAR_MACE -> {
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                line(g, 3, 21, 16, 8);
                g.fillPolygon(new int[]{22, 20, 13}, new int[]{2, 11, 4}, 3);
                line(g, 21, 21, 8, 8);
                g.fillRoundRect(2, 2, 9, 9, 3, 3);
            }
            case EXPLOSIVES -> {
                g.fillOval(2, 8, 15, 15);
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                line(g, 14, 10, 17, 7);
                line(g, 20, 1, 20, 3);
                line(g, 21, 7, 23, 7);
                line(g, 17, 3, 17, 3);
            }
            case HUD -> {
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawRoundRect(2, 4, 20, 16, 4, 4);
                line(g, 6, 9, 12, 9);
                line(g, 6, 13, 9, 13);
            }
            case COSMETICS -> {
                // a hat over glasses
                g.fillPolygon(new int[]{7, 17, 19, 5}, new int[]{1, 1, 9, 9}, 4);
                g.fillRoundRect(0, 10, 24, 3, 3, 3);
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawOval(3, 16, 6, 6);
                g.drawOval(15, 16, 6, 6);
                line(g, 9, 18, 15, 18);
            }
            case BLATANT -> {
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                line(g, 12, 3, 22, 21, 2, 21, 12, 3);
                line(g, 12, 10, 12, 14);
                g.fillOval(11, 16, 3, 3);
            }
            case BEDWARS -> {
                g.fillRoundRect(1, 4, 4, 17, 2, 2);
                g.fillRoundRect(6, 8, 6, 5, 3, 3);
                g.fillRoundRect(6, 14, 17, 4, 2, 2);
                g.fillRoundRect(13, 9, 10, 9, 3, 3);
                g.fillRoundRect(20, 14, 3, 7, 2, 2);
            }
            case HG -> { // a bowl of soup
                g.fillArc(1, 3, 22, 20, 180, 180);
                g.fillRoundRect(8, 20, 8, 3, 2, 2);
                line(g, 8, 9, 8, 5);
                line(g, 12, 9, 12, 3);
                line(g, 16, 9, 16, 5);
            }
            case GRID -> {
                for (int i = 0; i < 4; i++) g.fillRoundRect(2 + i % 2 * 11, 2 + i / 2 * 11, 9, 9, 3, 3);
            }
            case LIST -> {
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int y = 5; y < 20; y += 7) line(g, 3, y, 21, y);
            }
            case DOWN, UP, CHECK -> {
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (this == CHECK) line(g, 5, 12, 10, 17, 19, 7);
                else if (this == UP) line(g, 5, 15, 12, 8, 19, 15);
                else line(g, 5, 9, 12, 16, 19, 9);
            }
        }
    }

    private static void shoulders(Graphics2D g, int x) {
        Path2D path = new Path2D.Float();
        path.moveTo(x - 8, 20);
        path.curveTo(x - 8, 12, x + 8, 12, x + 8, 20);
        path.curveTo(x + 8, 23, x - 8, 23, x - 8, 20);
        g.fill(path);
    }

    /** The white 48 px picture of the same name in textures/gui/icons. */
    private void picture(Graphics2D g) {
        String path = "/assets/pitufosclient/textures/gui/icons/" + name().toLowerCase(Locale.ROOT) + ".png";
        try (var in = Icons.class.getResourceAsStream(path)) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(ImageIO.read(in), 0, 0, 24, 24, null);
        } catch (IOException e) {
            throw new UncheckedIOException(path, e);
        }
    }

    private static void line(Graphics2D g, int... points) {
        Path2D path = new Path2D.Float();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        g.draw(path);
    }
}
