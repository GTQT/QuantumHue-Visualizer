package meowmel.quantumhue.page;

import meowmel.quantumhue.api.ClientPageModel;
import meowmel.quantumhue.ui.QhUi;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/** The provider supplies data and actions. QuantumHue owns layout, input and rendering. */
@SideOnly(Side.CLIENT)
public final class ExtensionPageScreen extends PageScreen {
    private static final int GAP = 6;
    private static final int BUTTON_HEIGHT = 22;
    private static final int METRIC_HEIGHT = 36;

    private final ClientPageRegistry.Page page;
    private final List<String> lines = new ArrayList<>();
    private ClientPageModel model;
    private int buttonColumns;
    private int metricColumns;
    private int metricTop;
    private int detailsTop;
    private int scroll;
    private int maxScroll;
    private int dragOffset = -1;

    static void open(ClientPageRegistry.Page page) {
        Minecraft client = Minecraft.getMinecraft();
        client.addScheduledTask(() -> {
            ClientPageModel initial = page.snapshot();
            if (initial != null) client.displayGuiScreen(new ExtensionPageScreen(page, initial));
        });
    }

    private ExtensionPageScreen(ClientPageRegistry.Page page, ClientPageModel initial) {
        this.page = page;
        this.model = initial;
    }

    @Override
    protected void computeLayout() {
        super.computeLayout();
        // Extensions have no side tabs. Reserve only the scrollbar gutter.
        contentWidth = winWidth - 2 * PageTheme.PAD - PageTheme.SCROLL_W - 4;
    }

    @Override
    protected void initPage() {
        dragOffset = -1;
        layout(true);
    }

    @Override
    protected String pageTitle() {
        return model.title;
    }

    @Override
    protected String pageStatus() {
        return model.status;
    }

    @Override
    protected void drawHeader() {
        drawHeader(true, model.statusColor);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        refresh();
    }

    private void refresh() {
        if (mc.currentScreen != this) return;
        ClientPageModel next = page.snapshot();
        if (next == null) {
            closePage();
            return;
        }
        if (next == model) return;
        boolean rewrap = !next.rows.equals(model.rows);
        model = next;
        layout(rewrap);
    }

    private void layout(boolean rewrap) {
        int innerWidth = contentWidth - 2 * PageTheme.GAP;
        buttonColumns = Math.max(1, Math.min(model.buttons.size(), (innerWidth + GAP) / (90 + GAP)));
        metricColumns = Math.max(1, Math.min(model.metrics.size(), (innerWidth + GAP) / (112 + GAP)));
        int buttonRows = (model.buttons.size() + buttonColumns - 1) / buttonColumns;
        int metricRows = (model.metrics.size() + metricColumns - 1) / metricColumns;
        metricTop = PageTheme.GAP + buttonRows * (BUTTON_HEIGHT + GAP);
        detailsTop = metricTop + metricRows * (METRIC_HEIGHT + GAP);
        if (rewrap) {
            lines.clear();
            for (String row : model.rows) {
                lines.addAll(fontRenderer.listFormattedStringToWidth(row, innerWidth));
            }
        }
        int height = detailsTop + lines.size() * (fontRenderer.FONT_HEIGHT + 4) + PageTheme.GAP;
        maxScroll = Math.max(0, height - contentHeight);
        scroll = clamp(0, maxScroll, scroll);
        if (maxScroll == 0) dragOffset = -1;
    }

    private int columnStep(int columns) {
        return (contentWidth - 2 * PageTheme.GAP + GAP) / columns;
    }

    @Override
    protected void drawPage(int mouseX, int mouseY) {
        int left = contentX + PageTheme.GAP;
        int top = contentY - scroll;
        int hovered = buttonAt(mouseX, mouseY);
        beginClip(contentX, contentY, contentWidth, contentHeight);
        try {
            int step = columnStep(buttonColumns);
            for (int i = 0; i < model.buttons.size(); i++) {
                int x = left + i % buttonColumns * step;
                int y = top + PageTheme.GAP + i / buttonColumns * (BUTTON_HEIGHT + GAP);
                if (y >= contentY + contentHeight) break;
                if (y + BUTTON_HEIGHT > contentY) drawButton(model.buttons.get(i), x, y, step - GAP, i == hovered);
            }
            step = columnStep(metricColumns);
            for (int i = 0; i < model.metrics.size(); i++) {
                int x = left + i % metricColumns * step;
                int y = top + metricTop + i / metricColumns * (METRIC_HEIGHT + GAP);
                if (y >= contentY + contentHeight) break;
                if (y + METRIC_HEIGHT <= contentY) continue;
                ClientPageModel.Metric metric = model.metrics.get(i);
                QhUi.tile(x, y, step - GAP, METRIC_HEIGHT);
                fill(x + 1, y + 3, 2, METRIC_HEIGHT - 6, metric.color);
                text(fontRenderer.trimStringToWidth(metric.label, step - GAP - 16), x + 8, y + 7, PageTheme.TEXT_DIM);
                text(fontRenderer.trimStringToWidth(metric.value, step - GAP - 16), x + 8, y + 20, metric.color);
            }
            int lineHeight = fontRenderer.FONT_HEIGHT + 4;
            for (int i = Math.max(0, (scroll - detailsTop) / lineHeight); i < lines.size(); i++) {
                int y = top + detailsTop + i * lineHeight;
                if (y >= contentY + contentHeight) break;
                text(lines.get(i), left, y + 2, PageTheme.TEXT);
            }
        } finally {
            endClip();
            resetDrawState();
        }
        if (maxScroll > 0) {
            drawScrollbar(contentX + contentWidth + 2, contentY, PageTheme.SCROLL_W, contentHeight,
                    scroll, maxScroll, dragOffset >= 0, mouseX, mouseY);
        }
    }

