package meowmel.quantumhue.ui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The single visual vocabulary for QH pages, lifted from PlanQT's board.
 *
 * <p>Pages never paint raw rectangles for chrome any more: they ask for a card, a tile, a chip, a field, a
 * keycap or a scrollbar. That keeps the announcement page, shop and chat on the same border, highlight,
 * shadow and accent rules without copying geometry into three screen classes.</p>
 */
@SideOnly(Side.CLIENT)
public final class QhUi {

    private QhUi() {}

    // PlanQT tokens.
    public static final int CANVAS = 0xFF141414;
    public static final int SURFACE = 0xFF1A1C20;
    public static final int CARD = 0xFF23252A;
    public static final int HEAD = 0xFF2D2F35;
    public static final int EDGE = 0xFF34363C;
    public static final int HAIRLINE = 0xFF2C2E34;
    public static final int TEXT = 0xFFE8E9EE;
    public static final int MUTED = 0xFF9A9CA4;
    public static final int DIM = 0xFF6C6E76;
    public static final int GOLD = 0xFFFFD257;
    public static final int CYAN = 0xFF22D3EE;
    public static final int BLUE = 0xFF78B6F4;
    public static final int RUST = 0xFFF59A5C;
    public static final int GREEN = 0xFF5EE9B5;
    public static final int ERROR = 0xFFE05252;
    public static final int HOVER = 0xFF2E3036;
    public static final int SELECTED = 0xFF34363C;

    // ---------------------------------------------------------------- surfaces

