package com.ispepelitel.actionscheduler.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Read-only access to how many presses a key mapping collected since the game last consumed them.
 * The recorder needs it to catch taps that start and end between two ticks.
 */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int actionScheduler$getClickCount();
}
