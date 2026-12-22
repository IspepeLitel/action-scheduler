package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.runtime.WorldProbe;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Live player/world state for conditions, event hats and "look at point". Client thread only. */
final class MinecraftWorldProbe implements WorldProbe {
    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    @Override public boolean onGround() { LocalPlayer p = player(); return p != null && p.onGround(); }
    @Override public boolean inWater() { LocalPlayer p = player(); return p != null && p.isInWater(); }
    @Override public boolean sneaking() { LocalPlayer p = player(); return p != null && p.isCrouching(); }
    @Override public float health() { LocalPlayer p = player(); return p == null ? 20 : p.getHealth(); }
    @Override public int food() { LocalPlayer p = player(); return p == null ? 20 : p.getFoodData().getFoodLevel(); }

    @Override
    public String heldItemId() {
        LocalPlayer p = player();
        if (p == null) return "";
        ItemStack stack = p.getMainHandItem();
        if (stack.isEmpty()) return "";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    @Override
    public boolean hasItem(String item) {
        LocalPlayer p = player();
        if (p == null) return false;
        net.minecraft.world.entity.player.Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Filters.item(inv.getItem(i), item)) return true;
        }
        return false;
    }

    @Override
    public double nearestPlayerDistance() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) return Double.POSITIVE_INFINITY;
        double best = Double.POSITIVE_INFINITY;
        for (Player other : mc.level.players()) {
            if (other == self || other.isSpectator()) continue;
            best = Math.min(best, other.distanceTo(self));
        }
        return best;
    }

    @Override
    public boolean keyDown(String keyName) {
        Minecraft mc = Minecraft.getInstance();
        InputConstants.Key key = MinecraftInputSink.key(keyName);
        if (key == null) return false;
        if (key.getType() == InputConstants.Type.MOUSE) {
            return switch (key.getValue()) {
                case 0 -> mc.mouseHandler.isLeftPressed();
                case 1 -> mc.mouseHandler.isRightPressed();
                case 2 -> mc.mouseHandler.isMiddlePressed();
                default -> false;
            };
        }
        if (key.getType() != InputConstants.Type.KEYSYM) return false;
        return InputConstants.isKeyDown(mc.getWindow(), key.getValue());
    }

    @Override
    public double[] eyePosition() {
        LocalPlayer p = player();
        if (p == null) return null;
        Vec3 eye = p.getEyePosition();
        return new double[]{eye.x, eye.y, eye.z};
    }

    @Override
    public double[] position() {
        LocalPlayer p = player();
        return p == null ? null : new double[]{p.getX(), p.getY(), p.getZ()};
    }

    @Override
    public String lookingAtBlockId() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return "";
        return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(hit.getBlockPos()).getBlock()).toString();
    }

    @Override public float yaw() { LocalPlayer p = player(); return p == null ? 0 : p.getYRot(); }
    @Override public float pitch() { LocalPlayer p = player(); return p == null ? 0 : p.getXRot(); }

    // ---- added in 0.5.0 -------------------------------------------------------------

    @Override
    public boolean heldMatches(String item) {
        LocalPlayer p = player();
        return p != null && Filters.item(p.getMainHandItem(), item);
    }

    @Override
    public boolean lookingAtMatches(String block) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return false;
        return Filters.block(mc.level.getBlockState(hit.getBlockPos()), block);
    }

    @Override
    public int freeSlots() {
        LocalPlayer p = player();
        if (p == null) return 36;
        int free = 0;
        for (ItemStack s : p.getInventory().getNonEquipmentItems()) if (s.isEmpty()) free++;
        return free;
    }

    @Override
    public boolean containerOpen() {
        LocalPlayer p = player();
        return p != null && p.containerMenu != p.inventoryMenu;
    }

    /** Chests, trapped chests, barrels and shulker boxes the player can reach and see. */
    @Override
    public double[] nearestContainer(double radius) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return null;
        double r = Math.min(radius, 5.0);
        Vec3 eye = p.getEyePosition();
        net.minecraft.core.BlockPos c = p.blockPosition();
        int ri = (int) Math.ceil(r) + 1;
        double best = Double.MAX_VALUE;
        double[] out = null;
        for (net.minecraft.core.BlockPos pos : net.minecraft.core.BlockPos.betweenClosed(c.offset(-ri, -ri, -ri), c.offset(ri, ri, ri))) {
            net.minecraft.world.level.block.entity.BlockEntity be = mc.level.getBlockEntity(pos);
            if (!(be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                    || be instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity
                    || be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity)) continue;
            Vec3 center = Vec3.atCenterOf(pos);
            double d = center.distanceTo(eye);
            if (d > r || d >= best) continue;
            net.minecraft.world.phys.BlockHitResult hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, center,
                    net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)) continue;
            best = d;
            out = new double[]{center.x, center.y, center.z};
        }
        return out;
    }

    @Override
    public double[] nearestEntity(String filter, double radius) {
        return nearest(filter, radius, true);
    }

    @Override
    public double[] nearestMobToHit(String filter, double radius) {
        return nearest(filter, radius, false);
    }

    private double[] nearest(String filter, double radius, boolean players) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return null;
        double r = Math.min(radius, 32.0);
        Vec3 eye = p.getEyePosition();
        net.minecraft.world.phys.AABB area = p.getBoundingBox().inflate(r);
        double best = Double.MAX_VALUE;
        net.minecraft.world.entity.Entity target = null;
        for (net.minecraft.world.entity.LivingEntity e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area,
                e -> e != p && !e.isSpectator() && !e.isInvisible())) {
            if (!players && e instanceof net.minecraft.world.entity.player.Player) continue;
            if (!Filters.entity(e, filter)) continue;
            double d = Math.sqrt(e.getBoundingBox().distanceToSqr(eye));
            if (d > r || d >= best || !p.hasLineOfSight(e)) continue;
            best = d;
            target = e;
        }
        if (target == null) return null;
        Vec3 aim = target.getBoundingBox().getCenter();
        return new double[]{target.getId(), aim.x, aim.y, aim.z, best};
    }

    @Override
    public int crosshairEntityId() {
        net.minecraft.world.entity.Entity e = Minecraft.getInstance().crosshairPickEntity;
        return e == null ? -1 : e.getId();
    }

    @Override
    public float attackStrength() {
        LocalPlayer p = player();
        return p == null ? 0f : p.getAttackStrengthScale(0.5f);
    }

    @Override
    public boolean allowed(String feature) {
        return ServerPolicy.allowed(feature);
    }

    @Override
    public boolean offhandMatches(String item) {
        LocalPlayer p = player();
        return p != null && Filters.item(p.getOffhandItem(), item);
    }
}
