package net.slimeclient.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Replay (2.26, 26.3): the arm swing is kept in a SwingState of its own. */
@Mixin(LivingEntity.class)
public interface ReplaySwingAccess {
    @Accessor("swingState")
    LivingEntity.SwingState slime$swingState();
}
