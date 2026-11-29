package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.replay.ReplayRecorder;
import net.slimeclient.util.Render2D;

/**
 * Replay (2.26): F7 starts and stops recording what happens around you; J lists your replays and opens the replay
 * editor (timeline, free / follow / first-person / top-down camera, camera paths). While recording, a small REC badge
 * shows on the HUD (move it in the HUD editor).
 */
public final class ReplayModule extends HudModule {
    public final Setting.Choice length = add(new Setting.Choice("Max Length", "5 min", "1 min", "2 min", "5 min", "10 min"));
    public final Setting.Choice area = add(new Setting.Choice("Recorded Area", "48 blocks", "32 blocks", "48 blocks", "64 blocks"));

    public ReplayModule() {
        super("Replay", "F7 records what happens around you, J opens your replays – watch them again with a free camera, from above or along a camera path.", true, 0.5f, 0.06f);
    }

    public int maxMinutes() {
        return Integer.parseInt(length.get().split(" ")[0]);
    }

    public int radius() {
        return Integer.parseInt(area.get().split(" ")[0]);
    }

    @Override
    public void onTick() {
        ReplayRecorder.tick(mc);
    }

    @Override
    public void onDisable() {
        if (ReplayRecorder.recording()) ReplayRecorder.stop(mc);
    }

    @Override
    public float width() {
        return Render2D.width("REC 00:00 / 10:00") + 22;
    }

    @Override
    public float height() {
        return 14;
    }

    @Override
    public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
        if (!editing && !ReplayRecorder.recording()) return;
        super.render(ctx, sw, sh, editing);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        panel(ctx, width(), height());
        float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 250.0);
        Render2D.roundRect(ctx, 5, 4, 6, 6, 3, Render2D.alpha(0xFFFF4D5A, pulse));
        int secs = editing && !ReplayRecorder.recording() ? 83 : ReplayRecorder.seconds();
        int max = ReplayRecorder.recording() ? ReplayRecorder.maxSeconds() : maxMinutes() * 60;
        String t = String.format("REC %d:%02d / %d:%02d", secs / 60, secs % 60, max / 60, max % 60);
        Render2D.text(ctx, t, 15, 3, valueColor(0), 1, true);
    }
}
