package net.slimeclient.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Replay (2.26, 26.3): the recorded swing, set on an actor that's never ticked. */
@Mixin(LivingEntity.SwingState.class)
public interface ReplaySwingStateAccess {
    @Accessor("oldAnimation")
    void slime$setOld(float value);

    @Accessor("animation")
    void slime$setAnim(float value);
}
