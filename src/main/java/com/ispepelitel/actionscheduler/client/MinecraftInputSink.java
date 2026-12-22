package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.runtime.InputSink;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Feeds runner output into Minecraft: keys through {@link KeyMapping} (exactly what a real key
 * press does), camera through the player's rotation.
 *
 * <p>Rotation is applied at the END of a client tick and leaves {@code yRotO}/{@code xRotO}
 * alone, so the renderer interpolates smoothly from the old to the new angle during the next tick.</p>
 */
public final class MinecraftInputSink implements InputSink {
    private double pendingYaw;
    private double pendingPitch;
    private double lookYaw = Double.NaN;
    private double lookPitch = Double.NaN;

    @Override
    public void press(String keyName, boolean click) {
        InputConstants.Key key = key(keyName);
        if (key == null) return;
        setState(key, true);
        if (click) KeyMapping.click(key);
    }

    @Override
    public void release(String keyName) {
        InputConstants.Key key = key(keyName);
        if (key == null) return;
        setState(key, false);
    }

    @Override
    public void turn(double yawDegrees, double pitchDegrees) {
        pendingYaw += yawDegrees;
        pendingPitch += pitchDegrees;
    }

    @Override
    public void look(double yawDegrees, double pitchDegrees) {
        if (!Double.isNaN(yawDegrees)) lookYaw = yawDegrees;
        if (!Double.isNaN(pitchDegrees)) lookPitch = pitchDegrees;
        // an absolute look replaces relative turns queued earlier in the same tick
        pendingYaw = 0;
        pendingPitch = 0;
    }

    private static String sayText;
    private static int sayTicks;

    /** Text of the current "Say" block, or null. */
    static String sayText() { return sayTicks > 0 ? sayText : null; }

    @Override
    public void say(String text, int ticks) {
        sayText = text;
        sayTicks = ticks;
    }

