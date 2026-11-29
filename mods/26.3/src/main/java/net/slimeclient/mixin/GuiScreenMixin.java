package net.slimeclient.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.slimeclient.gui.SlimeTitleScreen;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every time the game opens the vanilla title screen, show the Slime menu instead (26.2: screens live in Gui). */
@Mixin(Gui.class)
public class GuiScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void slime$menu(Screen screen, CallbackInfo ci) {
        if (screen instanceof TitleScreen && ModuleManager.SLIME_MENU != null && ModuleManager.SLIME_MENU.isEnabled()) {
            ((Gui) (Object) this).setScreen(new SlimeTitleScreen());
            ci.cancel();
        }
    }
}