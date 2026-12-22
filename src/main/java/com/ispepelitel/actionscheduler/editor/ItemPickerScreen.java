package com.ispepelitel.actionscheduler.editor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * "Pick from the list": every item, block or mob with its icon. Typing filters by the name in the
 * game's language and by id ("co" finds cobblestone and command block); "#" lists tags. The value
 * written into the block is always the language-independent id or tag.
 */
public final class ItemPickerScreen extends Screen {
    public enum Mode { ITEM, BLOCK, MOB }

    private static final int CELL = 20;
    private static final int TOP = 56;

    private record Entry(String value, ItemStack icon, String name, String search) {}

    private final Screen parent;
    private final Mode mode;
    private final Consumer<String> onPick;
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private EditBox search;
    private int scrollRows;
    private int cols = 1;
    private int gridX;

    public ItemPickerScreen(Screen parent, Mode mode, String current, Consumer<String> onPick) {
        super(Component.translatable("picker.action_scheduler.title." + mode.name().toLowerCase(Locale.ROOT)));
        this.parent = parent;
        this.mode = mode;
        this.onPick = onPick;
        buildEntries();
    }

    private void buildEntries() {
        if (mode == Mode.MOB) {
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                if (type.getCategory() == MobCategory.MISC && type != EntityType.PLAYER) continue;
                SpawnEggItem egg = SpawnEggItem.byId(type);
                ItemStack icon = egg != null ? new ItemStack(egg) : new ItemStack(Items.NAME_TAG);
                add(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), icon, type.getDescription().getString());
            }
            return;
        }
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            if (mode == Mode.BLOCK) {
                if (!(item instanceof BlockItem bi)) continue;
                add(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString(), new ItemStack(item), item.getName().getString());
            } else {
                add(BuiltInRegistries.ITEM.getKey(item).toString(), new ItemStack(item), item.getName().getString());
            }
        }
    }

    private void add(String id, ItemStack icon, String name) {
        all.add(new Entry(id, icon, name, (name + " " + id).toLowerCase(Locale.ROOT)));
    }

    @Override
    protected void init() {
        int w = Math.min(320, width - 40);
        gridX = (width - w) / 2;
        cols = Math.max(1, w / CELL);
        search = new EditBox(font, gridX, 30, w - 84, 18, Component.translatable("picker.action_scheduler.search"));
        search.setHint(Component.translatable("picker.action_scheduler.hint"));
        search.setResponder(t -> refilter());
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(gridX + w - 80, 29, 80, 20).build());
        if (mode == Mode.MOB) {
            String[] quick = {"hostile", "animal", "player", "any"};
            int bx = gridX;
            for (String q : quick) {
                Component label = Component.translatable("label.action_scheduler.filter." + q);
                int bw = font.width(label) + 12;
                addRenderableWidget(Button.builder(label, b -> pick(q)).bounds(bx, height - 26, bw, 20).build());
                bx += bw + 4;
            }
        }
        setInitialFocus(search);
        refilter();
    }

    private void refilter() {
        shown.clear();
        scrollRows = 0;
        String q = search == null ? "" : search.getValue().strip().toLowerCase(Locale.ROOT);
        if (q.startsWith("#")) {
            for (String tag : tags()) {
                if (tag.contains(q.substring(1))) shown.add(new Entry("#" + tag, new ItemStack(Items.NAME_TAG), "#" + tag, tag));
                if (shown.size() >= 400) break;
            }
            return;
        }
        for (Entry e : all) if (q.isEmpty() || e.search().contains(q)) shown.add(e);
    }

    private List<String> tags() {
        Registry<?> reg = switch (mode) {
            case ITEM -> BuiltInRegistries.ITEM;
            case BLOCK -> BuiltInRegistries.BLOCK;
            case MOB -> BuiltInRegistries.ENTITY_TYPE;
        };
        List<String> out = new ArrayList<>();
        reg.getTags().forEach(named -> out.add(named.key().location().toString()));
        out.sort(null);
        return out;
    }

    private boolean listMode() {
        String q = search == null ? "" : search.getValue().strip();
        return mode == Mode.MOB || q.startsWith("#");
    }

    private int visibleRows() {
        int bottom = height - (mode == Mode.MOB ? 34 : 24);
        return Math.max(1, (bottom - TOP) / (listMode() ? 14 : CELL));
    }

    private int perRow() {
        return listMode() ? 1 : cols;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
        Entry hovered = null;
        int per = perRow();
        int rows = visibleRows();
        int first = scrollRows * per;
        int w = cols * CELL;
        for (int i = first; i < Math.min(shown.size(), first + rows * per); i++) {
            Entry e = shown.get(i);
            int idx = i - first;
            int x = gridX + (idx % per) * CELL;
            int y = TOP + (idx / per) * (listMode() ? 14 : CELL);
            if (listMode()) {
                boolean hover = mouseX >= gridX && mouseX < gridX + w && mouseY >= y && mouseY < y + 14;
                if (hover) {
                    g.fill(gridX, y, gridX + w, y + 14, 0x40FFFFFF);
                    hovered = e;
                }
                g.pose().pushMatrix();
                g.pose().translate(gridX + 1, y + 1);
                g.pose().scale(0.75f, 0.75f);
                g.renderItem(e.icon(), 0, 0);
                g.pose().popMatrix();
                g.drawString(font, e.name(), gridX + 18, y + 3, 0xFFFFFFFF, false);
                String id = e.value().startsWith("#") ? "" : e.value();
                g.drawString(font, id, gridX + w - font.width(id), y + 3, 0xFF8A94A6, false);
            } else {
                boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
                if (hover) {
                    g.fill(x, y, x + CELL, y + CELL, 0x50FFFFFF);
                    hovered = e;
                }
                g.renderItem(e.icon(), x + 2, y + 2);
            }
        }
        if (shown.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("picker.action_scheduler.nothing"), width / 2, TOP + 20, 0xFF8A94A6);
        }
        if (hovered != null && !listMode()) {
            g.setTooltipForNextFrame(Component.literal(hovered.name() + "  §7" + hovered.value()), mouseX, mouseY);
        }
    }

    private Entry entryAt(double mx, double my) {
        int per = perRow();
        int rowH = listMode() ? 14 : CELL;
        if (mx < gridX || mx >= gridX + cols * CELL || my < TOP) return null;
        int row = (int) ((my - TOP) / rowH);
        if (row >= visibleRows()) return null;
        int col = listMode() ? 0 : (int) ((mx - gridX) / CELL);
        int i = (scrollRows + row) * per + col;
        return i >= 0 && i < shown.size() ? shown.get(i) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            Entry e = entryAt(event.x(), event.y());
            if (e != null) {
                pick(e.value());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int per = perRow();
        int totalRows = (shown.size() + per - 1) / per;
        int max = Math.max(0, totalRows - visibleRows());
        scrollRows = Math.max(0, Math.min(max, scrollRows - (int) Math.signum(vertical) * 3));
        return true;
    }

    private void pick(String value) {
        onPick.accept(value);
        onClose();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