    @Override
    public void selectSlot(int slot) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || slot < 0 || slot > 8) return;
        player.getInventory().setSelectedSlot(slot);
    }

    /**
     * Moves the best matching inventory item into hotbar slot {@code slot} with the vanilla
     * "number key over a slot" swap, then selects that slot. Only works while no other
     * container (chest, furnace...) is open, exactly like the real key.
     */
    @Override
    public void takeItem(String item, int slot) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || slot < 0 || slot > 8) return;
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        if (!matchesSlot(inv, slot, item)) {
            int best = -1;
            int bestScore = 0;
            for (int i = 0; i < 36; i++) { // 0..8 hotbar, 9..35 main inventory
                net.minecraft.world.item.ItemStack stack = inv.getItem(i);
                if (stack.isEmpty() || i == slot) continue;
                int score = item != null && item.strip().startsWith("#")
                        ? (Filters.item(stack, item) ? 2 : 0) // a tag: any item in it
                        : com.ispepelitel.actionscheduler.runtime.ItemMatch.score(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), item);
                if (score > bestScore) {
                    best = i;
                    bestScore = score;
                }
            }
            if (best < 0 || player.containerMenu != player.inventoryMenu) {
                inv.setSelectedSlot(slot);
                return;
            }
            int menuSlot = best < 9 ? 36 + best : best; // inventory menu: 9..35 main, 36..44 hotbar
            mc.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, menuSlot, slot,
                    net.minecraft.world.inventory.ClickType.SWAP, player);
        }
        inv.setSelectedSlot(slot);
    }

    private static boolean matchesSlot(net.minecraft.world.entity.player.Inventory inv, int slot, String item) {
        net.minecraft.world.item.ItemStack stack = inv.getItem(slot);
        if (stack.isEmpty()) return false;
        if (item != null && item.strip().startsWith("#")) return Filters.item(stack, item);
        return com.ispepelitel.actionscheduler.runtime.ItemMatch.score(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), item) == 2
                || com.ispepelitel.actionscheduler.runtime.ItemMatch.matches(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), item);
    }

    /** Applies queued camera changes. Call once per tick, after the player has ticked. */
    public void applyCamera(LocalPlayer player) {
        if (sayTicks > 0) sayTicks--;
        boolean any = pendingYaw != 0 || pendingPitch != 0 || !Double.isNaN(lookYaw) || !Double.isNaN(lookPitch);
        if (player != null && any) {
            float yaw = player.getYRot();
            float pitch = player.getXRot();
            if (!Double.isNaN(lookYaw)) yaw = yaw + Mth.wrapDegrees((float) lookYaw - yaw);
            if (!Double.isNaN(lookPitch)) pitch = (float) lookPitch;
            yaw += (float) pendingYaw;
            pitch = Mth.clamp(pitch + (float) pendingPitch, -90.0F, 90.0F);
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
        pendingYaw = 0;
        pendingPitch = 0;
        lookYaw = Double.NaN;
        lookPitch = Double.NaN;
    }

    /**
     * Puts every mapping bound to the key into the wanted state.
     *
     * <p>Not {@link KeyMapping#set}: sneak, sprint, attack and use are toggle mappings, and with
     * the "toggle" options on, {@code setDown(true)} flips them while {@code setDown(false)} is
     * ignored, so a scripted press would never be released.</p>
     */
    @Override
    public void sendChat(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || text == null || text.isBlank()) return;
        // servers kick for characters chat cannot contain (§, control characters)
        String t = net.minecraft.util.StringUtil.filterText(text).strip();
        if (t.isEmpty()) return;
        if (t.length() > 256) t = t.substring(0, 256);
        lastSentChat = t;
        lastSentChatAt = System.currentTimeMillis();
        if (t.startsWith("/")) mc.getConnection().sendCommand(t.substring(1));
        else mc.getConnection().sendChat(t);
    }

    @Override
    public void walk(boolean forward, boolean sneak, boolean jump) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null) return;
        setMapping(mc.options.keyUp, forward);
        setMapping(mc.options.keyShift, sneak);
        setMapping(mc.options.keyJump, jump);
    }

    /** Puts one mapping into the given state; works for toggle (sneak/sprint) mappings too. */
    private static void setMapping(KeyMapping m, boolean down) {
        if (m.isDown() == down) return;
        m.setDown(down);
        if (m.isDown() != down) m.setDown(true); // a toggle mapping flips on setDown(true)
    }

    static void setState(InputConstants.Key key, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            KeyMapping.set(key, down);
            return;
        }
        String name = key.getName();
        for (KeyMapping m : mc.options.keyMappings) {
            if (!name.equals(m.saveString())) continue;
            m.setDown(down);
            if (m.isDown() != down) m.setDown(true); // a toggle mapping flips on setDown(true)
        }
    }

    public static InputConstants.Key key(String name) {
        if (name == null || name.isEmpty()) return null;
        try {
            InputConstants.Key key = InputConstants.getKey(name);
            return key == InputConstants.UNKNOWN ? null : key;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- added in 0.5.0 -------------------------------------------------------------

    private static boolean containerExpected;
    /** The container the script expects has actually been seen open. */
    private static boolean containerSeenOpen;
    private static volatile String lastSentChat;
    private static volatile long lastSentChatAt;

    /** True if a chat line is most likely the echo of a message this mod just sent. */
    static boolean isOwnEcho(String line) {
        String sent = lastSentChat;
        return sent != null && line != null && System.currentTimeMillis() - lastSentChatAt < 5000 && line.contains(sent);
    }

    /**
     * Called every tick: once the script's container has been open and the player is back in the
     * inventory (closed by hand, by Esc or by the server), the script no longer owns any screen.
     */
    static void trackContainer(LocalPlayer player) {
        if (!containerExpected || player == null) return;
        if (player.containerMenu != player.inventoryMenu) containerSeenOpen = true;
        else if (containerSeenOpen) {
            containerExpected = false;
            containerSeenOpen = false;
        }
    }

    /** Plain storage menus that "Put / Take items" may work in. */
    private static boolean storageMenu(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return menu instanceof net.minecraft.world.inventory.ChestMenu
                || menu instanceof net.minecraft.world.inventory.ShulkerBoxMenu
                || menu instanceof net.minecraft.world.inventory.HopperMenu
                || menu instanceof net.minecraft.world.inventory.DispenserMenu;
    }

    /** True while a container screen the script opened itself is (about to be) open. */
    static boolean containerExpected() { return containerExpected; }

    @Override
    public void expectContainer(boolean expect) {
        containerExpected = expect;
        containerSeenOpen = false;
    }

    @Override
    public String actionKey(String action) {
        Minecraft mc = Minecraft.getInstance();
        KeyMapping m = "attack".equals(action) ? mc.options.keyAttack : mc.options.keyUse;
        String name = m.saveString();
        return name == null || name.isEmpty() || m.isUnbound()
                ? ("attack".equals(action) ? "key.mouse.left" : "key.mouse.right") : name;
    }

    @Override
    public boolean transferOne(String filter, boolean intoContainer, boolean keepHotbar) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || player.containerMenu == player.inventoryMenu) return false;
        net.minecraft.world.inventory.AbstractContainerMenu menu = player.containerMenu;
        if (!storageMenu(menu)) return false; // never shift-click in furnaces, trades, crafting...
        for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            boolean playerSlot = slot.container instanceof net.minecraft.world.entity.player.Inventory;
            if (playerSlot != intoContainer) continue; // the side we take from
            if (!slot.hasItem() || !slot.mayPickup(player)) continue;
            if (playerSlot && (slot.getContainerSlot() >= 36 || (keepHotbar && slot.getContainerSlot() < 9))) continue;
            net.minecraft.world.item.ItemStack stack = slot.getItem();
            if (!Filters.item(stack, filter)) continue;
            // look before clicking: one real click per call, never a burst of clicks that move nothing
            if (!roomFor(menu, stack, !playerSlot)) continue;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0,
                    net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
            return true;
        }
        return false;
    }

    /** True if the other side ({@code toPlayer}: the player's inventory) has room for at least one of the stack. */
    private static boolean roomFor(net.minecraft.world.inventory.AbstractContainerMenu menu,
                                   net.minecraft.world.item.ItemStack stack, boolean toPlayer) {
        for (net.minecraft.world.inventory.Slot s : menu.slots) {
            boolean playerSlot = s.container instanceof net.minecraft.world.entity.player.Inventory;
            if (playerSlot != toPlayer) continue;
            if (playerSlot && s.getContainerSlot() >= 36) continue; // armour and offhand
            if (!s.mayPlace(stack)) continue;
            net.minecraft.world.item.ItemStack in = s.getItem();
            if (in.isEmpty()) return true;
            if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(in, stack)
                    && in.getCount() < Math.min(in.getMaxStackSize(), s.getMaxStackSize(in))) return true;
        }
        return false;
    }

    @Override
    public void closeContainer() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu != player.inventoryMenu) player.closeContainer();
        containerExpected = false;
    }

    @Override
    public boolean equipOffhand(String filter) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || player.containerMenu != player.inventoryMenu) return false;
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            if (!Filters.item(inv.getItem(i), filter)) continue;
            int menuSlot = i < 9 ? 36 + i : i; // inventory menu: 9..35 main, 36..44 hotbar
            // button 40 = the offhand, exactly what the "swap offhand" key does over a slot
            mc.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, menuSlot, 40,
                    net.minecraft.world.inventory.ClickType.SWAP, player);
            return true;
        }
        return false;
    }
}
