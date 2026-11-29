package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class InGameOverlayRendererMixin {
    @Inject(method = "renderFire", at = @At("HEAD"))
    private static void slime$lowFirePush(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.pushPose();
        if (ModuleManager.LOW_FIRE.isEnabled()) matrices.translate(0, -ModuleManager.LOW_FIRE.height.get(), 0);
    }

    @Inject(method = "renderFire", at = @At("RETURN"))
    private static void slime$lowFirePop(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.popPose();
    }
}