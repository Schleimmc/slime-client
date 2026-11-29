package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.slimeclient.replay.ReplayPlayer;
import net.slimeclient.replay.ReplayRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replay (2.26): block changes go into the recording; the replay's actors are moved by the replay, never ticked. */
@Mixin(ClientLevel.class)
public class ReplayLevelMixin {
    @Inject(method = "setBlock", at = @At("HEAD"))
    private void slime$record(BlockPos pos, BlockState state, int flags, int recursion, CallbackInfoReturnable<Boolean> cir) {
        if (ReplayRecorder.recording()) ReplayRecorder.onBlock((ClientLevel) (Object) this, pos, state);
    }

    /** Changes from the server (they skip the override above). */
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void slime$recordServer(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        if (ReplayRecorder.recording()) ReplayRecorder.onBlock((ClientLevel) (Object) this, pos, state);
    }

    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void slime$ghost(Entity e, CallbackInfo ci) {
        if (ReplayPlayer.isGhost(e)) ci.cancel();
    }
}
