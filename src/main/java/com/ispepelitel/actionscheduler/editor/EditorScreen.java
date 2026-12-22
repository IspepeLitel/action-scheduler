package com.ispepelitel.actionscheduler.editor;

import com.ispepelitel.actionscheduler.client.ActionRecorder;
import com.ispepelitel.actionscheduler.client.ActionSchedulerClient;
import com.ispepelitel.actionscheduler.client.EditorSession;
import com.ispepelitel.actionscheduler.client.MinecraftInputSink;
import com.ispepelitel.actionscheduler.model.ActionBlock;
import com.ispepelitel.actionscheduler.model.BlockCategory;
import com.ispepelitel.actionscheduler.model.BlockKind;
import com.ispepelitel.actionscheduler.model.BlockStack;
import com.ispepelitel.actionscheduler.model.KeyNames;
import com.ispepelitel.actionscheduler.model.ScriptDocument;
import com.ispepelitel.actionscheduler.model.ScriptSettings;
import com.ispepelitel.actionscheduler.model.StackOps;
import com.ispepelitel.actionscheduler.storage.ScriptCodec;
import com.ispepelitel.actionscheduler.storage.ScriptStorage;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * The visual script editor: palette on the left, infinite canvas in the middle, inspector on
 * the right. Immediate-mode UI: every frame draws the interface and registers clickable
 * "hotspots"; input handlers consult the hotspots from the last frame.
 */
public final class EditorScreen extends Screen {
    // ---- layout (0.1.0 values kept)
    private static final int SIDEBAR_WIDTH = 174;
    private static final int TOPBAR_HEIGHT = 34;
    private static final int STATUS_HEIGHT = 25;
    private static final int INSPECTOR_WIDTH = 188;
    private static final double MIN_ZOOM = 0.55;
    private static final double MAX_ZOOM = 1.65;
    private static final int DRAG_THRESHOLD = 3;
    private static final int SNAP_RADIUS_PX = 22;
    private static final int PALETTE_ENTRY_H = 22;

    // ---- dark theme (0.1.0 colors kept, new ones in the same family)
    private static final int C_BG = 0xFF111720;
    private static final int C_TOPBAR = 0xFF1B2430;
    private static final int C_SIDEBAR = 0xFF202A37;
    private static final int C_CANVAS = 0xFF121923;
    private static final int C_GRID = 0xFF283342;
    private static final int C_TEXT = 0xFFE7EDF5;
    private static final int C_TEXT2 = 0xFFB9C5D4;
    private static final int C_MUTED = 0xFF8492A5;
    private static final int C_HEADER = 0xFF91A1B5;
    private static final int C_CATEGORY = 0xFF718198;
    private static final int C_HINT = 0xFF8D9BAE;
    private static final int C_PANEL = 0xFF1A222D;
    private static final int C_BORDER = 0xFF2C3746;
    private static final int C_FIELD = 0xFF121923;
    private static final int C_FIELD_FOCUS = 0xFF0B1016;
    private static final int C_ACCENT = 0xFF4C9AFF;
    private static final int C_GREEN = 0xFF2F9E55;
    private static final int C_RED = 0xFFD9434A;
    private static final int C_SELECT = 0xFFFFD24C;
    private static final int C_BUTTON = 0xFF2A3544;
    private static final int C_BUTTON_HOVER = 0xFF37465B;

    /** Exponential moving average of render time, read by the performance game test. */
    public static volatile double avgRenderMicros;
    public static volatile long renderedFrames;

    private enum Mode { NONE, PRESS_BLOCK, PRESS_PALETTE, DRAG_GROUP, BAND, PAN }

    private record Hotspot(int x0, int y0, int x1, int y1, Runnable onClick, DoubleConsumer onScroll) {
        boolean contains(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    private record PaletteItem(int x0, int y0, int x1, int y1, BlockKind kind) {}

    private record MenuItem(String label, Runnable action, boolean enabled) {}

    private final EditorSession session;
    private final String openingStatus;
    private BlockLabels labels;
    private BlockLayout layout;
    private BlockLayout dragLayout;
    private boolean layoutDirty = true;

    private final List<Hotspot> hotspots = new ArrayList<>();
    private final List<PaletteItem> paletteItems = new ArrayList<>();

    private Mode mode = Mode.NONE;
    private double pressX;
    private double pressY;
    private BlockLayout.Box pressBox;
    private boolean pressSingle;
    private BlockKind pressKind;
    private double pressItemDX;
    private double pressItemDY;
    private BlockStack dragStack;
    private boolean dragFromPalette;
    private double grabDX;
    private double grabDY;
    private double dragHeight;
    private double dragWidth;
    private BlockLayout.Snap snap;
    private double bandX0;
    private double bandY0;
    private double bandX1;
    private double bandY1;
    private double panMoved;
    private int panButton;

    private double targetZoom;
    private double anchorSX;
    private double anchorSY;
    private double anchorWX;
    private double anchorWY;
    private long lastFrameNanos;

    private double paletteScroll;
    private double paletteContentH;
    private double inspectorScroll;
    private double inspectorContentH;
    private int newStackCascade;

    private String status = "";
    private int statusColor = C_TEXT2;
    private int statusTicks;

    private boolean menuOpen;
    private int menuX;
    private int menuY;
    private final List<MenuItem> menuItems = new ArrayList<>();

    private boolean scriptsOpen;
    private List<ScriptStorage.ScriptEntry> scriptEntries = new ArrayList<>();
    private String pendingDelete;
    private String pendingOpen;
    private double scriptsScroll;

    private boolean pressShift;
    private boolean pendingNew;
    private long pendingSaveUntil;
    /** Screen pixels per editor pixel relative to the GUI scale; below 1 when the editor would not fit. */
    private double uiScale = 1.0;
    private TextField focusedField;
    private ActionBlock captureTarget;
    private boolean focusFirstField;
    private String lastScrollField;
    private long lastScrollTime;

    public EditorScreen(EditorSession session) {
        this(session, (String) null);
    }

    public EditorScreen(EditorSession session, String openingStatus) {
        super(Component.literal("Action Scheduler"));
        this.session = session;
        this.openingStatus = openingStatus;
    }

    /** Screen to return to on close (Mod Menu), or null to go back to the game. */
    private net.minecraft.client.gui.screens.Screen parent;

    /** Opened from the Mods list: closing returns there. */
    public EditorScreen(EditorSession session, net.minecraft.client.gui.screens.Screen parent) {
        this(session, (String) null);
        this.parent = parent;
    }

    /**
     * The editor needs about {@value EditorFit#MIN_WIDTH}×{@value EditorFit#MIN_HEIGHT} GUI pixels. With a big GUI
     * scale or a small window it is drawn smaller instead of squeezing the canvas to nothing.
     */
    private void fitToWindow() {
        if (minecraft == null) return;
        com.mojang.blaze3d.platform.Window window = minecraft.getWindow();
        uiScale = EditorFit.scale(window.getWidth(), window.getHeight(), window.getGuiScale());
        width = (int) Math.floor(window.getGuiScaledWidth() / uiScale);
        height = (int) Math.floor(window.getGuiScaledHeight() / uiScale);
    }

    /** Mouse event in editor coordinates. */
    private MouseButtonEvent toEditor(MouseButtonEvent event) {
        if (uiScale == 1.0) return event;
        return new MouseButtonEvent(event.x() / uiScale, event.y() / uiScale, event.buttonInfo());
    }

    /** Editor pixels per GUI pixel (1 unless the editor had to shrink to fit); for tests. */
    public double uiScale() {
        return uiScale;
    }

    @Override
    public void onClose() {
        if (parent != null && minecraft != null) minecraft.setScreen(parent);
        else super.onClose();
    }

    // =====================================================================================
    // lifecycle
    // =====================================================================================

    @Override
    protected void init() {
        fitToWindow();
        labels = new BlockLabels(EditorScreen::tr, EditorScreen::keyDisplay, EditorScreen::buttonDisplay);
        layout = new BlockLayout(labels, font::width);
        dragLayout = new BlockLayout(labels, font::width);
        targetZoom = session.zoom;
        layoutDirty = true;
        String warning = session.takeLoadWarning();
        if (warning != null) setStatus(tr("message.action_scheduler.autosave_broken"), C_RED);
        if (openingStatus != null && status.isEmpty()) setStatus(openingStatus, C_GREEN);
        String focusId = session.takeFocusBlockId();
        if (focusId != null) {
            ActionBlock b = StackOps.findById(doc(), focusId);
            if (b != null) focusOn(b);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The editor paints its own opaque background; skipping the vanilla blur saves a full-screen pass.
    }

    @Override
    public void tick() {
        if (statusTicks > 0) statusTicks--;
    }

    @Override
    public void removed() {
        if (dragStack != null) {
            // Never lose blocks that are in the middle of a drag.
            dragStack.setPosition(Math.round(dragStack.x()), Math.round(dragStack.y()));
            doc().stacks().add(dragStack);
            dragStack = null;
        }
        if (focusedField != null) commitField();
        mode = Mode.NONE;
        session.zoom = targetZoom > 0 ? targetZoom : session.zoom;
        session.autosave();
    }

    private ScriptDocument doc() {
        return session.document();
    }

    private void invalidate() {
        layoutDirty = true;
    }

    private void ensureLayout() {
        if (layoutDirty) {
            layout.layout(doc());
            layoutDirty = false;
        }
    }

    // =====================================================================================
    // text helpers
    // =====================================================================================

    static String tr(String key) {
        // No arguments: take the text as it is. I18n.get always runs String.format, which turns a plain "%"
        // (as in "chance {n}%" or "Probability, %") into "Format error".
        return I18n.exists(key) ? net.minecraft.locale.Language.getInstance().getOrDefault(key) : key;
    }

    static String tr(String key, Object... args) {
        return I18n.exists(key) ? I18n.get(key, args) : key;
    }

    static String keyDisplay(String keyName) {
        InputConstants.Key key = MinecraftInputSink.key(keyName);
        if (key == null) return KeyNames.shortName(keyName);
        String s = key.getDisplayName().getString();
        return s.isBlank() ? KeyNames.shortName(keyName) : s;
    }

    static String buttonDisplay(String button) {
        return tr("button.action_scheduler.mouse." + KeyNames.normalizeMouseButton(button).toLowerCase(Locale.ROOT));
    }

    private void setStatus(String text, int color) {
        status = text;
        statusColor = color;
        statusTicks = 100;
    }

    private void setStatusKey(String key, int color) {
        setStatus(tr(key), color);
    }

    // =====================================================================================
    // coordinates
    // =====================================================================================

    private double canvasRight() { return width - INSPECTOR_WIDTH; }
    private double canvasBottom() { return height - STATUS_HEIGHT; }

    private boolean inCanvas(double x, double y) {
        return x >= SIDEBAR_WIDTH && x < canvasRight() && y >= TOPBAR_HEIGHT && y < canvasBottom();
    }

    private double screenX(double wx) { return SIDEBAR_WIDTH + (wx + session.cameraX) * session.zoom; }
    private double screenY(double wy) { return TOPBAR_HEIGHT + (wy + session.cameraY) * session.zoom; }
    private double worldX(double sx) { return (sx - SIDEBAR_WIDTH) / session.zoom - session.cameraX; }
    private double worldY(double sy) { return (sy - TOPBAR_HEIGHT) / session.zoom - session.cameraY; }

    private void focusOn(ActionBlock block) {
        ensureLayout();
        BlockLayout.Box box = layout.box(block);
        if (box == null) return;
        double cx = box.x + box.w / 2;
        double cy = box.y + Math.min(box.h, 120) / 2;
        session.cameraX = ((canvasRight() - SIDEBAR_WIDTH) / 2) / session.zoom - cx;
        session.cameraY = ((canvasBottom() - TOPBAR_HEIGHT) / 2) / session.zoom - cy;
    }

    private void frameAll() {
        ensureLayout();
        double[] b = layout.contentBounds();
        if (b == null) {
            session.cameraX = 30;
            session.cameraY = 30;
            return;
        }
        double cw = canvasRight() - SIDEBAR_WIDTH;
        double ch = canvasBottom() - TOPBAR_HEIGHT;
        double z = Math.min(cw / (b[2] - b[0] + 80), ch / (b[3] - b[1] + 80));
        session.zoom = targetZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.min(1.0, z)));
        session.cameraX = (cw / 2) / session.zoom - (b[0] + b[2]) / 2;
        session.cameraY = (ch / 2) / session.zoom - (b[1] + b[3]) / 2;
    }

