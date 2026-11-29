package net.slimeclient.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.McCompat;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Replay recording (2.26, F7): what you see around you – the blocks that can be seen from somewhere (blocks buried
 * inside others are left out, so a replay never shows what the server hid from you), every change to them while
 * recording, and every player, mob, item and projectile nearby, each tick. Saved to replays/ when it stops.
 */
public final class ReplayRecorder {
    private ReplayRecorder() {}

    private static ReplayData data;
    private static ClientLevel level;
    private static final Map<String, Integer> blockIndex = new HashMap<>(), itemIndex = new HashMap<>();
    private static int radius, maxTicks;
    private static long startedAt;
    /** Entities that can be watched again (players, mobs, items, arrows, pearls, crystals, TNT, boats …). */
    public static final int MAX_ENTITIES = 128;

    public static boolean recording() {
        return data != null;
    }

    /** Seconds recorded so far. */
    public static int seconds() {
        return data == null ? 0 : data.ticks() / 20;
    }

    public static int maxSeconds() {
        return maxTicks / 20;
    }

    public static void toggle(Minecraft mc) {
        if (recording()) stop(mc);
        else start(mc);
    }

    public static void start(Minecraft mc) {
        if (recording() || mc.player == null || mc.level == null || ReplayPlayer.busy()) return;
        var mod = ModuleManager.REPLAY;
        if (mod == null || !mod.isEnabled()) {
            McCompat.toast(2, "Replay", "Turn on the Replay module (Right Shift) to record");
            return;
        }
        radius = mod.radius();
        maxTicks = mod.maxMinutes() * 60 * 20;
        level = mc.level;
        data = new ReplayData();
        blockIndex.clear();
        itemIndex.clear();
        BlockPos o = mc.player.blockPosition();
        data.ox = o.getX();
        data.oy = o.getY();
        data.oz = o.getZ();
        data.date = System.currentTimeMillis();
        data.dayTime = mc.level.getOverworldClockTime();
        data.dimension = mc.level.dimension().identifier().toString();
        data.server = mc.hasSingleplayerServer() ? "Singleplayer" : mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "";
        data.name = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date(data.date));
        long t0 = System.nanoTime();
        snapshot(mc.level, o);
        SlimeClient.LOG.info("Replay: recording, {} blocks around {} in {} ms", data.placed.size(), o, (System.nanoTime() - t0) / 1_000_000);
        startedAt = System.currentTimeMillis();
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.ON);
        McCompat.toast(2, "● Recording replay", "F7 stops it – up to " + mod.maxMinutes() + " min");
    }

    /** The blocks around you that can be seen from somewhere: at least one side touches air, water, glass … */
    private static void snapshot(ClientLevel lv, BlockPos o) {
        int down = Math.min(radius / 2, 32), up = Math.min(radius / 2 + 8, 40);
        int minY = Math.max(lv.getMinY(), o.getY() - down), maxY = Math.min(lv.getMaxY(), o.getY() + up);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), n = new BlockPos.MutableBlockPos();
        for (int x = o.getX() - radius; x <= o.getX() + radius; x++) {
            for (int z = o.getZ() - radius; z <= o.getZ() + radius; z++) {
                if (!lv.hasChunk(x >> 4, z >> 4)) continue;
                for (int y = minY; y <= maxY; y++) {
                    p.set(x, y, z);
                    BlockState s = lv.getBlockState(p);
                    if (s.isAir()) continue;
                    boolean seen = false;
                    for (Direction d : DIRS) {
                        n.setWithOffset(p, d);
                        if (!lv.getBlockState(n).isSolidRender()) {
                            seen = true;
                            break;
                        }
                    }
                    if (!seen) continue;
                    data.placed.add(new int[]{x - o.getX(), y - o.getY(), z - o.getZ(), block(s)});
                }
            }
        }
    }

    private static final Direction[] DIRS = Direction.values();

    private static int block(BlockState s) {
        return data.palette(data.blocks, blockIndex, BlockStateParser.serialize(s));
    }

    private static short item(ItemStack s) {
        if (s.isEmpty()) return 0;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString() + (s.isEnchanted() ? "*" : "");
        return (short) (data.palette(data.items, itemIndex, id) + 1);
    }

    /** A block changed (from the server, or placed / broken by you): kept with what was there before. */
    public static void onBlock(ClientLevel lv, BlockPos pos, BlockState now) {
        if (data == null || lv != level) return;
        int dx = pos.getX() - data.ox, dy = pos.getY() - data.oy, dz = pos.getZ() - data.oz;
        if (Math.abs(dx) > radius + 16 || Math.abs(dz) > radius + 16 || Math.abs(dy) > 64) return;
        BlockState old = lv.getBlockState(pos);
        if (old == now) return;
        data.changes.add(new int[]{data.ticks(), dx, dy, dz, block(old), block(now)});
    }

    public static void tick(Minecraft mc) {
        if (data == null) return;
        if (mc.level != level || mc.player == null) {
            stop(mc);
            return;
        }
        capture(mc);
        if (data.ticks() >= maxTicks) stop(mc);
    }

    private static boolean wanted(Entity e) {
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile || e instanceof PrimedTnt || e instanceof EndCrystal
                || e instanceof net.minecraft.world.entity.vehicle.VehicleEntity;
    }

    private static void capture(Minecraft mc) {
        ReplayData.Frame f = new ReplayData.Frame();
        double r2 = (radius + 16.0) * (radius + 16.0);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (f.states.size() >= MAX_ENTITIES) break;
            if (!wanted(e) || e.isRemoved()) continue;
            double dx = e.getX() - data.ox, dy = e.getY() - data.oy, dz = e.getZ() - data.oz;
            if (dx * dx + dz * dz > r2 || Math.abs(dy) > 96) continue;
            int key = e.getId();
            if (!data.actors.containsKey(key)) data.actors.put(key, actor(mc, e));
            ReplayData.State s = new ReplayData.State();
            s.key = key;
            s.x = (float) dx;
            s.y = (float) dy;
            s.z = (float) dz;
            s.yaw = e.getYRot();
            s.pitch = e.getXRot();
            s.headYaw = e.getYHeadRot();
            s.bodyYaw = e instanceof LivingEntity l ? l.yBodyRot : e.getYRot();
            int fl = 0;
            if (e.isCrouching() || e.getPose() == Pose.CROUCHING) fl |= 2;
            if (e.isSprinting()) fl |= 4;
            if (e.isOnFire()) fl |= 8;
            if (e instanceof LivingEntity l) {
                if (l.isUsingItem()) fl |= 16;
                if (l.isFallFlying()) fl |= 32;
                if (l.isDeadOrDying()) fl |= 64;
                s.hurt = Math.min(255, Math.max(0, l.hurtTime));
                s.attack = l.getSwingAnimation(1f);
                s.gear = new short[]{item(l.getItemBySlot(EquipmentSlot.MAINHAND)), item(l.getItemBySlot(EquipmentSlot.OFFHAND)),
                        item(l.getItemBySlot(EquipmentSlot.FEET)), item(l.getItemBySlot(EquipmentSlot.LEGS)),
                        item(l.getItemBySlot(EquipmentSlot.CHEST)), item(l.getItemBySlot(EquipmentSlot.HEAD))};
            } else if (e instanceof ItemEntity it) {
                s.gear = new short[]{item(it.getItem()), 0, 0, 0, 0, 0};
            }
            s.flags = fl;
            f.states.add(s);
        }
        data.frames.add(f);
    }

    private static ReplayData.Actor actor(Minecraft mc, Entity e) {
        ReplayData.Actor a = new ReplayData.Actor();
        a.key = e.getId();
        a.type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        a.uuidHi = e.getUUID().getMostSignificantBits();
        a.uuidLo = e.getUUID().getLeastSignificantBits();
        a.local = e == mc.player;
        if (e instanceof Player p) {
            a.name = p.getName().getString();
            String[] skin = ReplayCompat.skin(mc, p.getUUID());
            if (skin != null) {
                a.skin = skin[0];
                a.skinSig = skin[1] == null ? "" : skin[1];
            }
        } else if (e.hasCustomName() && e.getCustomName() != null) a.name = e.getCustomName().getString();
        return a;
    }

    public static void stop(Minecraft mc) {
        if (data == null) return;
        ReplayData d = data;
        data = null;
        level = null;
        if (d.ticks() < 20) {
            McCompat.toast(2, "Replay", "Too short – nothing saved");
            return;
        }
        File out = new File(new File(mc.gameDirectory, "replays"), d.name + ".slreplay");
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.OFF);
        Thread t = new Thread(() -> {
            try {
                d.write(out);
                SlimeClient.LOG.info("Replay saved: {} ({} ticks, {} KB)", out.getName(), d.ticks(), out.length() / 1024);
                mc.execute(() -> McCompat.toast(2, "Replay saved ✔", time(d.ticks()) + " · press J to watch it"));
            } catch (Exception ex) {
                SlimeClient.LOG.warn("Couldn't save the replay", ex);
                mc.execute(() -> McCompat.toast(2, "Replay", "Couldn't save the replay"));
            }
        }, "Slime replay save");
        t.setDaemon(false);
        t.start();
    }

    public static String time(int ticks) {
        int s = ticks / 20;
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
