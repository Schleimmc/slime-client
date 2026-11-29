package net.slimeclient.util;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The Clips module's recorder: while it is on, a small JPEG of the screen every few ticks goes into a ring buffer of the
 * last N seconds; the Save Clip key writes them out as frame0000.jpg … plus clip.json, which the launcher plays and turns
 * into a video. Shrinking and encoding happen on a background thread, and a frame is skipped when it is still busy.
 */
public final class ClipRecorder {
    private ClipRecorder() {}

    private record Frame(byte[] jpg, int w, int h) {}

    private static final ArrayDeque<Frame> FRAMES = new ArrayDeque<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Slime Clips");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static long ticks;
    private static volatile boolean saving;

    public static Path dir() {
        String p = System.getProperty("slimeclient.clips", "");
        return p.isEmpty() ? net.slimeclient.platform.Platform.gameDir().resolve("clips") : Path.of(p);
    }

    public static void clear() {
        synchronized (FRAMES) {
            FRAMES.clear();
        }
    }

    // 2.26.2: a clip recorded by hand from start to stop (the replay's "● Clip"), whether the Clips module is on or not
    private static volatile boolean manual;
    private static String manualWhere = "";
    private static final int MANUAL_MAX_SECONDS = 60;

    public static boolean recording() {
        return manual;
    }

    /** Starts a clip by hand: every frame from now until {@link #stopManual}, at most a minute. */
    public static void startManual(String where) {
        clear();
        manualWhere = where == null ? "" : where;
        ticks = 0;
        manual = true;
    }

    /** Stops the clip started by hand and saves it like the Save Clip key does. */
    public static void stopManual(Minecraft mc) {
        if (!manual) return;
        manual = false;
        // the last frame may still be on its way
        WORKER.execute(() -> mc.execute(() -> write(mc, manualWhere)));
    }

    private static int every() {
        var mod = ModuleManager.CLIPS;
        double fps = mod == null ? 20 : mod.fps.get();
        return Math.max(1, Math.round(20f / (float) Math.max(1, Math.min(20, fps))));
    }

    /** Every client tick (after the frame is drawn): maybe grab one. */
    public static void tick(Minecraft mc) {
        var mod = ModuleManager.CLIPS;
        if (mod == null || !(manual || mod.isEnabled()) || mc.level == null || !manual && mc.player == null) return;
        int every = every();
        if (++ticks % every != 0 || !BUSY.compareAndSet(false, true)) return;
        int width = switch (mod.quality.get()) {
            case "Low" -> 480;
            case "High" -> 1280;
            default -> 854;
        };
        float q = mod.quality.get().equals("High") ? 0.85f : 0.72f;
        int keep = (int) Math.round((manual ? MANUAL_MAX_SECONDS : mod.seconds.get()) * 20 / every);
        try {
            McCompat.grabFrame(img -> {
                try {
                    WORKER.execute(() -> encode(img, width, q, keep));
                } catch (Throwable t) {
                    img.close();
                    BUSY.set(false);
                }
            });
        } catch (Throwable t) {
            BUSY.set(false);
        }
    }

    private static void encode(NativeImage img, int maxW, float quality, int keep) {
        try {
            int sw = img.getWidth(), sh = img.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int w = Math.min(maxW, sw), h = Math.max(1, Math.round(sh * (w / (float) sw)));
            w &= ~1;
            h &= ~1;
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                int sy = Math.min(sh - 1, (int) ((y + 0.5f) * sh / h));
                for (int x = 0; x < w; x++) {
                    int sx = Math.min(sw - 1, (int) ((x + 0.5f) * sw / w));
                    out.setRGB(x, y, img.getPixel(sx, sy) & 0xFFFFFF);
                }
            }
            byte[] jpg = jpeg(out, quality);
            synchronized (FRAMES) {
                FRAMES.addLast(new Frame(jpg, w, h));
                while (FRAMES.size() > Math.max(1, keep)) FRAMES.removeFirst();
            }
        } catch (Throwable t) {
            SlimeClient.LOG.debug("Clip frame failed", t);
        } finally {
            img.close();
            BUSY.set(false);
        }
    }

    private static byte[] jpeg(BufferedImage img, float quality) throws java.io.IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            writer.write(null, new IIOImage(img, null, null), p);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /** The Save Clip key. */
    public static void save(Minecraft mc) {
        var mod = ModuleManager.CLIPS;
        if (mod == null || !mod.isEnabled()) {
            McCompat.toast(0, "§eClips is off", "Turn on the Clips module in the Slime menu first");
            return;
        }
        if (manual) return; // a clip by hand is running
        var server = mc.getCurrentServer();
        write(mc, mc.hasSingleplayerServer() ? "Singleplayer" : server == null ? "" : server.ip);
    }

    /** Writes the frames in the buffer as a clip (frame0000.jpg … and clip.json) for the launcher's Clips page. */
    private static void write(Minecraft mc, String where) {
        if (saving) return;
        List<Frame> frames;
        synchronized (FRAMES) {
            frames = new ArrayList<>(FRAMES);
        }
        if (frames.size() < 5) {
            McCompat.toast(0, "§eNothing to save yet", "Clips keeps the last seconds – try again in a moment");
            return;
        }
        int every = every();
        saving = true;
        WORKER.execute(() -> {
            try {
                String id = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
                Path d = dir().resolve(id);
                Files.createDirectories(d);
                for (int i = 0; i < frames.size(); i++) Files.write(d.resolve(String.format("frame%04d.jpg", i)), frames.get(i).jpg());
                JsonObject meta = new JsonObject();
                meta.addProperty("fps", 20.0 / every);
                meta.addProperty("frames", frames.size());
                meta.addProperty("width", frames.get(0).w());
                meta.addProperty("height", frames.get(0).h());
                meta.addProperty("at", System.currentTimeMillis());
                meta.addProperty("server", where);
                if ("Replay".equals(where)) meta.addProperty("replay", true);
                Files.writeString(d.resolve("clip.json"), meta.toString(), StandardCharsets.UTF_8);
                float secs = frames.size() * every / 20f;
                McCompat.toast(0, "§a● Clip saved", Math.round(secs) + " s · watch it in the launcher → Clips");
                Minecraft.getInstance().execute(() -> net.slimeclient.games.GameSound.play(net.slimeclient.games.GameSound.S.COIN));
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not save clip", e);
                McCompat.toast(0, "§cClip not saved", String.valueOf(e.getMessage()));
            } finally {
                saving = false;
            }
        });
    }
}