    private void updateZoomAnimation() {
        long now = System.nanoTime();
        double dt = lastFrameNanos == 0 ? 0.016 : Math.min(0.1, (now - lastFrameNanos) / 1e9);
        lastFrameNanos = now;
        if (Math.abs(targetZoom - session.zoom) < 0.0005) {
            if (session.zoom != targetZoom && targetZoom > 0) {
                session.zoom = targetZoom;
                session.cameraX = (anchorSX - SIDEBAR_WIDTH) / session.zoom - anchorWX;
                session.cameraY = (anchorSY - TOPBAR_HEIGHT) / session.zoom - anchorWY;
            }
            return;
        }
        double a = 1 - Math.exp(-dt * 16);
        session.zoom += (targetZoom - session.zoom) * a;
        session.cameraX = (anchorSX - SIDEBAR_WIDTH) / session.zoom - anchorWX;
        session.cameraY = (anchorSY - TOPBAR_HEIGHT) / session.zoom - anchorWY;
    }

    // =====================================================================================
    // rendering
    // =====================================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (uiScale == 1.0) {
            renderEditor(g, mouseX, mouseY, delta);
            return;
        }
        g.pose().pushMatrix();
        g.pose().scale((float) uiScale, (float) uiScale);
        renderEditor(g, (int) Math.floor(mouseX / uiScale), (int) Math.floor(mouseY / uiScale), delta);
        g.pose().popMatrix();
    }

    private void renderEditor(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long start = System.nanoTime();
        hotspots.clear();
        updateZoomAnimation();
        ensureLayout();

        g.fill(0, 0, width, height, C_BG);
        renderCanvas(g, mouseX, mouseY);
        renderPalette(g, mouseX, mouseY);
        renderInspector(g, mouseX, mouseY);
        renderTopBar(g, mouseX, mouseY);
        renderStatusBar(g);
        if (scriptsOpen) renderScriptsPanel(g, mouseX, mouseY);
        if (menuOpen) renderMenu(g, mouseX, mouseY);
        if (mode == Mode.DRAG_GROUP && mouseX < SIDEBAR_WIDTH) {
            g.fill(0, TOPBAR_HEIGHT, SIDEBAR_WIDTH, height - STATUS_HEIGHT, 0x55D9434A);
            String t = tr("editor.action_scheduler.drop_to_delete");
            g.drawCenteredString(font, t, SIDEBAR_WIDTH / 2, height / 2, C_TEXT);
        }
        super.render(g, mouseX, mouseY, delta);

        double micros = (System.nanoTime() - start) / 1000.0;
        avgRenderMicros = renderedFrames == 0 ? micros : avgRenderMicros * 0.95 + micros * 0.05;
        renderedFrames++;
    }

    private void renderCanvas(GuiGraphics g, int mouseX, int mouseY) {
        int cx0 = SIDEBAR_WIDTH;
        int cy0 = TOPBAR_HEIGHT;
        int cx1 = (int) canvasRight();
        int cy1 = (int) canvasBottom();
        g.fill(cx0, cy0, cx1, cy1, C_CANVAS);
        drawGrid(g, cx0, cy0, cx1, cy1);

        double zoom = session.zoom;
        double wx0 = worldX(cx0);
        double wy0 = worldY(cy0);
        double wx1 = worldX(cx1);
        double wy1 = worldY(cy1);

        ActionBlock hover = null;
        if (mode == Mode.NONE && inCanvas(mouseX, mouseY) && !menuOpen && !scriptsOpen) {
            BlockLayout.Box hb = layout.hit(worldX(mouseX), worldY(mouseY));
            if (hb != null) hover = hb.block;
        }

        g.enableScissor(cx0, cy0, cx1, cy1);
        g.pose().pushMatrix();
        g.pose().translate((float) (SIDEBAR_WIDTH + session.cameraX * zoom), (float) (TOPBAR_HEIGHT + session.cameraY * zoom));
        g.pose().scale((float) zoom, (float) zoom);

        java.util.Set<String> selected = session.selectedIds();
        for (BlockLayout.Box box : layout.drawOrder()) {
            if (box.x > wx1 || box.x + box.w < wx0 || box.y - BlockLayout.HAT_BUMP > wy1 || box.y + box.h < wy0) continue;
            drawBlock(g, box, selected.contains(box.block.id()), box.block == hover, false);
        }

        if (mode == Mode.DRAG_GROUP && dragStack != null) {
            if (snap != null) {
                int sx = (int) Math.round(snap.x());
                int sy = (int) Math.round(snap.y());
                g.fill(sx, sy, sx + (int) dragWidth, sy + (int) dragHeight, 0x30FFFFFF);
                g.renderOutline(sx, sy, (int) dragWidth, (int) dragHeight, 0x90FFFFFF);
            }
            dragLayout.layoutPreview(dragStack);
            for (BlockLayout.Box box : dragLayout.drawOrder()) {
                g.fill((int) box.x + 3, (int) box.y + 4, (int) (box.x + box.w) + 3,
                        (int) (box.y + (box.isContainer() ? box.h : box.headerH())) + 4, 0x55000000);
            }
            for (BlockLayout.Box box : dragLayout.drawOrder()) drawBlock(g, box, false, false, false);
        }
        g.pose().popMatrix();

        if (mode == Mode.BAND) {
            int x0 = (int) Math.min(bandX0, bandX1);
            int y0 = (int) Math.min(bandY0, bandY1);
            int x1 = (int) Math.max(bandX0, bandX1);
            int y1 = (int) Math.max(bandY0, bandY1);
            g.fill(x0, y0, x1, y1, 0x224C9AFF);
            g.renderOutline(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0), 0xAA4C9AFF);
        }
        g.disableScissor();

        if (doc().stacks().isEmpty() && mode != Mode.DRAG_GROUP) {
            g.drawCenteredString(font, tr("editor.action_scheduler.empty_hint"), (cx0 + cx1) / 2, (cy0 + cy1) / 2, C_MUTED);
        }
    }

    private void drawGrid(GuiGraphics g, int x0, int y0, int x1, int y1) {
        double spacing = 24 * session.zoom;
        while (spacing < 14) spacing *= 2;
        double ox = mod(session.cameraX * session.zoom, spacing);
        double oy = mod(session.cameraY * session.zoom, spacing);
        for (double x = x0 + ox; x < x1; x += spacing) {
            int ix = (int) x;
            for (double y = y0 + oy; y < y1; y += spacing) {
                int iy = (int) y;
                g.fill(ix, iy, ix + 1, iy + 1, C_GRID);
            }
        }
    }

    private static double mod(double a, double m) {
        double r = a % m;
        return r < 0 ? r + m : r;
    }

    /** Draws one block in world coordinates (the canvas transform is active). */
    private void drawBlock(GuiGraphics g, BlockLayout.Box box, boolean selected, boolean hovered, boolean ghost) {
        if (box.isBoolean()) {
            drawBooleanBlock(g, box, selected, hovered);
            return;
        }
        BlockKind kind = box.block.kind();
        int x = (int) Math.round(box.x);
        int y = (int) Math.round(box.y);
        int w = (int) Math.round(box.w);
        int hh = BlockLayout.HEADER_H;
        int total = (int) Math.round(box.h);
        int color = kind.color();
        if (ghost) color = (color & 0x00FFFFFF) | 0x80000000;
        int dark = shade(color, 0.70f);
        int light = shade(color, 1.22f);

        if (kind.isHat()) {
            fillRounded(g, x, y - BlockLayout.HAT_BUMP, x + Math.min(w, 74), y + 3, color);
            g.fill(x + 3, y - BlockLayout.HAT_BUMP + 1, x + Math.min(w, 74) - 3, y - BlockLayout.HAT_BUMP + 2, light);
        }
        if (box.isContainer()) {
            int footerY = y + total - BlockLayout.FOOTER_H;
            fillRounded(g, x, y, x + w, y + hh, color);
            g.fill(x, y + hh - 1, x + BlockLayout.INDENT, footerY + 1, color);
            if (box.hasElse()) {
                int barY = (int) Math.round(box.elseBarY());
                fillRounded(g, x, barY, x + w, barY + BlockLayout.ELSE_H, color);
                g.drawString(font, tr("block.action_scheduler.if_else.else"), x + BlockLayout.PAD_X, barY + 5, 0xFFFFFFFF, false);
                g.fill(x + BlockLayout.INDENT + 12, barY + BlockLayout.ELSE_H, x + BlockLayout.INDENT + 26,
                        barY + BlockLayout.ELSE_H + 2, color);
            }
            fillRounded(g, x, footerY, x + w, y + total, color);
            g.fill(x + 1, y + total - 1, x + w - 1, y + total, dark);
            g.fill(x + BlockLayout.INDENT + 12, y + hh, x + BlockLayout.INDENT + 26, y + hh + 2, color);
        } else {
            fillRounded(g, x, y, x + w, y + hh, color);
            g.fill(x + 1, y + hh - 1, x + w - 1, y + hh, dark);
        }
        g.fill(x + 2, y + 1, x + w - 2, y + 2, light);
        if (!kind.isHat()) g.fill(x + 12, y, x + 26, y + 2, dark);
        if (!kind.isCap()) g.fill(x + 12, y + total, x + 26, y + total + 2, color);
        if (hovered) g.fill(x, y, x + w, y + hh, 0x1AFFFFFF);

        drawSegments(g, box, y, hh, dark);
        if (selected) {
            int top = kind.isHat() ? y - BlockLayout.HAT_BUMP : y;
            g.renderOutline(x - 2, top - 2, w + 4, total + (y - top) + 4, C_SELECT);
        }
    }

    /** Hexagonal condition block; conditions plugged into it are drawn afterwards on top. */
    private void drawBooleanBlock(GuiGraphics g, BlockLayout.Box box, boolean selected, boolean hovered) {
        int x = (int) Math.round(box.x);
        int y = (int) Math.round(box.y);
        int w = (int) Math.round(box.w);
        int h = (int) Math.round(box.h);
        int color = box.block.kind().color();
        if (box.depth > 0 && box.stack != null && !box.topLevel) color = shade(color, box.depth % 2 == 0 ? 1.0f : 1.12f);
        if (selected) fillHex(g, x - 2, y - 2, w + 4, h + 4, C_SELECT);
        fillHex(g, x, y, w, h, shade(color, 0.70f));
        fillHex(g, x + 1, y, w - 2, h - 1, hovered ? shade(color, 1.1f) : color);
        drawSegments(g, box, y, h, shade(color, 0.70f));
    }

    /** Hexagon (pointed left and right ends). */
    private static void fillHex(GuiGraphics g, int x, int y, int w, int h, int color) {
        int half = Math.max(1, h / 2);
        int tip = Math.min(BlockLayout.BOOL_PAD - 2, w / 3);
        for (int row = 0; row < h; row++) {
            int d = Math.abs(row - half + (row >= half ? 1 : 0));
            int inset = (int) Math.round((double) d * tip / half);
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    /** Label text, value pills and empty condition slots of a block's header row. */
    private void drawSegments(GuiGraphics g, BlockLayout.Box box, int y, int hh, int dark) {
        int ty = y + (hh - 8) / 2;
        for (int i = 0; i < box.segments.size(); i++) {
            BlockLabels.Segment s = box.segments.get(i);
            int cx = (int) Math.round(box.segmentX(i));
            int sw = (int) Math.round(box.segmentWidths[i]);
            if (s.isValue() && box.block.slot(s.param()) != null) {
                if (box.slotBoxes[i] == null) {
                    double[] r = BlockLayout.emptySlotRect(box, i);
                    fillHex(g, (int) Math.round(r[0]), (int) Math.round(r[1]), (int) r[2], (int) r[3], 0x66000000);
                }
                continue;
            }
            int pillTop = box.isBoolean() ? y + 2 : y + 4;
            int pillBottom = box.isBoolean() ? y + hh - 2 : y + hh - 4;
            if (s.isValue()) {
                boolean dropdown = "key".equals(s.param()) || "button".equals(s.param());
                int pillBg = dropdown ? dark : 0xFFF2F5F9;
                int pillText = dropdown ? 0xFFFFFFFF : 0xFF26303D;
                fillRounded(g, cx, pillTop, cx + sw, pillBottom, pillBg);
                g.drawString(font, s.text(), cx + BlockLayout.PILL_PAD, ty, pillText, false);
            } else {
                g.drawString(font, s.text(), cx, ty, 0xFFFFFFFF, false);
            }
        }
    }

    private static void fillRounded(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        if (x1 - x0 < 3 || y1 - y0 < 3) {
            g.fill(x0, y0, x1, y1, color);
            return;
        }
        g.fill(x0 + 1, y0, x1 - 1, y1, color);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    private static int shade(int argb, float f) {
        int a = argb >>> 24;
        int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * f));
        int gg = Math.min(255, (int) (((argb >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((argb & 0xFF) * f));
        return (a << 24) | (r << 16) | (gg << 8) | b;
    }

    // ---- palette ----------------------------------------------------------------------

    private void renderPalette(GuiGraphics g, int mouseX, int mouseY) {
        int top = TOPBAR_HEIGHT;
        int bottom = height - STATUS_HEIGHT;
        g.fill(0, top, SIDEBAR_WIDTH, bottom, C_SIDEBAR);
        g.fill(SIDEBAR_WIDTH - 1, top, SIDEBAR_WIDTH, bottom, C_BORDER);
        g.drawString(font, tr("editor.action_scheduler.palette"), 12, top + 12, C_HEADER, false);
        String modeLabel = tr(session.simplePalette ? "editor.action_scheduler.palette_simple" : "editor.action_scheduler.palette_all");
        int mw = font.width(modeLabel) + 10;
        button(g, SIDEBAR_WIDTH - 10 - mw, top + 7, mw, 16, modeLabel, session.simplePalette ? 0xFF2E6B3A : C_BUTTON, true,
                mouseX, mouseY, () -> session.simplePalette = !session.simplePalette, tr("tooltip.action_scheduler.palette_mode"));
        paletteItems.clear();
        int listTop = top + 28;
        boolean interactive = mode == Mode.NONE && !scriptsOpen && !menuOpen;
        g.enableScissor(0, listTop, SIDEBAR_WIDTH - 1, bottom);
        int y = listTop + 4 - (int) paletteScroll;
        int startY = y;
        for (BlockCategory category : BlockCategory.values()) {
            List<BlockKind> basic = new ArrayList<>();
            List<BlockKind> advanced = new ArrayList<>();
            for (BlockKind kind : BlockKind.values()) {
                if (kind.category() != category) continue;
                (kind.isAdvanced() ? advanced : basic).add(kind);
            }
            if (session.simplePalette && basic.isEmpty()) continue;
            boolean open = !session.collapsedFolders.contains(category);
            int headerY = y;
            boolean headerHover = interactive && mouseX >= 6 && mouseX < SIDEBAR_WIDTH - 8 && mouseY >= headerY - 2
                    && mouseY < headerY + 12 && mouseY >= listTop && mouseY < bottom;
            if (headerHover) g.fill(6, headerY - 2, SIDEBAR_WIDTH - 8, headerY + 12, 0x22FFFFFF);
            g.drawString(font, open ? "\u25BE" : "\u25B8", 8, headerY + 1, C_CATEGORY, false);
            g.fill(17, headerY + 2, 23, headerY + 8, category.color());
            int count = basic.size() + (session.simplePalette ? 0 : advanced.size());
            g.drawString(font, tr(category.translationKey()).toUpperCase(Locale.ROOT) + "  " + count, 27, headerY + 1, C_CATEGORY, false);
            if (headerY + 12 > listTop && headerY < bottom) {
                hotspots.add(new Hotspot(6, Math.max(listTop, headerY - 2), SIDEBAR_WIDTH - 8, Math.min(bottom, headerY + 12), () -> {
                    if (!session.collapsedFolders.remove(category)) session.collapsedFolders.add(category);
                }, null));
            }
            y += 15;
            if (!open) {
                y += 2;
                continue;
            }
            y = paletteEntries(g, basic, y, 10, listTop, mouseX, mouseY, interactive);
            if (!session.simplePalette && !advanced.isEmpty()) {
                boolean advOpen = session.openAdvanced.contains(category);
                int sy = y;
                boolean subHover = interactive && mouseX >= 10 && mouseX < SIDEBAR_WIDTH - 8 && mouseY >= sy - 1
                        && mouseY < sy + 11 && mouseY >= listTop && mouseY < bottom;
                if (subHover) g.fill(10, sy - 1, SIDEBAR_WIDTH - 8, sy + 11, 0x22FFFFFF);
                g.drawString(font, (advOpen ? "\u25BE " : "\u25B8 ") + tr("editor.action_scheduler.palette_advanced")
                        + " (" + advanced.size() + ")", 14, sy + 1, C_MUTED, false);
                if (sy + 11 > listTop && sy < bottom) {
                    hotspots.add(new Hotspot(10, Math.max(listTop, sy - 1), SIDEBAR_WIDTH - 8, Math.min(bottom, sy + 11), () -> {
                        if (!session.openAdvanced.remove(category)) session.openAdvanced.add(category);
                    }, null));
                }
                y += 14;
                if (advOpen) y = paletteEntries(g, advanced, y, 18, listTop, mouseX, mouseY, interactive);
            }
            y += 6;
        }
        g.disableScissor();
        paletteContentH = y - startY;
        double max = Math.max(0, paletteContentH - (bottom - listTop) + 8);
        if (paletteScroll > max) paletteScroll = max;
        if (max > 0) {
            int trackH = bottom - listTop;
            int thumbH = Math.max(20, (int) (trackH * (trackH / (paletteContentH + 8))));
            int thumbY = listTop + (int) ((trackH - thumbH) * (paletteScroll / max));
            g.fill(SIDEBAR_WIDTH - 5, thumbY, SIDEBAR_WIDTH - 2, thumbY + thumbH, 0x60FFFFFF);
        }
    }

    /** Draws a list of palette blocks starting at {@code y}; returns the y below them. */
    private int paletteEntries(GuiGraphics g, List<BlockKind> kinds, int y, int indent, int listTop,
                               int mouseX, int mouseY, boolean interactive) {
        for (BlockKind kind : kinds) {
            int x0 = indent;
            int x1 = SIDEBAR_WIDTH - 12;
            int y0 = y + (kind.isHat() ? 6 : 0);
            int y1 = y0 + PALETTE_ENTRY_H;
            boolean hover = mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1 && mouseY >= listTop && interactive;
            int color = hover ? shade(kind.color(), 1.15f) : kind.color();
            if (kind.isBoolean()) {
                fillHex(g, x0, y0, x1 - x0, y1 - y0, color);
            } else {
                if (kind.isHat()) fillRounded(g, x0, y0 - 6, x0 + 60, y0 + 2, color);
                fillRounded(g, x0, y0, x1, y1, color);
                g.fill(x0 + 1, y1 - 1, x1 - 1, y1, shade(color, 0.7f));
                if (!kind.isHat()) g.fill(x0 + 10, y0, x0 + 22, y0 + 2, shade(color, 0.7f));
            }
            String label = labels.plainText(ActionBlock.of(kind));
            label = font.plainSubstrByWidth(label, x1 - x0 - 12);
            g.drawString(font, label, x0 + 7, y0 + 7, 0xFFFFFFFF, false);
            paletteItems.add(new PaletteItem(x0, y0, x1, y1, kind));
            y = y1 + 5;
        }
        return y;
    }

    private PaletteItem paletteAt(double x, double y) {
        if (y < TOPBAR_HEIGHT + 28 || y >= height - STATUS_HEIGHT) return null;
        for (PaletteItem p : paletteItems) {
            if (x >= p.x0 && x < p.x1 && y >= p.y0 && y < p.y1) return p;
        }
        return null;
    }

    // ---- top bar ----------------------------------------------------------------------

    private void renderTopBar(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, width, TOPBAR_HEIGHT, C_TOPBAR);
        g.fill(0, TOPBAR_HEIGHT - 1, width, TOPBAR_HEIGHT, C_BORDER);
        g.drawString(font, "ACTION SCHEDULER", 12, 13, C_TEXT, false);

        boolean running = ActionSchedulerClient.runner().isActive();
        ActionRecorder recorder = ActionSchedulerClient.recorder();
        boolean recording = recorder.isActive();

        int x = width - 10;
        String runLabel = running ? "\u25a0 " + tr("editor.action_scheduler.stop") : "\u25b6 " + tr("editor.action_scheduler.run");
        x -= buttonWidth(runLabel);
        button(g, x, 7, buttonWidth(runLabel), 20, runLabel, running ? C_RED : C_GREEN, !recording, mouseX, mouseY,
                this::runOrStop, tr("tooltip.action_scheduler.run", keyName(ActionSchedulerClient.runKey(), "F7")));
        String recLabel = recording ? "\u25a0 " + tr("editor.action_scheduler.stop_rec") : "\u25cf " + tr("editor.action_scheduler.record");
        x -= buttonWidth(recLabel) + 6;
        button(g, x, 7, buttonWidth(recLabel), 20, recLabel, recording ? C_RED : 0xFF8A2D36, !running, mouseX, mouseY,
                this::recordToggle, tr("tooltip.action_scheduler.record", keyName(ActionSchedulerClient.recordKey(), "F8")));
        x -= 12;
        String redo = "\u21b7";
        x -= buttonWidth(redo);
        button(g, x, 7, buttonWidth(redo), 20, redo, C_BUTTON, session.canRedo(), mouseX, mouseY, this::redo,
                tr("tooltip.action_scheduler.redo"));
        String undo = "\u21b6";
        x -= buttonWidth(undo) + 4;
        button(g, x, 7, buttonWidth(undo), 20, undo, C_BUTTON, session.canUndo(), mouseX, mouseY, this::undo,
                tr("tooltip.action_scheduler.undo"));
        x -= 12;
        String save = tr("editor.action_scheduler.save");
        x -= buttonWidth(save);
        button(g, x, 7, buttonWidth(save), 20, save, C_ACCENT, true, mouseX, mouseY, this::saveScript,
                tr("tooltip.action_scheduler.save"));
        String scripts = tr("editor.action_scheduler.scripts");
        x -= buttonWidth(scripts) + 4;
        button(g, x, 7, buttonWidth(scripts), 20, scripts, C_BUTTON, true, mouseX, mouseY, this::toggleScripts,
                tr("tooltip.action_scheduler.scripts"));

        String name = doc().name() + (session.isDirty() ? " \u2022" : "");
        int nameX = SIDEBAR_WIDTH + 14;
        int maxNameW = x - nameX - 12;
        if (maxNameW > 20) g.drawString(font, font.plainSubstrByWidth(name, maxNameW), nameX, 13, C_TEXT2, false);
    }

    private static String keyName(net.minecraft.client.KeyMapping mapping, String fallback) {
        return mapping == null ? fallback : mapping.getTranslatedKeyMessage().getString();
    }

    private int buttonWidth(String text) {
        return font.width(text) + 14;
    }

    /** Immediate-mode button. Returns true when hovered. */
    private boolean button(GuiGraphics g, int x, int y, int w, int h, String text, int bg, boolean enabled,
                           int mouseX, int mouseY, Runnable action, String tooltip) {
        boolean hover = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && !blockedByOverlay(x, y);
        int color = !enabled ? shade(bg, 0.55f) : hover ? shade(bg, 1.2f) : bg;
        fillRounded(g, x, y, x + w, y + h, color);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, enabled ? C_TEXT : 0xFF6E7A8A);
        if (enabled) hotspots.add(new Hotspot(x, y, x + w, y + h, action, null));
        // tooltips are drawn after the editor, outside its scale: give them real GUI coordinates
        if (hover && tooltip != null) {
            g.setTooltipForNextFrame(font, Component.literal(tooltip), (int) Math.round(mouseX * uiScale),
                    (int) Math.round(mouseY * uiScale));
        }
        return hover;
    }

    /** True if a modal overlay that is drawn later covers this point. */
    private boolean blockedByOverlay(int x, int y) {
        return false;
    }

    // ---- status bar -------------------------------------------------------------------

    private void renderStatusBar(GuiGraphics g) {
        int y = height - STATUS_HEIGHT;
        g.fill(0, y, width, height, C_TOPBAR);
        g.fill(0, y, width, y + 1, C_BORDER);
        String left;
        int color;
        if (statusTicks > 0) {
            left = status;
            int alpha = Math.min(255, statusTicks * 12);
            color = (alpha << 24) | (statusColor & 0x00FFFFFF);
        } else if (captureTarget != null) {
            left = tr("editor.action_scheduler.capture_hint");
            color = C_SELECT;
        } else {
            left = tr("editor.action_scheduler.hint");
            color = C_HINT;
        }
        String right = Math.round(session.zoom * 100) + "%  \u2022  " + tr("editor.action_scheduler.block_count", doc().blockCount());
        int rw = font.width(right);
        g.drawString(font, font.plainSubstrByWidth(left, width - rw - 36), 12, y + 9, color, false);
        g.drawString(font, right, width - rw - 12, y + 9, C_MUTED, false);
    }

    // ---- inspector --------------------------------------------------------------------

    private int inspX;
    private int inspW;
    private int rowY;

    private void renderInspector(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = (int) canvasRight();
        int top = TOPBAR_HEIGHT;
        int bottom = height - STATUS_HEIGHT;
        g.fill(x0, top, width, bottom, C_SIDEBAR);
        g.fill(x0, top, x0 + 1, bottom, C_BORDER);
        inspX = x0 + 12;
        inspW = INSPECTOR_WIDTH - 24;
        // scroll area hotspot (registered first so controls win)
        hotspots.add(new Hotspot(x0, top, width, bottom, () -> { }, amount -> {
            inspectorScroll = Math.max(0, Math.min(Math.max(0, inspectorContentH - (bottom - top) + 10),
                    inspectorScroll - amount * 18));
        }));
        g.enableScissor(x0 + 1, top, width, bottom);
        rowY = top + 12 - (int) inspectorScroll;
        int startRow = rowY;
        List<ActionBlock> selection = session.selectedBlocks();
        if (selection.size() == 1) renderBlockInspector(g, selection.get(0), mouseX, mouseY);
        else if (selection.size() > 1) renderMultiInspector(g, selection, mouseX, mouseY);
        else renderScriptInspector(g, mouseX, mouseY);
        inspectorContentH = rowY - startRow + (int) 0;
        g.disableScissor();
        focusFirstField = false;
    }

    private void heading(GuiGraphics g, String text, int color) {
        g.drawString(font, font.plainSubstrByWidth(text, inspW), inspX, rowY, color, false);
        rowY += 14;
    }

    private void smallText(GuiGraphics g, String text, int color) {
        for (var line : font.split(Component.literal(text), inspW)) {
            g.drawString(font, line, inspX, rowY, color, false);
            rowY += 10;
        }
    }

    private void renderBlockInspector(GuiGraphics g, ActionBlock block, int mouseX, int mouseY) {
        BlockKind kind = block.kind();
        g.fill(inspX, rowY, inspX + 4, rowY + 10, kind.color());
        g.drawString(font, font.plainSubstrByWidth(tr(kind.translationKey()), inspW - 10), inspX + 9, rowY + 1, C_TEXT, false);
        rowY += 16;
        smallText(g, tr(kind.translationKey() + ".desc"), C_MUTED);
        rowY += 6;

        if (kind.usesKey()) keyRow(g, block, mouseX, mouseY);
        switch (kind) {
            case WAIT, KEY_HOLD -> numberRow(g, "seconds", block.id() + ":sec", block::number, false, 0.25, 0,
                    ActionBlock.MAX_SECONDS, v -> block.setNumber(v), mouseX, mouseY);
            case CAMERA_TURN -> {
                numberRow(g, "yaw", block.id() + ":yaw", block::number, false, 5, -36000, 36000, block::setNumber, mouseX, mouseY);
                numberRow(g, "pitch", block.id() + ":pitch", block::number2, false, 5, -180, 180, block::setNumber2, mouseX, mouseY);
                numberRow(g, "duration", block.id() + ":dur", block::duration, false, 0.1, 0, ActionBlock.MAX_SECONDS,
                        block::setDuration, mouseX, mouseY);
            }
            case CAMERA_LOOK -> {
                numberRow(g, "yaw", block.id() + ":yaw", block::number, false, 5, -180, 180, block::setNumber, mouseX, mouseY);
                numberRow(g, "pitch", block.id() + ":pitch", block::number2, false, 5, -90, 90, block::setNumber2, mouseX, mouseY);
                if (button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.use_current_view"), C_BUTTON, minecraft.player != null,
                        mouseX, mouseY, () -> {
                            if (minecraft.player == null) return;
                            session.beginChange();
                            block.setNumber(Math.round(net.minecraft.util.Mth.wrapDegrees(minecraft.player.getYRot()) * 10) / 10.0);
                            block.setNumber2(Math.round(minecraft.player.getXRot() * 10) / 10.0);
                            invalidate();
                        }, null)) { }
                rowY += 24;
            }
            case MOUSE_CLICK -> cycleRow(g, tr("field.action_scheduler.button"), buttonDisplay(block.value()), mouseX, mouseY, () -> {
                session.beginChange();
                String v = KeyNames.normalizeMouseButton(block.value());
                block.setValue(switch (v) { case "LEFT" -> "RIGHT"; case "RIGHT" -> "MIDDLE"; default -> "LEFT"; });
                invalidate();
            });
            case WHEN_PLAYER_NEAR -> numberRow(g, "radius", block.id() + ":n", block::number, false, 1, 1, 256,
                    block::setNumber, mouseX, mouseY);
            case WHEN_HEALTH_BELOW -> numberRow(g, "health", block.id() + ":n", block::number, false, 1, 1, 20,
                    block::setNumber, mouseX, mouseY);
            case CAMERA_LOOK_AT -> {
                numberRow(g, "x", block.id() + ":x", block::number, false, 1, -30_000_000, 30_000_000, block::setNumber, mouseX, mouseY);
                numberRow(g, "y", block.id() + ":y", block::number2, false, 1, -2048, 2048, block::setNumber2, mouseX, mouseY);
                numberRow(g, "z", block.id() + ":z", block::number3, false, 1, -30_000_000, 30_000_000, block::setNumber3, mouseX, mouseY);
                numberRow(g, "duration", block.id() + ":dur", block::duration, false, 0.1, 0, ActionBlock.MAX_SECONDS,
                        block::setDuration, mouseX, mouseY);
                boolean aiming = minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr
                        && bhr.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
                button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.use_target_block"), C_BUTTON, aiming,
                        mouseX, mouseY, () -> {
                            if (!(minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)) return;
                            net.minecraft.core.BlockPos pos = hit.getBlockPos();
                            session.beginChange();
                            block.setNumber(pos.getX() + 0.5);
                            block.setNumber2(pos.getY() + 0.5);
                            block.setNumber3(pos.getZ() + 0.5);
                            invalidate();
                        }, tr("tooltip.action_scheduler.use_target_block"));
                rowY += 24;
            }
            case IF, IF_ELSE, WAIT_UNTIL, REPEAT_UNTIL, AND, OR, NOT -> {
                if (block.slotA().isEmpty() || (kind.slotCount() > 1 && block.slotB().isEmpty())) {
                    smallText(g, tr("editor.action_scheduler.slot_hint"), C_TEXT2);
                    rowY += 6;
                }
            }
            case WHEN_CHAT -> {
                textRow(g, tr("field.action_scheduler.chat_filter"), block.id() + ":chat", block.value(), mouseX, mouseY, v -> {
                    if (v.strip().equals(block.value())) return;
                    session.beginChange();
                    block.setValue(v.strip());
                });
                boolean priv = block.number() >= 0.5;
                cycleRow(g, tr("field.action_scheduler.chat_source"),
                        tr(priv ? "chat_source.action_scheduler.private" : "chat_source.action_scheduler.all"), mouseX, mouseY, () -> {
                            session.beginChange();
                            block.setNumber(priv ? 0 : 1);
                            invalidate();
                        });
            }
            case SEND_CHAT -> {
                textRow(g, tr("field.action_scheduler.text"), block.id() + ":send", block.value(), mouseX, mouseY, v -> {
                    if (v.equals(block.value())) return;
                    session.beginChange();
                    block.setValue(v);
                });
                smallText(g, tr("editor.action_scheduler.chat_rate_hint"), C_MUTED);
                rowY += 6;
            }
            case GO_TO -> {
                numberRow(g, "x", block.id() + ":x", block::number, false, 0.5, -30_000_000, 30_000_000, block::setNumber, mouseX, mouseY);
                numberRow(g, "y", block.id() + ":y", block::number2, false, 1, -2048, 2048, block::setNumber2, mouseX, mouseY);
                numberRow(g, "z", block.id() + ":z", block::number3, false, 0.5, -30_000_000, 30_000_000, block::setNumber3, mouseX, mouseY);
                numberRow(g, "timeout", block.id() + ":dur", block::duration, false, 1, 1, ActionBlock.MAX_SECONDS,
                        block::setDuration, mouseX, mouseY);
                button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.use_my_position"), C_BUTTON, minecraft.player != null,
                        mouseX, mouseY, () -> {
                            if (minecraft.player == null) return;
                            session.beginChange();
                            block.setNumber(Math.round(minecraft.player.getX() * 100) / 100.0);
                            block.setNumber2(Math.round(minecraft.player.getY() * 100) / 100.0);
                            block.setNumber3(Math.round(minecraft.player.getZ() * 100) / 100.0);
                            invalidate();
                        }, null);
                rowY += 24;
            }
            case COND_HEALTH_BELOW, COND_FOOD_BELOW, COND_HOLDING, COND_HAS_ITEM, COND_LOOKING_AT, COND_PLAYER_NEAR,
                 COND_CHANCE, COND_FREE_SLOTS_BELOW -> conditionRows(g, block, mouseX, mouseY);
            case EQUIP_OFFHAND -> {
                pickerRow(g, tr("field.action_scheduler.item"), block, ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
                numberRow(g, "reaction_from", block.id() + ":n", block::number, false, 0.05, ActionBlock.MIN_REACTION_SECONDS,
                        ActionBlock.MAX_SECONDS, block::setNumber, mouseX, mouseY);
                numberRow(g, "reaction_to", block.id() + ":n2", block::number2, false, 0.05, ActionBlock.MIN_REACTION_SECONDS,
                        ActionBlock.MAX_SECONDS, block::setNumber2, mouseX, mouseY);
                smallText(g, tr("editor.action_scheduler.reaction_hint"), C_MUTED);
                rowY += 6;
            }
            case COND_OFFHAND -> pickerRow(g, tr("field.action_scheduler.item"), block, ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
            case COND_MOB_NEAR -> {
                pickerRow(g, tr("field.action_scheduler.mob"), block, ItemPickerScreen.Mode.MOB, mouseX, mouseY);
                numberRow(g, "radius", block.id() + ":n", block::number, false, 1, 1, 32, block::setNumber, mouseX, mouseY);
            }
            case OPEN_CONTAINER -> {
                numberRow(g, "reach", block.id() + ":n", block::number, false, 0.5, 1, 5, block::setNumber, mouseX, mouseY);
                smallText(g, tr("editor.action_scheduler.open_container_hint"), C_MUTED);
                rowY += 6;
            }
            case DEPOSIT_ITEMS -> {
                pickerRow(g, tr("field.action_scheduler.item_filter"), block, ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
                toggleRow(g, tr("field.action_scheduler.keep_hotbar"), block.number2() >= 0.5, mouseX, mouseY, () -> {
                    session.beginChange();
                    block.setNumber2(block.number2() >= 0.5 ? 0 : 1);
                    invalidate();
                });
            }
            case WITHDRAW_ITEMS -> {
                pickerRow(g, tr("field.action_scheduler.item_filter"), block, ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
                numberRow(g, "stacks", block.id() + ":n", block::number, true, 1, 0, 54, block::setNumber, mouseX, mouseY);
            }
            case LOOK_AT_NEAREST -> {
                pickerRow(g, tr("field.action_scheduler.target"), block, ItemPickerScreen.Mode.MOB, mouseX, mouseY);
                button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.target_chest"), C_BUTTON, true, mouseX, mouseY, () -> {
                    session.beginChange();
                    block.setValue("chest");
                    invalidate();
                }, null);
                rowY += 24;
                numberRow(g, "radius", block.id() + ":n", block::number, false, 1, 1, 32, block::setNumber, mouseX, mouseY);
                numberRow(g, "follow", block.id() + ":dur", block::duration, false, 0.5, 0, ActionBlock.MAX_SECONDS,
                        block::setDuration, mouseX, mouseY);
            }
            case ATTACK_NEAREST -> {
                pickerRow(g, tr("field.action_scheduler.mob"), block, ItemPickerScreen.Mode.MOB, mouseX, mouseY);
                numberRow(g, "reach", block.id() + ":n", block::number, false, 0.5, 1, 3, block::setNumber, mouseX, mouseY);
                smallText(g, tr("editor.action_scheduler.fair_play_hint"), C_MUTED);
                rowY += 6;
            }
            case WAIT_RANDOM -> {
                numberRow(g, "from", block.id() + ":n", block::number, false, 0.1, 0, ActionBlock.MAX_SECONDS, block::setNumber, mouseX, mouseY);
                numberRow(g, "to", block.id() + ":n2", block::number2, false, 0.1, 0, ActionBlock.MAX_SECONDS, block::setNumber2, mouseX, mouseY);
            }
            case SELECT_SLOT -> numberRow(g, "slot", block.id() + ":n", block::number, false, 1, 1, 9, block::setNumber, mouseX, mouseY);
            case TAKE_ITEM -> {
                pickerRow(g, tr("field.action_scheduler.item"), block, ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
                numberRow(g, "slot", block.id() + ":n", block::number, false, 1, 1, 9, block::setNumber, mouseX, mouseY);
                boolean holding = minecraft.player != null && !minecraft.player.getMainHandItem().isEmpty();
                button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.use_held_item"), C_BUTTON, holding,
                        mouseX, mouseY, () -> {
                            if (minecraft.player == null || minecraft.player.getMainHandItem().isEmpty()) return;
                            session.beginChange();
                            block.setValue(net.minecraft.core.registries.BuiltInRegistries.ITEM
                                    .getKey(minecraft.player.getMainHandItem().getItem()).getPath());
                            invalidate();
                        }, tr("tooltip.action_scheduler.use_held_item"));
                rowY += 24;
            }
            case SAY -> {
                textRow(g, tr("field.action_scheduler.text"), block.id() + ":text", block.value(), mouseX, mouseY, v -> {
                    if (v.equals(block.value())) return;
                    session.beginChange();
                    block.setValue(v);
                });
                numberRow(g, "seconds", block.id() + ":n", block::number, false, 0.5, 0, ActionBlock.MAX_SECONDS, block::setNumber, mouseX, mouseY);
            }
            case BROADCAST, WHEN_RECEIVE -> textRow(g, tr("field.action_scheduler.message"), block.id() + ":msg", block.value(),
                    mouseX, mouseY, v -> {
                        if (v.strip().equals(block.value())) return;
                        session.beginChange();
                        block.setValue(v.strip());
                    });
            case REPEAT -> numberRow(g, "times", block.id() + ":times", block::repeatCount, true, 1, 1,
                    ActionBlock.MAX_REPEAT, v -> block.setRepeatCount((int) v), mouseX, mouseY);
            default -> { }
        }

        rowY += 4;
        int half = (inspW - 6) / 2;
        button(g, inspX, rowY, half, 18, tr("editor.action_scheduler.duplicate"), C_BUTTON, true, mouseX, mouseY,
                this::duplicateSelection, "Ctrl+D");
        button(g, inspX + half + 6, rowY, half, 18, tr("editor.action_scheduler.delete"), 0xFF6B2A31, true, mouseX, mouseY,
                this::deleteSelection, "Delete");
        rowY += 24;
        BlockStack stack = StackOps.stackOf(doc(), block);
        if (stack != null) {
            button(g, inspX, rowY, inspW, 18, "\u25b6 " + tr("editor.action_scheduler.run_part"), 0xFF246B3E,
                    !ActionSchedulerClient.recorder().isActive(), mouseX, mouseY, () -> runPart(stack), null);
            rowY += 24;
        }
    }

    private void renderMultiInspector(GuiGraphics g, List<ActionBlock> selection, int mouseX, int mouseY) {
        heading(g, tr("editor.action_scheduler.selected_n", selection.size()), C_TEXT);
        rowY += 4;
        button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.copy"), C_BUTTON, true, mouseX, mouseY, this::copySelection, "Ctrl+C");
        rowY += 22;
        button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.duplicate"), C_BUTTON, true, mouseX, mouseY, this::duplicateSelection, "Ctrl+D");
        rowY += 22;
        button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.delete"), 0xFF6B2A31, true, mouseX, mouseY, this::deleteSelection, "Delete");
        rowY += 26;
    }

    private void renderScriptInspector(GuiGraphics g, int mouseX, int mouseY) {
        ScriptDocument d = doc();
        ScriptSettings s = d.settings();
        heading(g, tr("editor.action_scheduler.script"), C_HEADER);
        textRow(g, tr("field.action_scheduler.name"), "script:name", d.name(), mouseX, mouseY, value -> {
            if (value.isBlank() || value.strip().equals(d.name())) return;
            session.beginChange();
            d.setName(value);
        });
        rowY += 4;
        heading(g, tr("editor.action_scheduler.playback"), C_HEADER);
        cycleRow(g, tr("field.action_scheduler.repeat_mode"), tr("repeat_mode.action_scheduler." + s.repeatMode().id()),
                mouseX, mouseY, () -> {
                    session.beginChange();
                    s.setRepeatMode(s.repeatMode().next());
                });
        numberRow(g, "repeat_times", "script:times", s::repeatCount, true, 1, 0, ScriptSettings.MAX_REPEATS,
                v -> s.setRepeatCount((int) v), mouseX, mouseY);
        cycleRow(g, tr("field.action_scheduler.camera_mode"), tr("camera_mode.action_scheduler." + s.cameraMode().id()),
                mouseX, mouseY, () -> {
                    session.beginChange();
                    s.setCameraMode(s.cameraMode().next());
                });
        rowY += 4;
        heading(g, tr("editor.action_scheduler.recording"), C_HEADER);
        toggleRow(g, tr("field.action_scheduler.record_keys"), s.recordKeys(), mouseX, mouseY, () -> {
            session.beginChange();
            s.setRecordKeys(!s.recordKeys());
        });
        toggleRow(g, tr("field.action_scheduler.record_mouse"), s.recordMouse(), mouseX, mouseY, () -> {
            session.beginChange();
            s.setRecordMouse(!s.recordMouse());
        });
        toggleRow(g, tr("field.action_scheduler.record_camera"), s.recordCamera(), mouseX, mouseY, () -> {
            session.beginChange();
            s.setRecordCamera(!s.recordCamera());
        });
        toggleRow(g, tr("field.action_scheduler.record_position"), s.recordPosition(), mouseX, mouseY, () -> {
            session.beginChange();
            s.setRecordPosition(!s.recordPosition());
        });
        rowY += 6;
        int parts = 0;
        for (BlockStack st : d.stacks()) if (st.startsWithHat()) parts++;
        smallText(g, tr("editor.action_scheduler.stats", parts, d.blockCount()), C_MUTED);
        rowY += 8;
        heading(g, tr("editor.action_scheduler.shortcuts"), C_HEADER);
        smallText(g, tr("editor.action_scheduler.shortcuts_text"), C_MUTED);
        rowY += 6;
    }

    private void fieldLabel(GuiGraphics g, String label) {
        g.drawString(font, font.plainSubstrByWidth(label, inspW - 78), inspX, rowY + 5, C_TEXT2, false);
    }

    private void numberRow(GuiGraphics g, String fieldKey, String id, java.util.function.DoubleSupplier current,
                           boolean integer, double step, double min, double max, DoubleConsumer apply, int mouseX, int mouseY) {
        double value = current.getAsDouble();
        String label = tr("field.action_scheduler." + fieldKey);
        fieldLabel(g, label);
        int bx = inspX + inspW - 72;
        int by = rowY;
        boolean focused = focusedField != null && focusedField.id.equals(id);
        String shown;
        if (focused) shown = focusedField.text + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "");
        else if (integer && min == 0 && value == 0 && fieldKey.equals("repeat_times")) shown = "\u221e";
        else shown = integer ? Long.toString(Math.round(value)) : BlockLabels.number(value);
        boolean hover = mouseX >= bx && mouseX < bx + 72 && mouseY >= by && mouseY < by + 18;
        g.fill(bx, by, bx + 72, by + 18, focused ? C_FIELD_FOCUS : C_FIELD);
        g.renderOutline(bx, by, 72, 18, focused ? C_ACCENT : hover ? 0xFF4A5A70 : C_BORDER);
        g.drawString(font, font.plainSubstrByWidth(shown, 64), bx + 5, by + 5, C_TEXT, false);
        Runnable focus = () -> focusNumberField(id, current.getAsDouble(), integer, min, max, apply);
        hotspots.add(new Hotspot(bx, by, bx + 72, by + 18, focus, amount -> {
            double mult = InputConstants.isKeyDown(minecraft.getWindow(), InputConstants.KEY_LSHIFT) ? 10 : 1;
            double now = current.getAsDouble();
            double next = clamp(now + Math.signum(amount) * step * mult, min, max);
            if (integer) next = Math.round(next);
            if (next != now) {
                boolean coalesce = id.equals(lastScrollField) && System.currentTimeMillis() - lastScrollTime < 1200;
                if (!coalesce) session.beginChange();
                apply.accept(next);
                lastScrollField = id;
                lastScrollTime = System.currentTimeMillis();
                invalidate();
            }
        }));
        if (focusFirstField) {
            focusFirstField = false;
            focus.run();
        }
        rowY += 22;
    }

    private void focusNumberField(String id, double value, boolean integer, double min, double max, DoubleConsumer apply) {
        String text = integer ? Long.toString(Math.round(value)) : BlockLabels.number(value);
        focusedField = new TextField(id, text, true, 12, raw -> {
            double v = TextField.parseNumber(raw);
            if (Double.isNaN(v)) {
                setStatusKey("message.action_scheduler.not_a_number", C_RED);
                return;
            }
            v = clamp(v, min, max);
            if (integer) v = Math.round(v);
            if (v == value) return;
            session.beginChange();
            apply.accept(v);
            invalidate();
        });
    }

    private void textRow(GuiGraphics g, String label, String id, String value, int mouseX, int mouseY,
                         java.util.function.Consumer<String> commit) {
        g.drawString(font, label, inspX, rowY, C_TEXT2, false);
        rowY += 11;
        int by = rowY;
        boolean focused = focusedField != null && focusedField.id.equals(id);
        String shown = focused ? focusedField.text + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "") : value;
        boolean hover = mouseX >= inspX && mouseX < inspX + inspW && mouseY >= by && mouseY < by + 18;
        g.fill(inspX, by, inspX + inspW, by + 18, focused ? C_FIELD_FOCUS : C_FIELD);
        g.renderOutline(inspX, by, inspW, 18, focused ? C_ACCENT : hover ? 0xFF4A5A70 : C_BORDER);
        // show the end of a long text; measure only a bounded tail so huge values cannot freeze the game
        String tail = shown.length() > 512 ? shown.substring(shown.length() - 512) : shown;
        String visible = font.plainSubstrByWidth(tail, inspW - 10, true);
        g.drawString(font, visible, inspX + 5, by + 5, C_TEXT, false);
        hotspots.add(new Hotspot(inspX, by, inspX + inspW, by + 18, () -> {
            focusedField = new TextField(id, value, false, 48, raw -> {
                commit.accept(raw);
                invalidate();
            });
            focusedField.replaceOnType = false;
        }, null));
        rowY += 24;
    }

    private void cycleRow(GuiGraphics g, String label, String value, int mouseX, int mouseY, Runnable onClick) {
        fieldLabel(g, label);
        int bx = inspX + inspW - 96;
        button(g, bx, rowY, 96, 18, font.plainSubstrByWidth(value, 88), C_BUTTON, true, mouseX, mouseY, () -> {
            onClick.run();
            invalidate();
        }, null);
        rowY += 22;
    }

    private void toggleRow(GuiGraphics g, String label, boolean on, int mouseX, int mouseY, Runnable onClick) {
        int bx = inspX;
        int by = rowY;
        g.fill(bx, by + 2, bx + 12, by + 14, on ? C_ACCENT : C_FIELD);
        g.renderOutline(bx, by + 2, 12, 12, on ? C_ACCENT : C_BORDER);
        if (on) g.drawString(font, "\u2714", bx + 2, by + 4, 0xFFFFFFFF, false);
        g.drawString(font, font.plainSubstrByWidth(label, inspW - 20), bx + 18, by + 4, C_TEXT2, false);
        hotspots.add(new Hotspot(bx, by, inspX + inspW, by + 16, onClick, null));
        rowY += 18;
    }

    /** Condition picker plus its parameter (number, item text or key). */
    private void conditionRows(GuiGraphics g, ActionBlock block, int mouseX, int mouseY) {
        com.ispepelitel.actionscheduler.model.Condition c = block.condition();
        if (c == null) return;
        switch (c.param()) {
            case NUMBER -> numberRow(g, c == com.ispepelitel.actionscheduler.model.Condition.PLAYER_NEAR ? "radius"
                            : c == com.ispepelitel.actionscheduler.model.Condition.CHANCE ? "percent" : "threshold",
                    block.id() + ":n", block::number, false, 1, 0, 256, block::setNumber, mouseX, mouseY);
            case TEXT -> {
                boolean isBlock = c == com.ispepelitel.actionscheduler.model.Condition.LOOKING_AT;
                pickerRow(g, tr(isBlock ? "field.action_scheduler.block" : "field.action_scheduler.item"), block,
                        isBlock ? ItemPickerScreen.Mode.BLOCK : ItemPickerScreen.Mode.ITEM, mouseX, mouseY);
            }
            case KEY -> keyRow(g, block, mouseX, mouseY);
            case NONE -> { }
        }
    }

    /**
     * Text field for an item / block / mob (id, part of a name or "#tag") plus a button that opens the
     * list with icons and search, so nobody has to know ids by heart.
     */
    private void pickerRow(GuiGraphics g, String label, ActionBlock block, ItemPickerScreen.Mode pickMode,
                           int mouseX, int mouseY) {
        textRow(g, label, block.id() + ":pick", block.value(), mouseX, mouseY, v -> {
            if (v.strip().equals(block.value())) return;
            session.beginChange();
            block.setValue(v.strip());
        });
        rowY -= 4;
        button(g, inspX, rowY, inspW, 18, tr("editor.action_scheduler.pick_from_list"), C_BUTTON, true, mouseX, mouseY, () -> {
            if (focusedField != null) commitField();
            minecraft.setScreen(new ItemPickerScreen(this, pickMode, block.value(), value -> {
                session.beginChange();
                block.setValue(value);
                invalidate();
            }));
        }, tr("tooltip.action_scheduler.pick_from_list"));
        rowY += 24;
    }

    private void keyRow(GuiGraphics g, ActionBlock block, int mouseX, int mouseY) {
        fieldLabel(g, tr("field.action_scheduler.key"));
        boolean capturing = captureTarget == block;
        String text = capturing ? tr("editor.action_scheduler.press_key") : keyDisplay(block.value());
        int bx = inspX + inspW - 96;
        button(g, bx, rowY, 96, 18, font.plainSubstrByWidth(text, 88), capturing ? 0xFF7A5C12 : C_BUTTON, true, mouseX, mouseY,
                () -> captureTarget = block, tr("tooltip.action_scheduler.key"));
        rowY += 22;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    // ---- scripts panel ----------------------------------------------------------------

    private void toggleScripts() {
        scriptsOpen = !scriptsOpen;
        pendingDelete = null;
        pendingOpen = null;
        pendingNew = false;
        if (scriptsOpen) reloadScriptList();
    }

    private void reloadScriptList() {
        try {
            scriptEntries = ScriptStorage.get().listScripts();
        } catch (IOException | RuntimeException e) {
            scriptEntries = new ArrayList<>();
            setStatus(tr("message.action_scheduler.io_error", e.getMessage()), C_RED);
        }
    }

    private void renderScriptsPanel(GuiGraphics g, int mouseX, int mouseY) {
        // full-screen click catcher closes the panel
        hotspots.add(new Hotspot(0, TOPBAR_HEIGHT, width, height, () -> scriptsOpen = false, null));
        g.fill(0, TOPBAR_HEIGHT, width, height, 0x88000000);
        int w = Math.min(320, width - 40);
        int h = Math.min(340, height - TOPBAR_HEIGHT - 40);
        int x0 = (width - w) / 2;
        int y0 = TOPBAR_HEIGHT + 16;
        hotspots.add(new Hotspot(x0, y0, x0 + w, y0 + h, () -> { }, amount ->
                scriptsScroll = Math.max(0, scriptsScroll - amount * 20)));
        g.fill(x0, y0, x0 + w, y0 + h, C_PANEL);
        g.renderOutline(x0, y0, w, h, C_BORDER);
        g.drawString(font, tr("editor.action_scheduler.scripts_title"), x0 + 12, y0 + 12, C_TEXT, false);
        String newLabel = pendingNew ? tr("editor.action_scheduler.discard_new") : "+ " + tr("editor.action_scheduler.new_script");
        int nw = buttonWidth(newLabel);
        button(g, x0 + w - nw - 34, y0 + 7, nw, 18, newLabel, C_GREEN, true, mouseX, mouseY, this::newScript, null);
        button(g, x0 + w - 28, y0 + 7, 18, 18, "\u00d7", C_BUTTON, true, mouseX, mouseY, () -> scriptsOpen = false, null);
        String folderLabel = tr("editor.action_scheduler.open_folder");
        int fw = buttonWidth(folderLabel);
        button(g, x0 + 12, y0 + 30, fw, 18, folderLabel, C_BUTTON, true, mouseX, mouseY, this::openScriptsFolder,
                tr("tooltip.action_scheduler.open_folder"));
        g.drawString(font, font.plainSubstrByWidth(tr("editor.action_scheduler.import_hint"), w - fw - 32), x0 + fw + 20, y0 + 35,
                C_MUTED, false);
        // name of the script that is open in the editor
        int saveX = inspX, saveW = inspW, saveRow = rowY;
        inspX = x0 + 12;
        inspW = w - 24;
        rowY = y0 + 54;
        ScriptDocument current = doc();
        textRow(g, tr("editor.action_scheduler.current_name"), "script:name", current.name(), mouseX, mouseY, value -> {
            if (value.isBlank() || value.strip().equals(current.name())) return;
            session.beginChange();
            current.setName(value.strip());
        });
        int listTop = rowY + 2;
        inspX = saveX;
        inspW = saveW;
        rowY = saveRow;
        int listBottom = y0 + h - 8;
        g.enableScissor(x0 + 1, listTop, x0 + w - 1, listBottom);
        int y = listTop - (int) scriptsScroll;
        if (scriptEntries.isEmpty()) {
            g.drawString(font, tr("editor.action_scheduler.no_scripts"), x0 + 12, y + 6, C_MUTED, false);
        }
        DateFormat fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (ScriptStorage.ScriptEntry e : scriptEntries) {
            boolean rowHover = mouseX >= x0 + 6 && mouseX < x0 + w - 6 && mouseY >= y && mouseY < y + 30
                    && mouseY >= listTop && mouseY < listBottom;
            g.fill(x0 + 6, y, x0 + w - 6, y + 30, rowHover ? 0xFF243041 : 0xFF1E2733);
            String renameId = "rename:" + e.fileName();
            boolean renaming = focusedField != null && focusedField.id.equals(renameId);
            if (renaming) {
                String txt = focusedField.text + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "");
                g.fill(x0 + 10, y + 2, x0 + w - 150, y + 15, C_FIELD_FOCUS);
                g.drawString(font, font.plainSubstrByWidth(txt, w - 166), x0 + 14, y + 5, C_TEXT, false);
            } else {
                g.drawString(font, font.plainSubstrByWidth(e.displayName(), w - 150), x0 + 14, y + 5, C_TEXT, false);
            }
            g.drawString(font, fmt.format(new Date(e.lastModified())), x0 + 14, y + 17, C_MUTED, false);
            if (y + 30 > listTop && y < listBottom) {
                String del = e.fileName().equals(pendingDelete) ? tr("editor.action_scheduler.sure") : tr("editor.action_scheduler.delete");
                int dw = buttonWidth(del);
                button(g, x0 + w - 12 - dw, y + 6, dw, 18, del, 0xFF6B2A31, true, mouseX, mouseY, () -> deleteScript(e), null);
                String open = e.fileName().equals(pendingOpen) ? tr("editor.action_scheduler.discard_open") : tr("editor.action_scheduler.open");
                int ow = buttonWidth(open);
                button(g, x0 + w - 18 - dw - ow, y + 6, ow, 18, open, C_ACCENT, true, mouseX, mouseY, () -> openScript(e), null);
                button(g, x0 + w - 42 - dw - ow, y + 6, 18, 18, "\u270e", C_BUTTON, true, mouseX, mouseY, () -> {
                    focusedField = new TextField(renameId, e.displayName(), false, 48, raw -> renameScript(e, raw));
                    focusedField.replaceOnType = false;
                }, tr("tooltip.action_scheduler.rename"));
            }
            y += 34;
        }
        g.disableScissor();
        double max = Math.max(0, (y + scriptsScroll) - listBottom);
        if (scriptsScroll > max) scriptsScroll = max;
    }

    private void openScriptsFolder() {
        try {
            java.nio.file.Path dir = ScriptStorage.get().scriptsDir();
            java.nio.file.Files.createDirectories(dir);
            net.minecraft.util.Util.getPlatform().openPath(dir);
        } catch (IOException | RuntimeException ex) {
            setStatus(tr("message.action_scheduler.io_error", ex.getMessage()), C_RED);
        }
    }

    private void renameScript(ScriptStorage.ScriptEntry e, String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty() || name.equals(e.displayName())) return;
        try {
            String file = ScriptStorage.get().renameScript(e.fileName(), name);
            ScriptDocument d = doc();
            if (e.fileName().equals(d.sourceFile())) { // the open script was renamed: follow it
                d.setName(name);
                d.setSourceFile(file);
            }
            reloadScriptList();
            setStatus(tr("message.action_scheduler.renamed", name), C_GREEN);
        } catch (java.nio.file.FileAlreadyExistsException ex) {
            setStatusKey("message.action_scheduler.name_taken", C_RED);
        } catch (IOException | RuntimeException ex) {
            setStatus(tr("message.action_scheduler.io_error", ex.getMessage()), C_RED);
        }
    }

    /** Scripts dragged onto the game window (e.g. a file a friend sent) are copied into the scripts folder. */
    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        int ok = 0;
        String last = null;
        String error = null;
        for (java.nio.file.Path p : paths) {
            try {
                last = ScriptStorage.get().importScript(p);
                ok++;
            } catch (IOException | RuntimeException ex) {
                error = p.getFileName() + ": " + ex.getMessage();
            }
        }
        scriptsOpen = true;
        reloadScriptList();
        if (error != null) setStatus(tr("message.action_scheduler.import_failed", error), C_RED);
        else if (ok > 0) setStatus(tr("message.action_scheduler.imported", ok), C_GREEN);
    }

    private void openScript(ScriptStorage.ScriptEntry e) {
        if (session.isDirty() && !e.fileName().equals(pendingOpen)) {
            pendingOpen = e.fileName();
            setStatusKey("message.action_scheduler.unsaved_changes", C_SELECT);
            return;
        }
        try {
            ScriptDocument loaded = ScriptStorage.get().loadScript(e.fileName());
            session.replaceDocument(loaded, true);
            session.markSaved();
            session.selectedIds().clear();
            invalidate();
            frameAll();
            scriptsOpen = false;
            setStatus(tr("message.action_scheduler.opened", loaded.name()), C_GREEN);
        } catch (IOException | RuntimeException ex) {
            setStatus(tr("message.action_scheduler.io_error", String.valueOf(ex.getMessage())), C_RED);
        }
        pendingOpen = null;
    }

    private void deleteScript(ScriptStorage.ScriptEntry e) {
        if (!e.fileName().equals(pendingDelete)) {
            pendingDelete = e.fileName();
            return;
        }
        try {
            ScriptStorage.get().deleteScript(e.fileName());
            setStatus(tr("message.action_scheduler.deleted_script", e.displayName()), C_TEXT2);
        } catch (IOException | RuntimeException ex) {
            setStatus(tr("message.action_scheduler.io_error", ex.getMessage()), C_RED);
        }
        pendingDelete = null;
        reloadScriptList();
    }

    private void newScript() {
        if (session.isDirty() && !pendingNew) {
            pendingNew = true;
            setStatusKey("message.action_scheduler.unsaved_new", C_SELECT);
            return;
        }
        pendingNew = false;
        session.replaceDocument(EditorSession.starterDocument(), true);
        session.markSaved();
        session.selectedIds().clear();
        session.cameraX = 30;
        session.cameraY = 30;
        invalidate();
        scriptsOpen = false;
        setStatusKey("message.action_scheduler.new_script", C_GREEN);
    }

    // ---- context menu -----------------------------------------------------------------

    private void openMenu(int x, int y, ActionBlock target) {
        menuItems.clear();
        if (target != null) {
            if (!session.selectedIds().contains(target.id())) session.select(target);
            menuItems.add(new MenuItem(tr("editor.action_scheduler.duplicate") + "  Ctrl+D", this::duplicateSelection, true));
            menuItems.add(new MenuItem(tr("editor.action_scheduler.copy") + "  Ctrl+C", this::copySelection, true));
            menuItems.add(new MenuItem(tr("editor.action_scheduler.delete") + "  Del", this::deleteSelection, true));
            BlockStack stack = StackOps.stackOf(doc(), target);
            if (stack != null) {
                menuItems.add(new MenuItem("\u25b6 " + tr("editor.action_scheduler.run_part"), () -> runPart(stack),
                        !ActionSchedulerClient.recorder().isActive()));
            }
        } else {
            menuItems.add(new MenuItem(tr("editor.action_scheduler.paste") + "  Ctrl+V", this::paste, true));
            menuItems.add(new MenuItem(tr("editor.action_scheduler.add_start"), () -> {
                session.beginChange();
                ActionBlock hat = ActionBlock.of(BlockKind.EVENT_START);
                doc().stacks().add(new BlockStack(Math.round(worldX(x)), Math.round(worldY(y)), new ArrayList<>(List.of(hat))));
                session.select(hat);
                invalidate();
            }, true));
            menuItems.add(new MenuItem(tr("editor.action_scheduler.clean_up"), this::cleanUp, !doc().stacks().isEmpty()));
            menuItems.add(new MenuItem(tr("editor.action_scheduler.frame_all") + "  Home", this::frameAll, true));
        }
        int w = 0;
        for (MenuItem m : menuItems) w = Math.max(w, font.width(m.label()));
        w += 20;
        int h = menuItems.size() * 16 + 6;
        menuX = Math.min(x, width - w - 4);
        menuY = Math.min(y, height - h - 4);
        menuOpen = true;
    }

    private void renderMenu(GuiGraphics g, int mouseX, int mouseY) {
        hotspots.add(new Hotspot(0, 0, width, height, () -> menuOpen = false, null));
        int w = 0;
        for (MenuItem m : menuItems) w = Math.max(w, font.width(m.label()));
        w += 20;
        int h = menuItems.size() * 16 + 6;
        g.fill(menuX + 3, menuY + 3, menuX + w + 3, menuY + h + 3, 0x66000000);
        g.fill(menuX, menuY, menuX + w, menuY + h, C_PANEL);
        g.renderOutline(menuX, menuY, w, h, C_BORDER);
        int y = menuY + 3;
        for (MenuItem m : menuItems) {
            boolean hover = m.enabled() && mouseX >= menuX && mouseX < menuX + w && mouseY >= y && mouseY < y + 16;
            if (hover) g.fill(menuX + 1, y, menuX + w - 1, y + 16, 0xFF2D3B4F);
            g.drawString(font, m.label(), menuX + 10, y + 4, m.enabled() ? C_TEXT : 0xFF5E6A7A, false);
            if (m.enabled()) {
                Runnable action = m.action();
                hotspots.add(new Hotspot(menuX, y, menuX + w, y + 16, () -> {
                    menuOpen = false;
                    action.run();
                }, null));
            }
            y += 16;
        }
    }

    // =====================================================================================
    // actions
    // =====================================================================================

    private void runOrStop() {
        if (ActionSchedulerClient.runner().isActive()) {
            ActionSchedulerClient.stopRun();
            setStatusKey("message.action_scheduler.run_stopped", C_TEXT2);
            return;
        }
        String error = ActionSchedulerClient.startRun(minecraft);
        if (error != null) setStatusKey(error, C_RED);
    }

    private void runPart(BlockStack stack) {
        if (ActionSchedulerClient.runner().isActive()) ActionSchedulerClient.stopRun();
        String error = ActionSchedulerClient.startRun(minecraft, stack.id());
        if (error != null) setStatusKey(error, C_RED);
    }

    private void recordToggle() {
        if (ActionSchedulerClient.recorder().isActive()) {
            ActionSchedulerClient.finishRecording(minecraft);
            return;
        }
        String error = ActionSchedulerClient.startRecording(minecraft);
        if (error != null) setStatusKey(error, C_RED);
    }

    private void undo() {
        cancelInteractions();
        if (session.undo()) {
            invalidate();
            setStatusKey("message.action_scheduler.undone", C_TEXT2);
        }
    }

    private void redo() {
        cancelInteractions();
        if (session.redo()) {
            invalidate();
            setStatusKey("message.action_scheduler.redone", C_TEXT2);
        }
    }

    private void cancelInteractions() {
        focusedField = null;
        captureTarget = null;
        menuOpen = false;
    }

    private void saveScript() {
        try {
            ScriptStorage storage = ScriptStorage.get();
            boolean confirmed = System.currentTimeMillis() < pendingSaveUntil;
            if (storage.wouldReplaceOther(doc()) && !confirmed) {
                pendingSaveUntil = System.currentTimeMillis() + 8000;
                setStatus(tr("message.action_scheduler.save_exists", doc().name()), C_SELECT);
                return;
            }
            pendingSaveUntil = 0;
            String file = storage.saveScript(doc(), confirmed);
            session.markSaved();
            session.autosave();
            setStatus(tr("message.action_scheduler.saved", file), C_GREEN);
        } catch (IOException | RuntimeException e) {
            setStatus(tr("message.action_scheduler.io_error", String.valueOf(e.getMessage())), C_RED);
        }
    }

    private void deleteSelection() {
        List<ActionBlock> sel = session.selectedBlocks();
        if (sel.isEmpty()) return;
        session.beginChange();
        int n = StackOps.deleteAll(doc(), sel);
        session.selectedIds().clear();
        invalidate();
        setStatus(tr("message.action_scheduler.deleted_blocks", n), C_TEXT2);
    }

    /** Copies of the selected blocks as stacks at their current positions. Touches no clipboard. */
    private List<BlockStack> copiesOfSelection() {
        List<ActionBlock> sel = session.selectedBlocks();
        List<BlockStack> copied = new ArrayList<>();
        if (sel.isEmpty()) return copied;
        ensureLayout();
        for (List<ActionBlock> run : StackOps.consecutiveRuns(doc(), sel)) {
            for (List<ActionBlock> part : StackOps.splitIntoValidStacks(run)) {
                BlockLayout.Box box = layout.box(part.get(0));
                double x = box == null ? 0 : box.x;
                double y = box == null ? 0 : box.y;
                copied.add(new BlockStack(x, y, StackOps.deepCopy(part, false)));
            }
        }
        return copied;
    }

    /** Copies the selection to the internal clipboard and the system clipboard. */
    private boolean copySelection() {
        List<ActionBlock> sel = session.selectedBlocks();
        if (sel.isEmpty()) return false;
        List<BlockStack> copied = copiesOfSelection();
        session.setClipboard(copied);
        try {
            minecraft.keyboardHandler.setClipboard(ScriptCodec.clipboardToJson(copied));
        } catch (RuntimeException ignored) {
            // the internal clipboard still works
        }
        setStatus(tr("message.action_scheduler.copied", sel.size()), C_TEXT2);
        return true;
    }

    private void paste() {
        List<BlockStack> source = null;
        try {
            source = ScriptCodec.clipboardFromJson(minecraft.keyboardHandler.getClipboard());
        } catch (RuntimeException ignored) {
            // fall back to the internal clipboard
        }
        if (source == null || source.isEmpty()) source = session.clipboard();
        if (source.isEmpty()) {
            setStatusKey("message.action_scheduler.clipboard_empty", C_MUTED);
            return;
        }
        session.beginChange();
        session.pasteCount++;
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        for (BlockStack s : source) {
            minX = Math.min(minX, s.x());
            minY = Math.min(minY, s.y());
        }
        double mx = minecraft.mouseHandler.xpos() * width / Math.max(1, minecraft.getWindow().getScreenWidth());
        double my = minecraft.mouseHandler.ypos() * height / Math.max(1, minecraft.getWindow().getScreenHeight());
        double baseX;
        double baseY;
        if (inCanvas(mx, my)) {
            baseX = worldX(mx);
            baseY = worldY(my);
        } else {
            baseX = worldX(SIDEBAR_WIDTH + 60) + 16 * (session.pasteCount % 8);
            baseY = worldY(TOPBAR_HEIGHT + 60) + 16 * (session.pasteCount % 8);
        }
        session.selectedIds().clear();
        for (BlockStack s : source) {
            List<ActionBlock> blocks = StackOps.deepCopy(s.blocks(), true);
            BlockStack copy = new BlockStack(Math.round(baseX + s.x() - minX), Math.round(baseY + s.y() - minY), blocks);
            doc().stacks().add(copy);
            for (ActionBlock b : blocks) session.selectedIds().add(b.id());
        }
        invalidate();
        setStatusKey("message.action_scheduler.pasted", C_TEXT2);
    }

    private void cutSelection() {
        if (copySelection()) deleteSelection();
    }

    private void duplicateSelection() {
        List<BlockStack> dup = copiesOfSelection();
        if (dup.isEmpty()) return;
        session.beginChange();
        session.selectedIds().clear();
        for (BlockStack s : dup) {
            List<ActionBlock> blocks = StackOps.deepCopy(s.blocks(), true);
            doc().stacks().add(new BlockStack(Math.round(s.x() + 24), Math.round(s.y() + 24), blocks));
            for (ActionBlock b : blocks) session.selectedIds().add(b.id());
        }
        invalidate();
        setStatusKey("message.action_scheduler.duplicated", C_TEXT2);
    }

    private void selectAll() {
        session.selectedIds().clear();
        StackOps.forEachBlock(doc(), (b, seq) -> session.selectedIds().add(b.id()));
    }

    private void cleanUp() {
        ensureLayout();
        session.beginChange();
        List<BlockStack> stacks = new ArrayList<>(doc().stacks());
        stacks.sort((a, b) -> a.y() != b.y() ? Double.compare(a.y(), b.y()) : Double.compare(a.x(), b.x()));
        double y = 40;
        for (BlockStack s : stacks) {
            double[] b = layout.bounds(s);
            double h = b == null ? 30 : b[3] - b[1];
            double hat = s.startsWithHat() ? BlockLayout.HAT_BUMP : 0;
            s.setPosition(40, y + hat);
            y += h + 28;
        }
        invalidate();
    }

    /** Palette click: append after the selected block when possible, otherwise start a new stack. */
    private void addFromPalette(BlockKind kind) {
        session.beginChange();
        ActionBlock block = ActionBlock.of(kind);
        ActionBlock sel = session.singleSelection();
        boolean placed = false;
        if (sel != null && kind.isBoolean()) {
            for (List<ActionBlock> slot : List.of(sel.slotA(), sel.slotB())) {
                if (sel.kind().slotCount() > 0 && StackOps.canInsertIntoSlot(slot, List.of(block))
                        && (slot == sel.slotA() || sel.kind().slotCount() > 1)) {
                    slot.add(block);
                    placed = true;
                    break;
                }
            }
        }
        if (sel != null && !placed) {
            StackOps.Location loc = StackOps.find(doc(), sel);
            if (loc != null) {
                if (sel.kind().isContainer() && sel.children().isEmpty()
                        && StackOps.canInsert(sel.children(), 0, false, List.of(block))) {
                    sel.children().add(block);
                    placed = true;
                } else if (StackOps.canInsert(loc.sequence(), loc.index() + 1, loc.topLevel(), List.of(block))) {
                    loc.sequence().add(loc.index() + 1, block);
                    placed = true;
                } else if (kind.isHat() && loc.topLevel() && StackOps.canInsert(loc.stack().blocks(), 0, true, List.of(block))) {
                    loc.stack().blocks().add(0, block);
                    placed = true;
                }
            }
        }
        if (!placed) {
            double wx = Math.round(worldX(SIDEBAR_WIDTH + 45) + (newStackCascade % 6) * 18);
            double wy = Math.round(worldY(TOPBAR_HEIGHT + 65) + (newStackCascade % 6) * 34);
            newStackCascade++;
            doc().stacks().add(new BlockStack(wx, wy, new ArrayList<>(List.of(block))));
        }
        session.select(block);
        invalidate();
    }

    private void applyCapturedKey(String keyName) {
        ActionBlock target = captureTarget;
        captureTarget = null;
        if (target == null || keyName == null || keyName.isEmpty() || keyName.equals("key.keyboard.unknown")) return;
        if (keyName.equals(target.value())) return;
        session.beginChange();
        target.setValue(keyName);
        invalidate();
        setStatus(tr("message.action_scheduler.key_set", keyDisplay(keyName)), C_TEXT2);
    }

    private void commitField() {
        TextField f = focusedField;
        focusedField = null;
        if (f != null) f.commit();
        invalidate();
    }

    // =====================================================================================
    // input
    // =====================================================================================

    private Hotspot hotspotAt(double x, double y) {
        for (int i = hotspots.size() - 1; i >= 0; i--) {
            if (hotspots.get(i).contains(x, y)) return hotspots.get(i);
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        event = toEditor(event);
        double mx = event.x();
        double my = event.y();
        int button = event.button();
        if (captureTarget != null) {
            applyCapturedKey(InputConstants.Type.MOUSE.getOrCreate(button).getName());
            return true;
        }
        if (mode == Mode.DRAG_GROUP) {
            // A left press while still dragging means the release was lost (e.g. alt-tab):
            // drop the blocks where they are. Other buttons are ignored during a drag.
            if (button == 0) {
                finishDrag(mx);
                mode = Mode.NONE;
            }
            return true;
        }
        if (mode != Mode.NONE) {
            // Another gesture is in progress (pan, rubber band, pending press): ignore extra buttons.
            if (mode == Mode.PAN ? button == panButton : button == 0) mode = Mode.NONE;
            else return true;
        }
        Hotspot hot = hotspotAt(mx, my);
        if (focusedField != null) {
            String before = focusedField.id;
            commitField();
            // clicking the same field again keeps editing it
            if (hot != null && button == 0) {
                hot.onClick().run();
                if (focusedField != null && !focusedField.id.equals(before)) return true;
                return true;
            }
        }
        if (menuOpen || scriptsOpen) {
            if (hot != null && button == 0) hot.onClick().run();
            else if (button != 0) {
                menuOpen = false;
                scriptsOpen = false;
            }
            return true;
        }
        if (button == 0 && hot != null && !(inCanvas(mx, my))) {
            hot.onClick().run();
            return true;
        }
        if ((button == 1 || button == 2) && inCanvas(mx, my)) {
            mode = Mode.PAN;
            panMoved = 0;
            panButton = button;
            pressX = mx;
            pressY = my;
            targetZoom = session.zoom;
            return true;
        }
        if (button != 0) return super.mouseClicked(event, doubleClick);

        if (mx < SIDEBAR_WIDTH && my > TOPBAR_HEIGHT && my < height - STATUS_HEIGHT) {
            PaletteItem p = paletteAt(mx, my);
            if (p != null) {
                mode = Mode.PRESS_PALETTE;
                pressKind = p.kind();
                pressX = mx;
                pressY = my;
                pressItemDX = mx - p.x0();
                pressItemDY = my - p.y0();
            }
            return true;
        }
        if (inCanvas(mx, my)) {
            ensureLayout();
            BlockLayout.Box box = layout.hit(worldX(mx), worldY(my));
            if (box != null) {
                if (event.hasShiftDown()) {
                    if (!session.selectedIds().remove(box.block.id())) session.selectedIds().add(box.block.id());
                } else if (!session.selectedIds().contains(box.block.id()) || doubleClick) {
                    session.select(box.block);
                }
                if (doubleClick && !event.hasShiftDown()) {
                    session.select(box.block);
                    focusFirstField = true;
                }
                mode = Mode.PRESS_BLOCK;
                pressBox = box;
                pressX = mx;
                pressY = my;
                pressShift = event.hasShiftDown();
                pressSingle = event.hasControlDown() || event.hasAltDown();
            } else {
                if (!event.hasShiftDown()) session.selectedIds().clear();
                mode = Mode.BAND;
                bandX0 = bandX1 = mx;
                bandY0 = bandY1 = my;
            }
            return true;
        }
        if (hot != null) {
            hot.onClick().run();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        event = toEditor(event);
        deltaX /= uiScale;
        deltaY /= uiScale;
        double mx = event.x();
        double my = event.y();
        switch (mode) {
            case PAN -> {
                session.cameraX += deltaX / session.zoom;
                session.cameraY += deltaY / session.zoom;
                panMoved += Math.abs(deltaX) + Math.abs(deltaY);
                return true;
            }
            case PRESS_BLOCK -> {
                if (Math.hypot(mx - pressX, my - pressY) > DRAG_THRESHOLD) startBlockDrag(mx, my);
                return true;
            }
            case PRESS_PALETTE -> {
                if (Math.hypot(mx - pressX, my - pressY) > DRAG_THRESHOLD) startPaletteDrag(mx, my);
                return true;
            }
            case DRAG_GROUP -> {
                updateDrag(mx, my);
                return true;
            }
            case BAND -> {
                bandX1 = mx;
                bandY1 = my;
                return true;
            }
            default -> {
                return super.mouseDragged(event, deltaX, deltaY);
            }
        }
    }

    private void startBlockDrag(double mx, double my) {
        session.beginChange();
        ActionBlock block = pressBox.block;
        List<ActionBlock> group;
        if (pressSingle) {
            StackOps.Location loc = StackOps.find(doc(), block);
            if (loc == null) {
                session.revertLastChange();
                mode = Mode.NONE;
                return;
            }
            loc.sequence().remove(loc.index());
            if (loc.stack().blocks().isEmpty()) doc().stacks().remove(loc.stack());
            group = new ArrayList<>(List.of(block));
        } else {
            group = new ArrayList<>(StackOps.detachTail(doc(), block));
        }
        if (group.isEmpty()) {
            session.revertLastChange();
            mode = Mode.NONE;
            return;
        }
        dragStack = new BlockStack(pressBox.x, pressBox.y, group);
        grabDX = worldX(pressX) - pressBox.x;
        grabDY = worldY(pressY) - pressBox.y;
        dragFromPalette = false;
        session.select(block);
        mode = Mode.DRAG_GROUP;
        invalidate();
        updateDrag(mx, my);
    }

    private void startPaletteDrag(double mx, double my) {
        session.beginChange();
        ActionBlock block = ActionBlock.of(pressKind);
        grabDX = Math.min(pressItemDX, 40);
        grabDY = Math.min(pressItemDY, 12);
        dragStack = new BlockStack(worldX(mx) - grabDX, worldY(my) - grabDY, new ArrayList<>(List.of(block)));
        dragFromPalette = true;
        session.select(block);
        mode = Mode.DRAG_GROUP;
        updateDrag(mx, my);
    }

    private void updateDrag(double mx, double my) {
        ensureLayout();
        dragStack.setPosition(worldX(mx) - grabDX, worldY(my) - grabDY);
        double[] b = dragLayout.layoutPreview(dragStack);
        dragHeight = b[3] - dragStack.y();
        dragWidth = b[2] - b[0];
        snap = !inCanvas(mx, my) ? null
                : layout.findSnap(doc(), dragStack.blocks(), dragHeight, dragStack.x(), dragStack.y(), SNAP_RADIUS_PX / session.zoom);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        event = toEditor(event);
        double mx = event.x();
        double my = event.y();
        int button = event.button();
        Mode m = mode;
        if (m == Mode.NONE) return true;
        if (m == Mode.PAN ? button != panButton : button != 0) return true;
        mode = Mode.NONE;
        switch (m) {
            case DRAG_GROUP -> {
                // dropped on the inspector or a bar: nothing changes (the palette still deletes)
                if (mx >= SIDEBAR_WIDTH && !inCanvas(mx, my)) {
                    dragStack = null;
                    snap = null;
                    session.revertLastChange();
                    invalidate();
                } else {
                    finishDrag(mx);
                }
            }
            case PRESS_PALETTE -> addFromPalette(pressKind);
            case PRESS_BLOCK -> {
                // A plain click on a block that was part of a multi-selection selects just that block.
                if (!pressShift && pressBox != null && session.selectedIds().size() > 1) session.select(pressBox.block);
            }
            case BAND -> finishBand();
            case PAN -> {
                if (panMoved < 4 && panButton == 1 && inCanvas(mx, my)) {
                    ensureLayout();
                    BlockLayout.Box box = layout.hit(worldX(mx), worldY(my));
                    openMenu((int) mx, (int) my, box == null ? null : box.block);
                }
            }
            default -> { }
        }
        return true;
    }

    private void finishDrag(double mx) {
        if (dragStack == null) return;
        List<ActionBlock> group = dragStack.blocks();
        if (mx < SIDEBAR_WIDTH) {
            int n = 0;
            for (ActionBlock b : group) n += countBlocks(b);
            session.selectedIds().clear();
            if (dragFromPalette) session.revertLastChange();
            else setStatus(tr("message.action_scheduler.deleted_blocks", n), C_TEXT2);
        } else if (snap != null) {
            StackOps.insert(snap.slot().sequence(), snap.slot().index(), group);
            if (snap.above()) {
                BlockStack s = snap.slot().stack();
                s.setPosition(s.x(), s.y() - dragHeight);
            }
            session.select(group.get(0));
        } else {
            dragStack.setPosition(Math.round(dragStack.x()), Math.round(dragStack.y()));
            doc().stacks().add(dragStack);
            session.select(group.get(0));
        }
        dragStack = null;
        snap = null;
        invalidate();
    }

    private static int countBlocks(ActionBlock b) {
        int n = 1;
        for (ActionBlock c : b.children()) n += countBlocks(c);
        for (ActionBlock c : b.elseChildren()) n += countBlocks(c);
        for (ActionBlock c : b.slotA()) n += countBlocks(c);
        for (ActionBlock c : b.slotB()) n += countBlocks(c);
        return n;
    }

    private void finishBand() {
        ensureLayout();
        double x0 = worldX(Math.min(bandX0, bandX1));
        double y0 = worldY(Math.min(bandY0, bandY1));
        double x1 = worldX(Math.max(bandX0, bandX1));
        double y1 = worldY(Math.max(bandY0, bandY1));
        if (x1 - x0 < 2 && y1 - y0 < 2) return;
        for (BlockLayout.Box box : layout.drawOrder()) {
            double bx1 = box.x + box.w;
            double by1 = box.y + BlockLayout.HEADER_H;
            if (box.x < x1 && bx1 > x0 && box.y < y1 && by1 > y0) session.selectedIds().add(box.block.id());
        }
    }

    private void cancelDrag() {
        if (mode == Mode.DRAG_GROUP) {
            dragStack = null;
            snap = null;
            session.revertLastChange();
            invalidate();
        }
        mode = Mode.NONE;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (verticalAmount == 0) return false;
        Hotspot hot = hotspotAt(mouseX, mouseY);
        if (hot != null && hot.onScroll() != null && !inCanvas(mouseX, mouseY)) {
            hot.onScroll().accept(verticalAmount);
            return true;
        }
        if (menuOpen || scriptsOpen) {
            if (hot != null && hot.onScroll() != null) hot.onScroll().accept(verticalAmount);
            return true;
        }
        if (mouseX < SIDEBAR_WIDTH) {
            double max = Math.max(0, paletteContentH - (height - STATUS_HEIGHT - TOPBAR_HEIGHT - 28) + 8);
            paletteScroll = Math.max(0, Math.min(max, paletteScroll - verticalAmount * 20));
            return true;
        }
        if (inCanvas(mouseX, mouseY)) {
            // Zoom around the cursor (0.1.0 step and limits), animated.
            anchorSX = mouseX;
            anchorSY = mouseY;
            anchorWX = worldX(mouseX);
            anchorWY = worldY(mouseY);
            targetZoom = clamp(targetZoom + verticalAmount * 0.08, MIN_ZOOM, MAX_ZOOM);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (focusedField != null) {
            focusedField.charTyped(event.codepoint());
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (captureTarget != null) {
            if (key == InputConstants.KEY_ESCAPE) {
                captureTarget = null;
                return true;
            }
            applyCapturedKey(InputConstants.getKey(event).getName());
            return true;
        }
        if (focusedField != null) {
            String clip = event.isPaste() ? minecraft.keyboardHandler.getClipboard() : null;
            TextField.Result r = focusedField.keyPressed(event, clip);
            if (r == TextField.Result.COMMIT) commitField();
            else if (r == TextField.Result.CANCEL) focusedField = null;
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            if (menuOpen) menuOpen = false;
            else if (scriptsOpen) scriptsOpen = false;
            else if (mode == Mode.DRAG_GROUP || mode == Mode.BAND) cancelDrag();
            else onClose();
            return true;
        }
        if (ActionSchedulerClient.openEditorKey() != null && ActionSchedulerClient.openEditorKey().matches(event)) {
            onClose();
            return true;
        }
        if (ActionSchedulerClient.runKey() != null && ActionSchedulerClient.runKey().matches(event)) {
            runOrStop();
            return true;
        }
        if (ActionSchedulerClient.recordKey() != null && ActionSchedulerClient.recordKey().matches(event)) {
            recordToggle();
            return true;
        }
        if (mode == Mode.DRAG_GROUP) return true;
        boolean ctrl = event.hasControlDown();
        if (ctrl && key == InputConstants.KEY_Z) {
            if (event.hasShiftDown()) redo();
            else undo();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_Y) {
            redo();
            return true;
        }
        if (event.isCopy()) {
            copySelection();
            return true;
        }
        if (event.isCut()) {
            cutSelection();
            return true;
        }
        if (event.isPaste()) {
            paste();
            return true;
        }
        if (event.isSelectAll()) {
            selectAll();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_D) {
            duplicateSelection();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_S) {
            saveScript();
            return true;
        }
        if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
            deleteSelection();
            return true;
        }
        if (key == InputConstants.KEY_HOME) {
            frameAll();
            return true;
        }
        return super.keyPressed(event);
    }

    // =====================================================================================
    // test hooks (used by the client game tests)
    // =====================================================================================

    /** Screen position of a block's header centre, or null if it is not laid out. */
    public double[] screenPositionOf(ActionBlock block) {
        ensureLayout();
        BlockLayout.Box box = layout.box(block);
        if (box == null) return null;
        return new double[]{screenX(box.x + 20), screenY(box.y + BlockLayout.HEADER_H / 2.0)};
    }

    /** Screen position of a palette entry, or null when it is scrolled out of view. */
    public double[] paletteEntryPosition(BlockKind kind) {
        for (PaletteItem p : paletteItems) {
            if (p.kind() == kind) return new double[]{p.x0() + 20, (p.y0() + p.y1()) / 2.0};
        }
        return null;
    }
}
