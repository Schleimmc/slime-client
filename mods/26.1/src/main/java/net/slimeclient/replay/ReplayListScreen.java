package net.slimeclient.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.slimeclient.util.UiSound;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/** The replays you recorded (key J): watch one, delete one, open the folder. */
public final class ReplayListScreen extends Screen {
    private final Screen parent;
    private final List<Entry> entries = new ArrayList<>();
    private float scroll;
    private int confirmDelete = -1;
    private final List<float[]> boxes = new ArrayList<>();

    private record Entry(File file, String server, long date, int ticks, long size) {}

    public ReplayListScreen(Screen parent) {
        super(Component.literal("Replays"));
        this.parent = parent;
    }

    public static File dir() {
        return new File(Minecraft.getInstance().gameDirectory, "replays");
    }

    @Override
    protected void init() {
        entries.clear();
        File[] files = dir().listFiles((d, n) -> n.endsWith(".slreplay"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (File f : files) {
            try {
                ReplayData h = ReplayData.header(f);
                entries.add(new Entry(f, h.server, h.date, h.ticks(), f.length()));
            } catch (Exception e) {
                entries.add(new Entry(f, "can't be read", f.lastModified(), 0, f.length()));
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        roundRect(ctx, 0, 0, width, height, 0, 0xC00B100D);
    }

    private float pw() {
        return Math.min(420, width - 40);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        boxes.clear();
        float w = pw(), x = (width - w) / 2, y = 24, h = height - 48;
        glass(ctx, x, y, w, h, 12, 1, true);
        text(ctx, "REPLAYS", x + 16, y + 14, ACCENT, 1.3f, true);
        text(ctx, Minecraft.getInstance().level != null ? "Watching a replay leaves this world – it opens in a replay world of its own"
                : "F7 records in game · watch them here", x + 16, y + 30, SUBTEXT, 0.8f, false);
        float listTop = y + 48, listBottom = y + h - 36;
        if (entries.isEmpty()) {
            centeredText(ctx, "No replays yet", x + w / 2, listTop + 40, TEXT, 1.1f, true);
            centeredText(ctx, "Turn on the Replay module and press F7 in game to record one.", x + w / 2, listTop + 58, SUBTEXT, 0.85f, false);
        }
        ctx.enableScissor((int) x, (int) listTop, (int) (x + w), (int) listBottom);
        float ry = listTop - scroll;
        SimpleDateFormat fmt = new SimpleDateFormat("d MMM yyyy, HH:mm");
        for (int i = 0; i < entries.size(); i++, ry += 40) {
            if (ry + 36 < listTop || ry > listBottom) continue;
            Entry e = entries.get(i);
            boolean hover = mouseX >= x + 10 && mouseX <= x + w - 10 && mouseY >= ry && mouseY <= ry + 36 && mouseY >= listTop && mouseY <= listBottom;
            roundRect(ctx, x + 10, ry, w - 20, 36, 8, hover ? 0x30FFFFFF : 0x16FFFFFF);
            // a little film icon
            roundRect(ctx, x + 18, ry + 9, 18, 18, 4, alpha(ACCENT, 0.25f));
            roundRect(ctx, x + 24, ry + 13, 8, 10, 1, ACCENT);
            text(ctx, fmt.format(new Date(e.date)), x + 44, ry + 7, TEXT, 1, true);
            String sub = (e.server.isEmpty() ? "" : e.server + " · ") + ReplayRecorder.time(e.ticks) + " · " + Math.max(1, e.size / 1024) + " KB";
            text(ctx, sub, x + 44, ry + 20, SUBTEXT, 0.8f, false);
            float bx = x + w - 92, by = ry + 9;
            boolean hw = in(mouseX, mouseY, bx, by, 52, 18);
            roundRect(ctx, bx, by, 52, 18, 6, hw ? ACCENT : ACCENT_DARK);
            centeredText(ctx, "▶ Watch", bx + 26, by + 5, 0xFF06210A, 0.85f, false);
            boxes.add(new float[]{bx, by, 52, 18, i, 0});
            float dx = x + w - 34;
            boolean hd = in(mouseX, mouseY, dx, by, 18, 18);
            boolean sure = confirmDelete == i;
            roundRect(ctx, dx, by, 18, 18, 6, sure ? 0xFFE0444F : hd ? 0x50FF5A64 : 0x22FFFFFF);
            centeredText(ctx, sure ? "?" : "✕", dx + 9, by + 5, 0xFFFFFFFF, 0.85f, false);
            boxes.add(new float[]{dx, by, 18, 18, i, 1});
        }
        ctx.disableScissor();
        float by = y + h - 28;
        boolean hf = in(mouseX, mouseY, x + 16, by, 100, 18), hc = in(mouseX, mouseY, x + w - 76, by, 60, 18);
        roundRect(ctx, x + 16, by, 100, 18, 6, hf ? 0x44FFFFFF : 0x22FFFFFF);
        centeredText(ctx, "Open folder", x + 66, by + 5, TEXT, 0.85f, false);
        roundRect(ctx, x + w - 76, by, 60, 18, 6, hc ? 0x44FFFFFF : 0x22FFFFFF);
        centeredText(ctx, "Close", x + w - 46, by + 5, TEXT, 0.85f, false);
        boxes.add(new float[]{x + 16, by, 100, 18, -1, 2});
        boxes.add(new float[]{x + w - 76, by, 60, 18, -1, 3});
    }

    /** The system's file browser (the same on every Minecraft version). */
    private static void openFolder(File dir) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] cmd = os.contains("win") ? new String[]{"explorer", dir.toString()} : os.contains("mac") ? new String[]{"open", dir.toString()} : new String[]{"xdg-open", dir.toString()};
            new ProcessBuilder(cmd).start();
        } catch (Exception ignored) {
        }
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (float[] b : boxes) {
            if (!in(event.x(), event.y(), b[0], b[1], b[2], b[3])) continue;
            int i = (int) b[4];
            UiSound.play(UiSound.Kind.CLICK);
            switch ((int) b[5]) {
                case 0 -> ReplayPlayer.open(entries.get(i).file);
                case 1 -> {
                    if (confirmDelete == i) {
                        File f = entries.get(i).file;
                        f.delete();
                        new File(f.getParentFile(), f.getName().replace(".slreplay", "") + ".cam.json").delete();
                        confirmDelete = -1;
                        init();
                    } else confirmDelete = i;
                }
                case 2 -> {
                    dir().mkdirs();
                    openFolder(dir());
                }
                default -> onClose();
            }
            return true;
        }
        confirmDelete = -1;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        float max = Math.max(0, entries.size() * 40 - (height - 48 - 84));
        scroll = Math.max(0, Math.min(max, scroll - (float) vertical * 20));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        net.slimeclient.util.McCompat.setScreen(parent);
    }
}