    /** 1px edge + fill, exactly like PlanQT's {@code PlanPaint.card}. */
    public static void card(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w, y + h, EDGE);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, CARD);
    }

    /** Edge + fill + top highlight + bottom shadow; corners stay free. */
    public static void tile(int x, int y, int w, int h) {
        Gui.drawRect(x + 1, y, x + w - 1, y + 1, EDGE);
        Gui.drawRect(x + 1, y + h - 1, x + w - 1, y + h, EDGE);
        Gui.drawRect(x, y + 1, x + 1, y + h - 1, EDGE);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h - 1, EDGE);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, CARD);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
        Gui.drawRect(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x30000000);
    }

    /** Coloured tile for chat bubbles / semantic panels that keep their own fill. */
    public static void tile(int x, int y, int w, int h, int fill, int edge) {
        Gui.drawRect(x + 1, y, x + w - 1, y + 1, edge);
        Gui.drawRect(x + 1, y + h - 1, x + w - 1, y + h, edge);
        Gui.drawRect(x, y + 1, x + 1, y + h - 1, edge);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h - 1, edge);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
        Gui.drawRect(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x30000000);
    }

    public static void surface(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w, y + h, SURFACE);
    }

    public static void head(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w, y + h, HEAD);
    }

    public static void hairline(int x, int y, int w) {
        Gui.drawRect(x, y, x + w, y + 1, HAIRLINE);
    }

    /** A 2px selected bar or 1px hover bar on the left edge of a row. */
    public static void accentBar(int x, int y, int h, boolean selected) {
        Gui.drawRect(x, y, x + (selected ? 2 : 1), y + h, selected ? GOLD : withAlpha(GOLD, 0x80));
    }

    public static void chip(int x, int y, int w, int h) {
        Gui.drawRect(x, y, x + w, y + h, 0xFF26282D);
        Gui.drawRect(x, y, x + w, y + 1, EDGE);
        Gui.drawRect(x, y + h - 1, x + w, y + h, EDGE);
        Gui.drawRect(x, y, x + 1, y + h, EDGE);
        Gui.drawRect(x + w - 1, y, x + w, y + h, EDGE);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
        Gui.drawRect(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x30000000);
    }

    public static void field(int x, int y, int w, int h, boolean focused) {
        Gui.drawRect(x, y, x + w, y + h, 0xFF141518);
        Gui.drawRect(x, y, x + w, y + 1, focused ? GOLD : 0xFF3C3E45);
        Gui.drawRect(x, y + h - 1, x + w, y + h, focused ? GOLD : 0xFF3C3E45);
        Gui.drawRect(x, y, x + 1, y + h, focused ? GOLD : 0xFF3C3E45);
        Gui.drawRect(x + w - 1, y, x + w, y + h, focused ? GOLD : 0xFF3C3E45);
    }

    /** Keycap: filled body, top light, bottom shadow. */
    public static void keycap(int x, int y, int w, int h, boolean hovered, boolean primary) {
        int fill = primary ? (hovered ? 0xFF6B5A2E : 0xFF5A4A20) : (hovered ? HOVER : 0xFF26282D);
        Gui.drawRect(x + 1, y, x + w - 1, y + h, fill);
        Gui.drawRect(x, y + 1, x + w, y + h - 1, fill);
        Gui.drawRect(x + 1, y, x + w - 1, y + 1, primary ? 0x44FFFFFF : 0x22FFFFFF);
        Gui.drawRect(x + 1, y + h - 1, x + w - 1, y + h, 0x55000000);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
    }

    public static void keycapBorder(int x, int y, int w, int h, boolean primary) {
        int edge = primary ? GOLD : EDGE;
        Gui.drawRect(x, y, x + w, y + 1, edge);
        Gui.drawRect(x, y + h - 1, x + w, y + h, edge);
        Gui.drawRect(x, y, x + 1, y + h, edge);
        Gui.drawRect(x + w - 1, y, x + w, y + h, edge);
    }

    // ---------------------------------------------------------------- text

    public static void text(FontRenderer font, String text, int x, int y, int color) {
        font.drawString(text, x, y, color, false);
    }

    public static void textRight(FontRenderer font, String text, int right, int y, int color) {
        font.drawString(text, right - font.getStringWidth(text), y, color, false);
    }

    public static void textCentered(FontRenderer font, String text, int centerX, int y, int color) {
        font.drawString(text, centerX - font.getStringWidth(text) / 2, y, color, false);
    }

    public static void keycapLabel(FontRenderer font, String text, int x, int y, int w, int h, int color) {
        textCentered(font, text, x + w / 2, y + (h - font.FONT_HEIGHT) / 2 + 1, color);
    }

    // ---------------------------------------------------------------- scrollbar

    /** 3px track + 4px thumb; callers keep ownership of the scroll offset. */
    public static void scrollbar(int x, int y, int h, int offset, int maxScroll, int visible, boolean hovered) {
        if (maxScroll <= 0) return;
        Gui.drawRect(x, y, x + 3, y + h, 0xFF1A1C20);
        int thumbH = Math.max(12, h * visible / Math.max(visible, visible + maxScroll));
        int travel = Math.max(0, h - thumbH);
        int thumbY = y + (int) ((long) travel * offset / Math.max(1, maxScroll));
        Gui.drawRect(x, thumbY, x + 3, thumbY + thumbH, hovered ? 0xFFFFE7A0 : 0xCCD8B04A);
    }

    // ---------------------------------------------------------------- colors

    public static int withAlpha(int color, int alpha) {
        return (alpha & 0xFF) << 24 | (color & 0xFFFFFF);
    }

    public static int mix(int from, int to, float t) {
        float clamped = Math.max(0, Math.min(1, t));
        int a = (int) (((from >>> 24) & 0xFF) * (1 - clamped) + ((to >>> 24) & 0xFF) * clamped);
        int r = (int) (((from >> 16) & 0xFF) * (1 - clamped) + ((to >> 16) & 0xFF) * clamped);
        int g = (int) (((from >> 8) & 0xFF) * (1 - clamped) + ((to >> 8) & 0xFF) * clamped);
        int b = (int) ((from & 0xFF) * (1 - clamped) + (to & 0xFF) * clamped);
        return a << 24 | r << 16 | g << 8 | b;
    }
}
