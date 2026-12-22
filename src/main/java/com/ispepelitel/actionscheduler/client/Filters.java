package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.runtime.ItemMatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/**
 * Matching of the text typed into item / block / mob fields. The same rules everywhere:
 * an id ("minecraft:cobblestone", or just "cobblestone"), part of an id ("pickaxe"),
 * or a tag starting with "#" ("#minecraft:logs"). Ids and tags do not depend on the game language.
 */
final class Filters {
    private Filters() { }

    static boolean item(ItemStack stack, String filter) {
        if (stack == null || stack.isEmpty()) return false;
        String f = filter == null ? "" : filter.strip();
        if (f.isEmpty()) return true;
        if (f.startsWith("#")) {
            Identifier id = Identifier.tryParse(f.substring(1).toLowerCase(Locale.ROOT));
            return id != null && stack.is(TagKey.create(Registries.ITEM, id));
        }
        return ItemMatch.matches(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), f);
    }

    static boolean block(BlockState state, String filter) {
        if (state == null || state.isAir()) return false;
        String f = filter == null ? "" : filter.strip();
        if (f.isEmpty()) return true;
        if (f.startsWith("#")) {
            Identifier id = Identifier.tryParse(f.substring(1).toLowerCase(Locale.ROOT));
            return id != null && state.is(TagKey.create(Registries.BLOCK, id));
        }
        return ItemMatch.matches(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), f);
    }

    /** "hostile", "animal", "player", "any", an entity id ("zombie") or an entity tag ("#minecraft:undead"). */
    static boolean entity(Entity e, String filter) {
        if (!(e instanceof LivingEntity living) || !living.isAlive() || e instanceof ArmorStand) return false;
        String f = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        switch (f) {
            case "", "any", "все", "любой" -> { return true; }
            case "hostile", "monster", "враждебный", "монстр" -> { return e instanceof Enemy; }
            case "animal", "животное" -> { return e instanceof Animal; }
            case "player", "игрок" -> { return e instanceof Player; }
            default -> { }
        }
        if (f.startsWith("#")) {
            Identifier id = Identifier.tryParse(f.substring(1));
            return id != null && e.getType().is(TagKey.create(Registries.ENTITY_TYPE, id));
        }
        return ItemMatch.matches(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), f);
    }
}
