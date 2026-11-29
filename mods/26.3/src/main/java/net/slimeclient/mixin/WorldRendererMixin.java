package net.slimeclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.ARGB;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Block Outline: recolours the selection box. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
    // ordinal 0 is the dark backing line of the high-contrast outline; ordinal 1 is the outline itself
    @ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V"),
            index = 4)
    private int slime$color(int vanilla) {
        if (!ModuleManager.BLOCK_OUTLINE.isEnabled()) return vanilla;
        float[] c = ModuleManager.BLOCK_OUTLINE.rgba();
        return ARGB.colorFromFloat(c[3], c[0], c[1], c[2]);
    }
}