    private void drawButton(ClientPageModel.Button button, int x, int y, int w, boolean hovered) {
        int fill = button.active ? (hovered ? PageTheme.BTN_PRIMARY_HOVER : PageTheme.BTN_PRIMARY)
                : (hovered ? QhUi.HOVER : QhUi.CARD);
        QhUi.tile(x, y, w, BUTTON_HEIGHT, fill, hovered || button.active ? PageTheme.ACCENT : QhUi.EDGE);
        if (button.toggle) {
            fill(x + 6, y + 7, 14, 8, PageTheme.FIELD_BG);
            fill(x + (button.active ? 13 : 7), y + 8, 6, 6, button.active ? PageTheme.ACCENT : PageTheme.TEXT_DIM);
            x += 17;
            w -= 17;
        }
        QhUi.keycapLabel(fontRenderer, fontRenderer.trimStringToWidth(button.label, w - 12),
                x, y, w, BUTTON_HEIGHT, PageTheme.TITLE);
    }

    private int buttonAt(int mouseX, int mouseY) {
        if (!in(mouseX, mouseY, contentX, contentY, contentWidth, contentHeight)) return -1;
        int x = mouseX - contentX - PageTheme.GAP;
        int y = mouseY - contentY + scroll - PageTheme.GAP;
        int step = columnStep(buttonColumns);
        if (x < 0 || y < 0 || x / step >= buttonColumns || x % step >= step - GAP ||
                y % (BUTTON_HEIGHT + GAP) >= BUTTON_HEIGHT) return -1;
        int index = y / (BUTTON_HEIGHT + GAP) * buttonColumns + x / step;
        return index < model.buttons.size() ? index : -1;
    }

    @Override
    protected boolean mousePageClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return false;
        if (maxScroll > 0 && in(mouseX, mouseY, contentX + contentWidth, contentY,
                PageTheme.SCROLL_W + 4, contentHeight)) {
            int thumb = thumbHeight(contentHeight, maxScroll);
            int offset = mouseY - contentY - scroll * (contentHeight - thumb) / maxScroll;
            if (offset >= 0 && offset < thumb) dragOffset = offset;
            else scroll = clamp(0, maxScroll, scroll + (offset < 0 ? -contentHeight : contentHeight));
            return true;
        }
        int index = buttonAt(mouseX, mouseY);
        if (index < 0) return false;
        if (page.isRegistered()) model.buttons.get(index).action.run();
        refresh();
        return true;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        if (button != 0 || dragOffset < 0) return;
        int travel = contentHeight - thumbHeight(contentHeight, maxScroll);
        scroll = clamp(0, maxScroll, (mouseY - contentY - dragOffset) * maxScroll / Math.max(1, travel));
    }

    @Override
    protected boolean mousePageReleased(int mouseX, int mouseY, int state) {
        if (state != 0 || dragOffset < 0) return false;
        dragOffset = -1;
        return true;
    }

    @Override
    protected boolean mousePageScrolled(int mouseX, int mouseY, int wheel) {
        if (maxScroll == 0 || !in(mouseX, mouseY, contentX, contentY, winWidth - 2 * PageTheme.PAD, contentHeight)) {
            return false;
        }
        scroll = clamp(0, maxScroll, scroll - Integer.signum(wheel) * 18);
        return true;
    }

    @Override
    protected boolean keyPageTyped(char typedChar, int keyCode) {
        switch (keyCode) {
            case Keyboard.KEY_UP: scroll -= 18; break;
            case Keyboard.KEY_DOWN: scroll += 18; break;
            case Keyboard.KEY_PRIOR: scroll -= contentHeight; break;
            case Keyboard.KEY_NEXT: scroll += contentHeight; break;
            case Keyboard.KEY_HOME: scroll = 0; break;
            case Keyboard.KEY_END: scroll = maxScroll; break;
            default: return false;
        }
        scroll = clamp(0, maxScroll, scroll);
        return true;
    }
}
