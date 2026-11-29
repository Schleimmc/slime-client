package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.replay.ReplayListScreen;
import net.slimeclient.replay.ReplayPlayer;
import net.slimeclient.replay.ReplayRecorder;
import net.slimeclient.replay.ReplayScreen;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

/** Dev-only (-Preplaytest): records a short replay, opens it in the replay world, tries every camera, leaves again. */
final class DevReplayTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.replaytest");
    private static double cx, cy, cz;
    private static int activeAt = -1, step;

    private DevReplayTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Replay test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        if (mc.player != null) mc.player.connection.sendCommand(c);
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Replay test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        if (w == 20) {
            ModuleManager.REPLAY.setEnabled(true);
            cmd(mc, "gamemode creative");
            cmd(mc, "difficulty easy");
            cmd(mc, "time set 6000");
            cmd(mc, "item replace entity @s weapon.mainhand with minecraft:netherite_sword");
            cmd(mc, "item replace entity @s armor.chest with minecraft:diamond_chestplate");
            cmd(mc, "summon minecraft:zombie ~3 ~ ~ {NoAI:1b,PersistenceRequired:1b}");
            cmd(mc, "item replace entity @e[type=zombie,limit=1,sort=nearest] armor.head with minecraft:golden_helmet");
            cmd(mc, "summon minecraft:pig ~-3 ~ ~2 {NoAI:1b}");
            cx = mc.player.getX();
            cy = mc.player.getY();
            cz = mc.player.getZ();
            cmd(mc, "fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 minecraft:smooth_quartz");
        }
        if (w == 40) ReplayRecorder.start(mc);
        if (w > 40 && w < 170 && mc.player != null) {
            double a = (w - 40) / 20.0;
            mc.player.setPos(cx + Math.cos(a) * 2.5, cy, cz + Math.sin(a) * 2.5);
            mc.player.setYRot((float) Math.toDegrees(a) + 180);
            mc.player.setYHeadRot((float) Math.toDegrees(a) + 180);
            if (w % 9 == 0) mc.player.swing(InteractionHand.MAIN_HAND);
            if (w == 80) cmd(mc, "setblock ~0 ~2 ~4 minecraft:gold_block");
            if (w == 110) cmd(mc, "setblock ~1 ~2 ~4 minecraft:diamond_block");
            if (w == 140) cmd(mc, "setblock ~0 ~2 ~4 minecraft:air");
        }
        if (w == 100) shot(mc, "replaytest_0_recording.png");
        if (w == 170) ReplayRecorder.stop(mc);
        if (w == 200) {
            File[] f = ReplayListScreen.dir().listFiles((d, n) -> n.endsWith(".slreplay"));
            Arrays.sort(f, Comparator.comparingLong(File::lastModified).reversed());
            SlimeClient.LOG.info("Replay test: {} replays, newest {} ({} bytes)", f.length, f[0].getName(), f[0].length());
            mc.gui.setScreen(new ReplayListScreen(null));
        }
        if (w == 210) shot(mc, "replaytest_1_list.png");
        if (w == 215) {
            File[] f = ReplayListScreen.dir().listFiles((d, n) -> n.endsWith(".slreplay"));
            Arrays.sort(f, Comparator.comparingLong(File::lastModified).reversed());
            ReplayPlayer.open(f[0]);
        }
        if (w > 215 && activeAt < 0 && ReplayPlayer.active()) {
            activeAt = w;
            SlimeClient.LOG.info("Replay test: watching after {} ticks, {} actors, {} blocks, {} changes", w - 215,
                    ReplayPlayer.data.actors.size(), ReplayPlayer.data.placed.size(), ReplayPlayer.data.changes.size());
        }
        if (w > 215 && activeAt < 0 && w % 40 == 0) {
            SlimeClient.LOG.info("Replay test: waiting – {} screen={}", ReplayPlayer.status(), mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
            if (w > 2400) mc.stop();
        }
        if (activeAt < 0) return;
        int t = w - activeAt;
        // 2.26.2: a clip of the replay ("● Clip" / C)
        if (t == 10) net.slimeclient.util.ClipRecorder.startManual("Replay");
        if (t == 30) shot(mc, "replaytest_2_follow.png");
        if (t == 64) net.slimeclient.util.ClipRecorder.stopManual(mc);
        if (t == 100) {
            File[] clips = net.slimeclient.util.ClipRecorder.dir().toFile().listFiles(File::isDirectory);
            if (clips != null && clips.length > 0) {
                Arrays.sort(clips, Comparator.comparingLong(File::lastModified).reversed());
                try {
                    SlimeClient.LOG.info("Replay test: clip {} {}", clips[0].getName(), java.nio.file.Files.readString(clips[0].toPath().resolve("clip.json")));
                } catch (Exception e) {
                    SlimeClient.LOG.info("Replay test: clip without clip.json ({})", e.toString());
                }
            } else SlimeClient.LOG.info("Replay test: no clip saved");
        }
        if (t == 32) ReplayPlayer.setCam(ReplayPlayer.Cam.TOP);
        if (t == 50) shot(mc, "replaytest_3_top.png");
        if (t == 52) ReplayPlayer.setCam(ReplayPlayer.Cam.POV);
        if (t == 70) shot(mc, "replaytest_4_pov.png");
        if (t == 72) {
            ReplayPlayer.setCam(ReplayPlayer.Cam.FREE);
            ReplayPlayer.fx = cx + 6;
            ReplayPlayer.fy = cy + 4;
            ReplayPlayer.fz = cz - 6;
            ReplayPlayer.fyaw = 45;
            ReplayPlayer.fpitch = 25;
            ReplayPlayer.seek(20);
        }
        if (t == 74) ReplayPlayer.addKey();
        if (t == 76) {
            ReplayPlayer.fx = cx - 6;
            ReplayPlayer.fz = cz - 6;
            ReplayPlayer.fyaw = -45;
            ReplayPlayer.seek(90);
        }
        if (t == 78) ReplayPlayer.addKey();
        if (t == 80) {
            ReplayPlayer.setCam(ReplayPlayer.Cam.PATH);
            ReplayPlayer.seek(55);
            ReplayPlayer.playing = false;
        }
        if (t == 90) shot(mc, "replaytest_5_path.png");
        if (t == 92 && mc.gui.screen() instanceof ReplayScreen rs) rs.devHide(true);
        if (t == 104) shot(mc, "replaytest_6_clean.png");
        if (t == 106) {
            ReplayPlayer.clearKeys();
            ReplayPlayer.exit();
        }
        if (t > 106 && step == 0 && mc.gui.screen() instanceof ReplayListScreen) {
            step = w;
            SlimeClient.LOG.info("Replay test: back at the list after {} ticks, world deleted={}", t - 106, !mc.getLevelSource().levelExists(ReplayPlayer.WORLD));
        }
        if (step > 0 && w == step + 10) shot(mc, "replaytest_7_back.png");
        if (step > 0 && w == step + 20) mc.stop();
        if (t > 1400) mc.stop();
    }
}
