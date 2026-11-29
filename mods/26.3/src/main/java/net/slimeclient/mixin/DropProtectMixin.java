package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drop Protection (2.25): Q on a protected item in the hotbar does nothing. */
@Mixin(MultiPlayerGameMode.class)
public class DropProtectMixin {
    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void slime$protect(LocalPlayer player, boolean fullStack, CallbackInfo ci) {
        if (ModuleManager.DROP_PROTECT != null && ModuleManager.DROP_PROTECT.blockHotbarDrop()) ci.cancel();
    }
}
