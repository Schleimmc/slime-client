package net.slimeclient.replay;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/**
 * The replay editor: a timeline to scrub, play / pause and speed, the camera (follow a player, their eyes, free
 * flight, from above, a camera path of keyframes) and the keyframes on the timeline. H hides everything for a clean
 * view; Esc leaves the replay.
 */
public final class ReplayScreen extends Screen {
    private static final float[] SPEEDS = {0.25f, 0.5f, 1, 2, 4};
    private static final String[] SPEED_NAMES = {"¼×", "½×", "1×", "2×", "4×"};

    private final Anim open = new Anim(0, 10);
    private boolean hidden, scrubbing, looking;
    private double lastX, lastY;
    private final List<float[]> boxes = new ArrayList<>();
    private float barX, barW, barY;

    public ReplayScreen() {
        super(Component.literal("Replay"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    boolean typing() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
    }

    private void box(float x, float y, float w, float h, int action, int arg) {
        boxes.add(new float[]{x, y, w, h, action, arg});
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    /** A chip: returns its width. */
    private float chip(GuiGraphicsExtractor ctx, String label, float x, float y, boolean on, int mouseX, int mouseY, float a, int action, int arg) {
        float w = width(label) * 0.85f + 12;
        boolean hover = in(mouseX, mouseY, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(on ? ACCENT : hover ? 0x40FFFFFF : 0x1EFFFFFF, a));
        centeredText(ctx, label, x + w / 2, y + 4, alpha(on ? 0xFF06210A : TEXT, a), 0.85f, false);
        box(x, y, w, 15, action, arg);
        return w;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        boxes.clear();
        ReplayData d = ReplayPlayer.data;
        if (d == null) return;
        float p = Anim.easeOutCubic(Math.min(1, open.to(hidden ? 0 : 1)));
        if (p < 0.02f) {
            if (!net.slimeclient.util.ClipRecorder.recording()) text(ctx, "H – show the controls", 8, height - 14, alpha(0xFFFFFFFF, 0.5f), 1, true);
            return;
        }
        // top left: what this is
        float ix = 10, iy = 10 - (1 - p) * 60;
        String title = "SLIME REPLAY";
        String when = new SimpleDateFormat("d MMM yyyy, HH:mm").format(new Date(d.date)) + (d.server.isEmpty() ? "" : " · " + d.server);
        float iw = Math.max(width(when) * 0.8f, width(title) * 1.1f) + 24;
        glass(ctx, ix, iy, iw, 36, 9, p, true);
        roundRect(ctx, ix + 10, iy + 10, 6, 6, 3, alpha(0xFFFF4D5A, p * (0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 300.0))));
        text(ctx, title, ix + 20, iy + 8, alpha(ACCENT, p), 1.1f, true);
        text(ctx, when, ix + 10, iy + 22, alpha(SUBTEXT, p), 0.8f, false);
        // 2.26.2: record the replay as a clip (C) – it can be cut and shared in the launcher → Clips
        chip(ctx, net.slimeclient.util.ClipRecorder.recording() ? "■ Stop clip (C)" : "● Record clip (C)", ix + iw + 6, iy + 10, net.slimeclient.util.ClipRecorder.recording(), mouseX, mouseY, p, 6, 3);

        // the bottom panel
        float w = width - 20, x = 10, h = 54, y = height - h - 8 + (1 - p) * 80;
        glass(ctx, x, y, w, h, 10, p, true);
        // play / pause
        float pbx = x + 10, pby = y + 7;
        boolean hp = in(mouseX, mouseY, pbx, pby, 18, 18);
        roundRect(ctx, pbx, pby, 18, 18, 9, alpha(hp ? ACCENT : ACCENT_DARK, p));
        if (ReplayPlayer.playing) {
            roundRect(ctx, pbx + 5.5f, pby + 5, 2.5f, 8, 1, alpha(0xFF06210A, p));
            roundRect(ctx, pbx + 10, pby + 5, 2.5f, 8, 1, alpha(0xFF06210A, p));
        } else {
            for (int i = 0; i < 8; i++) roundRect(ctx, pbx + 6.5f + i * 0.75f, pby + 5 + i * 0.5f, 1, 8 - i, 0, alpha(0xFF06210A, p));
        }
        box(pbx, pby, 18, 18, 0, 0);
        String t = ReplayRecorder.time((int) ReplayPlayer.time) + " / " + ReplayRecorder.time(d.ticks());
        text(ctx, t, pbx + 24, pby + 5, alpha(TEXT, p), 0.9f, true);
        // the timeline
        barX = pbx + 24 + width("00:00 / 00:00") * 0.9f + 10;
        barW = x + w - 12 - barX;
        barY = pby + 7;
        float frac = d.ticks() <= 1 ? 0 : (float) (ReplayPlayer.time / (d.ticks() - 1));
        boolean hb = in(mouseX, mouseY, barX, barY - 5, barW, 14);
        roundRect(ctx, barX, barY, barW, 4, 2, alpha(0x33FFFFFF, p));
        roundRect(ctx, barX, barY, Math.max(4, barW * frac), 4, 2, alpha(ACCENT, p));
        // block changes as faint ticks, keyframes as gold diamonds
        int last = -1;
        for (int[] c : d.changes) {
            int px = (int) (barX + barW * c[0] / (float) Math.max(1, d.ticks() - 1));
            if (px == last) continue;
            last = px;
            roundRect(ctx, px, barY + 5, 1, 2, 0, alpha(0x55FFFFFF, p));
        }
        for (int i = 0; i < ReplayPlayer.keys.size(); i++) {
            double[] k = ReplayPlayer.keys.get(i);
            float kx = barX + barW * (float) (k[0] / Math.max(1, d.ticks() - 1));
            boolean hk = in(mouseX, mouseY, kx - 4, barY - 4, 8, 12);
            roundRect(ctx, kx - (hk ? 3.5f : 2.5f), barY - (hk ? 2.5f : 1.5f), hk ? 7 : 5, hk ? 9 : 7, 1.5f, alpha(0xFFFFC94D, p));
            box(kx - 4, barY - 4, 8, 12, 5, i);
        }
        float hx = barX + barW * frac;
        roundRect(ctx, hx - (hb || scrubbing ? 5 : 4), barY - (hb || scrubbing ? 3 : 2), hb || scrubbing ? 10 : 8, hb || scrubbing ? 10 : 8, 5, alpha(0xFFFFFFFF, p));
        box(barX, barY - 5, barW, 14, 1, 0);

        // row 2: speed · camera · target · keyframes · exit
        float cy = y + 31, cx = x + 10;
        for (int i = 0; i < SPEEDS.length; i++) cx += chip(ctx, SPEED_NAMES[i], cx, cy, ReplayPlayer.speed == SPEEDS[i], mouseX, mouseY, p, 2, i) + 3;
        cx += 8;
        roundRect(ctx, cx - 5, cy + 2, 1, 11, 0, alpha(0x33FFFFFF, p));
        for (ReplayPlayer.Cam c : ReplayPlayer.Cam.values()) cx += chip(ctx, c.label, cx, cy, ReplayPlayer.cam == c, mouseX, mouseY, p, 3, c.ordinal()) + 3;
        if (ReplayPlayer.cam == ReplayPlayer.Cam.FOLLOW || ReplayPlayer.cam == ReplayPlayer.Cam.POV || ReplayPlayer.cam == ReplayPlayer.Cam.TOP) {
            cx += 8;
            cx += chip(ctx, "◉ " + ReplayPlayer.targetName(), cx, cy, false, mouseX, mouseY, p, 4, 0) + 3;
        }
        // right side
        String[] right = {"Exit", ReplayPlayer.keys.isEmpty() ? null : "Clear keys", "+ Keyframe"};
        float rx = x + w - 10;
        for (int i = 0; i < right.length; i++) {
            if (right[i] == null) continue;
            float cw = width(right[i]) * 0.85f + 12;
            rx -= cw;
            if (rx < cx + 4) break;
            chip(ctx, right[i], rx, cy, false, mouseX, mouseY, p, 6, i);
            rx -= 3;
        }
        // hints
        String hint = switch (ReplayPlayer.cam) {
            case FREE -> "WASD fly · Space/Shift up/down · drag to look · scroll = speed";
            case FOLLOW -> "drag to circle around · scroll = distance · T = next player";
            case POV -> "through their eyes · T = next player";
            case TOP -> "drag to turn · scroll = height · T = next player";
            case PATH -> ReplayPlayer.keys.size() < 2 ? "fly to a spot, K = keyframe – two or more make a path" : "the camera follows your keyframes · right-click a key to delete it";
        };
        text(ctx, hint + "   ·   P play/pause · ←/→ 5 s · C clip · H hide · Esc leave", x + 4, y - 11, alpha(0xCCFFFFFF, p), 0.7f, true);
    }

    private void seekTo(double mx) {
        ReplayData d = ReplayPlayer.data;
        if (d == null || barW <= 0) return;
        double f = Math.max(0, Math.min(1, (mx - barX) / barW));
        ReplayPlayer.seek(f * (d.ticks() - 1));
    }

    private void togglePlay() {
        ReplayData d = ReplayPlayer.data;
        if (d == null) return;
        if (!ReplayPlayer.playing && ReplayPlayer.time >= d.ticks() - 1) ReplayPlayer.seek(0);
        ReplayPlayer.playing = !ReplayPlayer.playing;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (!hidden) {
            for (int i = boxes.size() - 1; i >= 0; i--) {
                float[] b = boxes.get(i);
                if (!in(mx, my, b[0], b[1], b[2], b[3])) continue;
                int arg = (int) b[5];
                switch ((int) b[4]) {
                    case 0 -> togglePlay();
                    case 1 -> {
                        scrubbing = true;
                        seekTo(mx);
                    }
                    case 2 -> ReplayPlayer.speed = SPEEDS[arg];
                    case 3 -> ReplayPlayer.setCam(ReplayPlayer.Cam.values()[arg]);
                    case 4 -> ReplayPlayer.nextTarget();
                    case 5 -> {
                        if (net.slimeclient.util.Mouse.btn(event.button()) == 1) ReplayPlayer.removeKey(arg);
                        else ReplayPlayer.seek(ReplayPlayer.keys.get(arg)[0]);
                    }
                    case 6 -> {
                        if (arg == 0) onClose();
                        else if (arg == 1) ReplayPlayer.clearKeys();
                        else if (arg == 3) toggleClip();
                        else ReplayPlayer.addKey();
                    }
                    default -> {}
                }
                if ((int) b[4] != 1) UiSound.play(UiSound.Kind.CLICK);
                return true;
            }
        }
        looking = true;
        lastX = mx;
        lastY = my;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrubbing) {
            seekTo(event.x());
            return true;
        }
        if (looking) {
            ReplayPlayer.look(event.x() - lastX, event.y() - lastY);
            lastX = event.x();
            lastY = event.y();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrubbing = false;
        looking = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        ReplayPlayer.scroll(vertical);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int k = event.key();
        boolean flying = ReplayPlayer.cam == ReplayPlayer.Cam.FREE || ReplayPlayer.cam == ReplayPlayer.Cam.PATH && ReplayPlayer.keys.size() < 2;
        switch (k) {
            case InputConstants.KEY_H -> hidden = !hidden;
            case InputConstants.KEY_P -> togglePlay();
            case InputConstants.KEY_SPACE -> {
                if (!flying) togglePlay();
            }
            case InputConstants.KEY_LEFT -> ReplayPlayer.seek(ReplayPlayer.time - 100);
            case InputConstants.KEY_RIGHT -> ReplayPlayer.seek(ReplayPlayer.time + 100);
            case InputConstants.KEY_K -> ReplayPlayer.addKey();
            case InputConstants.KEY_C -> toggleClip();
            case InputConstants.KEY_T -> ReplayPlayer.nextTarget();
            case InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5 -> ReplayPlayer.setCam(ReplayPlayer.Cam.values()[k - InputConstants.KEY_1]);
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** Dev test: the controls hidden / shown. */
    public void devHide(boolean on) {
        hidden = on;
    }

    /**
     * ● Clip / C: records the replay as a clip – the controls hide so the video is clean, the replay plays; C (or the
     * button after H) stops it and it is saved for the launcher's Clips page, where it can be cut and shared.
     */
    private void toggleClip() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (net.slimeclient.util.ClipRecorder.recording()) {
            net.slimeclient.util.ClipRecorder.stopManual(mc);
            hidden = false;
            return;
        }
        if (!ReplayPlayer.playing) togglePlay();
        hidden = true;
        net.slimeclient.util.ClipRecorder.startManual("Replay");
    }

    @Override
    public void onClose() {
        if (net.slimeclient.util.ClipRecorder.recording()) net.slimeclient.util.ClipRecorder.stopManual(net.minecraft.client.Minecraft.getInstance());
        ReplayPlayer.exit();
    }
}
