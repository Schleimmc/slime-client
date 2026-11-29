package net.slimeclient.replay;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.McCompat;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Watching a replay (2.26). The replay is rebuilt in a world of its own (a void world, made fresh and deleted again
 * afterwards): the recorded blocks are placed, and the players and mobs are client-side copies moved tick by tick.
 * The camera is ours: following a player, through their eyes, flying free, from above, or along a camera path of
 * keyframes. Nothing here touches the world you recorded in.
 */
public final class ReplayPlayer {
    private ReplayPlayer() {}

    public enum Cam {
        FOLLOW("Follow"), POV("First Person"), FREE("Free"), TOP("Top-Down"), PATH("Camera Path");
        public final String label;

        Cam(String label) {
            this.label = label;
        }
    }

    private enum Phase { IDLE, LEAVING, CREATING, JOINING, BUILDING, PLAYING, EXITING }

    public static final String WORLD = "slime-replay";
    private static final Minecraft mc = Minecraft.getInstance();

    private static Phase phase = Phase.IDLE;
    private static int wait;
    private static volatile boolean built;
    public static ReplayData data;
    public static File file;

    /** Playback: where we are (in ticks, fractional), how fast, playing or paused. */
    public static double time, prevTime;
    public static float speed = 1;
    public static boolean playing;
    private static int appliedTick = -1;

    /** The camera. */
    public static Cam cam = Cam.FOLLOW;
    public static int target = -1;
    public static double fx, fy, fz;
    public static float fyaw, fpitch = 20, orbitYaw, orbitPitch = 18, followDist = 4.5f, topHeight = 22, topYaw;
    public static float flySpeed = 8;
    private static double[] lastCam;
    private static long lastFrame;
    /** Camera path keyframes: {tick, x, y, z, yaw, pitch}, by tick. */
    public static final List<double[]> keys = new ArrayList<>();

    private static final Map<Integer, Entity> ghosts = new HashMap<>();
    private static final Set<Integer> ghostIds = new HashSet<>();
    private static final Map<UUID, Supplier<PlayerSkin>> skins = new HashMap<>();
    private static final Map<Integer, short[]> worn = new HashMap<>();
    private static ItemStack[] itemCache;
    private static BlockState[] serverPalette;
    private static int nextId = -2_000_000;
    private static boolean hudWasHidden;

    // ---------------------------------------------------------------- what other code asks

    /** A replay is being opened, watched or closed. */
    public static boolean busy() {
        return phase != Phase.IDLE;
    }

    /** Watching right now (the camera and the hidden entities follow this). */
    public static boolean active() {
        return phase == Phase.PLAYING && data != null;
    }

    public static boolean isGhost(Entity e) {
        return phase != Phase.IDLE && ghostIds.contains(e.getId());
    }

    /** Hidden while watching: your own (spectator) player, and the player whose eyes you look through. */
    public static boolean hidden(Entity e) {
        if (!active()) return false;
        if (e == mc.player) return true;
        return cam == Cam.POV && ghosts.get(target) == e;
    }

    public static PlayerSkin skin(UUID id) {
        if (phase == Phase.IDLE || skins.isEmpty()) return null;
        Supplier<PlayerSkin> s = skins.get(id);
        return s == null ? null : s.get();
    }

    public static String status() {
        return switch (phase) {
            case LEAVING -> "Leaving the world…";
            case CREATING, JOINING -> "Making the replay world…";
            case BUILDING -> "Building " + (data == null ? 0 : data.placed.size()) + " blocks…";
            case EXITING -> "Closing the replay…";
            default -> "";
        };
    }

    // ---------------------------------------------------------------- opening and closing

    public static void open(File f) {
        if (busy()) return;
        if (ReplayRecorder.recording()) ReplayRecorder.stop(mc);
        try {
            data = ReplayData.read(f);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Couldn't read replay {}", f, e);
            McCompat.toast(2, "Replay", "Couldn't open that replay");
            return;
        }
        file = f;
        loadKeys();
        target = -1;
        for (ReplayData.Actor a : data.actors.values()) if (a.local) target = a.key;
        if (target < 0) for (ReplayData.Actor a : data.actors.values()) if (a.type.equals("minecraft:player")) target = a.key;
        cam = target >= 0 ? Cam.FOLLOW : Cam.FREE;
        fx = data.ox + 0.5;
        fy = data.oy + 6;
        fz = data.oz + 0.5;
        fyaw = 0;
        fpitch = 30;
        time = prevTime = 0;
        speed = 1;
        playing = false;
        appliedTick = -1;
        built = false;
        itemCache = new ItemStack[data.items.size()];
        phase = mc.level != null ? Phase.LEAVING : Phase.CREATING;
        wait = 0;
        McCompat.setScreen(new ReplayLoadingScreen());
        if (phase == Phase.LEAVING) {
            mc.level.disconnect();
            mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel")));
        }
    }

    /** Leaves the replay: back to the replay list, and the replay world is deleted. */
    public static void exit() {
        if (phase == Phase.IDLE || phase == Phase.EXITING) return;
        clearGhosts();
        mc.options.hideGui = hudWasHidden;
        phase = Phase.EXITING;
        wait = 0;
        if (mc.level != null) {
            mc.level.disconnect();
            mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel")));
        }
    }

    private static void deleteWorld() {
        try {
            var src = mc.getLevelSource();
            if (!src.levelExists(WORLD)) return;
            try (var access = src.createAccess(WORLD)) {
                access.deleteLevel();
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Replay: couldn't delete the replay world yet: {}", e.toString());
        }
    }

    private static void createWorld() {
        deleteWorld();
        List<FlatLayerInfo> layers = new ArrayList<>();
        layers.add(new FlatLayerInfo(1, Blocks.AIR));
        LevelSettings info = new LevelSettings("Slime Replay", GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
        WorldOptions options = new WorldOptions(0L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, info, options, reg -> {
            HolderGetter<Biome> biomes = reg.lookupOrThrow(Registries.BIOME);
            FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(layers, Optional.empty(), biomes.getOrThrow(Biomes.THE_VOID));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, new ReplayLoadingScreen());
    }

    /** Places the recorded blocks, on the replay world's own server. */
    private static void build() {
        var server = mc.getSingleplayerServer();
        UUID me = mc.player.getUUID();
        ReplayData d = data;
        server.execute(() -> {
            try {
                ServerLevel sl = server.overworld();
                var p = server.getPlayerList().getPlayer(me);
                if (p != null) {
                    var src = p.createCommandSourceStack().withSuppressedOutput();
                    for (String c : new String[]{"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                            "gamerule randomTickSpeed 0", "gamerule doFireTick false", "gamerule minecraft:advance_time false",
                            "gamerule minecraft:advance_weather false", "gamerule minecraft:spawn_mobs false", "gamerule minecraft:random_tick_speed 0",
                            "gamerule minecraft:fire_spread_radius_around_player 0", "weather clear 1000000", "time set " + Math.floorMod(d.dayTime, 24000L),
                            "gamemode spectator", "tp @s " + (d.ox + 0.5) + " " + (d.oy + 3) + " " + (d.oz + 0.5)})
                        server.getCommands().performPrefixedCommand(src, c);
                }
                var lookup = sl.registryAccess().lookupOrThrow(Registries.BLOCK);
                BlockState[] pal = new BlockState[d.blocks.size()];
                for (int i = 0; i < pal.length; i++) {
                    try {
                        pal[i] = BlockStateParser.parseForBlock(lookup, d.blocks.get(i), false).blockState();
                    } catch (Exception e) {
                        pal[i] = Blocks.STONE.defaultBlockState();
                    }
                }
                serverPalette = pal;
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int[] b : d.placed) {
                    pos.set(d.ox + b[0], d.oy + b[1], d.oz + b[2]);
                    sl.setBlock(pos, pal[b[3]], 2 | 16);
                }
            } catch (Exception e) {
                SlimeClient.LOG.warn("Replay: building failed", e);
            }
            built = true;
        });
    }

    // ---------------------------------------------------------------- every tick

    public static void tick() {
        switch (phase) {
            case IDLE -> {
                return;
            }
            case LEAVING -> {
                if (mc.level == null && mc.getSingleplayerServer() == null && ++wait > 5) {
                    phase = Phase.CREATING;
                    wait = 0;
                }
            }
            case CREATING -> {
                if (mc.level == null && mc.getSingleplayerServer() == null && ++wait > 3) {
                    phase = Phase.JOINING;
                    wait = 0;
                    createWorld();
                }
            }
            case JOINING -> {
                if (mc.player != null && mc.level != null && mc.hasSingleplayerServer() && ++wait > 30) {
                    phase = Phase.BUILDING;
                    wait = 0;
                    build();
                }
                if (!(McCompat.screen() instanceof ReplayLoadingScreen) && mc.player != null) McCompat.setScreen(new ReplayLoadingScreen());
            }
            case BUILDING -> {
                if (mc.level == null) {
                    exit();
                    return;
                }
                if (built && ++wait > 40) {
                    phase = Phase.PLAYING;
                    hudWasHidden = mc.options.hideGui;
                    mc.options.hideGui = true;
                    lastFrame = 0;
                    apply();
                    McCompat.setScreen(new ReplayScreen());
                    playing = true;
                }
            }
            case PLAYING -> {
                if (mc.level == null || data == null) {
                    exit();
                    return;
                }
                prevTime = time;
                if (playing) {
                    time += speed;
                    if (time >= data.ticks() - 1) {
                        time = data.ticks() - 1;
                        playing = false;
                    }
                }
                applyBlocks();
                apply();
            }
            case EXITING -> {
                if (mc.level == null && mc.getSingleplayerServer() == null && ++wait > 5) {
                    deleteWorld();
                    phase = Phase.IDLE;
                    data = null;
                    skins.clear();
                    serverPalette = null;
                    McCompat.setScreen(new ReplayListScreen(null));
                }
            }
        }
    }

    public static void seek(double t) {
        if (data == null) return;
        time = prevTime = Math.max(0, Math.min(data.ticks() - 1, t));
        applyBlocks();
        apply();
    }

    /** Block changes up to the current tick (backwards too, when scrubbing back). */
    private static void applyBlocks() {
        int now = (int) Math.floor(time);
        if (now == appliedTick || serverPalette == null) return;
        List<int[]> todo = new ArrayList<>();
        boolean forward = now > appliedTick;
        for (int[] c : data.changes) if (forward ? c[0] > appliedTick && c[0] <= now : c[0] > now && c[0] <= appliedTick) todo.add(c);
        if (!forward) java.util.Collections.reverse(todo);
        appliedTick = now;
        if (todo.isEmpty()) return;
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        ReplayData d = data;
        BlockState[] pal = serverPalette;
        server.execute(() -> {
            ServerLevel sl = server.overworld();
            for (int[] c : todo) sl.setBlock(new BlockPos(d.ox + c[1], d.oy + c[2], d.oz + c[3]), pal[forward ? c[5] : c[4]], 2 | 16);
        });
    }

    // ---------------------------------------------------------------- the actors

    private static ReplayData.State interp(double t, int key) {
        int t0 = (int) Math.floor(t);
        ReplayData.State a = data.at(t0, key);
        if (a == null) return null;
        ReplayData.State b = data.at(t0 + 1, key);
        float f = (float) (t - t0);
        if (b == null || f <= 0) return a;
        ReplayData.State s = new ReplayData.State();
        s.key = key;
        s.x = Mth.lerp(f, a.x, b.x);
        s.y = Mth.lerp(f, a.y, b.y);
        s.z = Mth.lerp(f, a.z, b.z);
        s.yaw = Mth.rotLerp(f, a.yaw, b.yaw);
        s.pitch = Mth.lerp(f, a.pitch, b.pitch);
        s.headYaw = Mth.rotLerp(f, a.headYaw, b.headYaw);
        s.bodyYaw = Mth.rotLerp(f, a.bodyYaw, b.bodyYaw);
        s.attack = b.attack < a.attack ? b.attack : Mth.lerp(f, a.attack, b.attack);
        s.flags = a.flags;
        s.hurt = a.hurt;
        s.gear = a.gear;
        return s;
    }

    private static void apply() {
        ClientLevel lv = mc.level;
        if (lv == null || data == null) return;
        int now = (int) Math.floor(time);
        if (now < 0 || now >= data.ticks()) return;
        Set<Integer> here = new HashSet<>();
        for (ReplayData.State s : data.frames.get(now).states) here.add(s.key);
        for (var it = ghosts.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!here.contains(e.getKey())) {
                lv.removeEntity(e.getValue().getId(), Entity.RemovalReason.DISCARDED);
                ghostIds.remove(e.getValue().getId());
                worn.remove(e.getKey());
                it.remove();
            }
        }
        for (int key : here) {
            ReplayData.State b = interp(time, key), a = interp(prevTime, key);
            if (b == null) continue;
            if (a == null) a = b;
            Entity g = ghosts.get(key);
            if (g == null) {
                g = spawn(lv, data.actors.get(key), b);
                if (g == null) continue;
                ghosts.put(key, g);
                a = b;
            }
            place(g, key, a, b);
        }
    }

    private static Entity spawn(ClientLevel lv, ReplayData.Actor a, ReplayData.State s) {
        if (a == null) return null;
        Entity e;
        if (a.type.equals("minecraft:player")) {
            UUID real = new UUID(a.uuidHi, a.uuidLo);
            UUID id = mc.player != null && real.equals(mc.player.getUUID()) ? UUID.randomUUID() : real;
            GameProfile gp = ReplayCompat.profile(id, a.name, a.skin, a.skinSig);
            e = new RemotePlayer(lv, gp);
            if (!a.skin.isEmpty()) skins.put(id, ReplayCompat.skinLookup(gp));
        } else {
            ResourceLocation tid = ResourceLocation.tryParse(a.type);
            EntityType<?> type = tid == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(tid).orElse(null);
            if (type == null) return null;
            try {
                e = type.create(lv, EntitySpawnReason.LOAD);
            } catch (Exception ex) {
                return null;
            }
            if (e == null) return null;
            e.setUUID(UUID.randomUUID());
            if (!a.name.isEmpty()) e.setCustomName(Component.literal(a.name));
        }
        e.setId(nextId--);
        e.setPos(data.ox + s.x, data.oy + s.y, data.oz + s.z);
        e.setOldPosAndRot();
        ghostIds.add(e.getId());
        lv.addEntity(e);
        return e;
    }

    private static ItemStack stack(short i) {
        if (i <= 0 || i > itemCache.length) return ItemStack.EMPTY;
        ItemStack c = itemCache[i - 1];
        if (c == null) {
            String id = data.items.get(i - 1);
            boolean glint = id.endsWith("*");
            ResourceLocation key = ResourceLocation.tryParse(glint ? id.substring(0, id.length() - 1) : id);
            Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
            c = item == null ? ItemStack.EMPTY : new ItemStack(item);
            if (glint && !c.isEmpty()) c.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            itemCache[i - 1] = c;
        }
        return c.copy();
    }

    private static final EquipmentSlot[] GEAR = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private static void place(Entity g, int key, ReplayData.State a, ReplayData.State b) {
        double ax = data.ox + a.x, ay = data.oy + a.y, az = data.oz + a.z;
        g.setPos(data.ox + b.x, data.oy + b.y, data.oz + b.z);
        g.xo = g.xOld = ax;
        g.yo = g.yOld = ay;
        g.zo = g.zOld = az;
        g.yRotO = a.yaw;
        g.xRotO = a.pitch;
        g.setYRot(b.yaw);
        g.setXRot(b.pitch);
        boolean crouch = (b.flags & 2) != 0, fly = (b.flags & 32) != 0;
        g.setShiftKeyDown(crouch);
        g.setPose(fly ? Pose.FALL_FLYING : crouch ? Pose.CROUCHING : Pose.STANDING);
        g.setSprinting((b.flags & 4) != 0);
        g.setSharedFlagOnFire((b.flags & 8) != 0);
        if (g instanceof LivingEntity l) {
            l.yBodyRotO = a.bodyYaw;
            l.yHeadRotO = a.headYaw;
            l.yBodyRot = b.bodyYaw;
            l.yHeadRot = b.headYaw;
            l.oAttackAnim = a.attack;
            l.attackAnim = b.attack;
            l.hurtTime = b.hurt;
            l.deathTime = (b.flags & 64) != 0 ? Math.min(19, l.deathTime + 1) : 0;
            l.calculateEntityAnimation(false);
            short[] old = worn.get(key);
            if (b.gear != null && (old == null || !java.util.Arrays.equals(old, b.gear))) {
                for (int i = 0; i < 6; i++) if (old == null || old[i] != b.gear[i]) l.setItemSlot(GEAR[i], stack(b.gear[i]));
                worn.put(key, b.gear.clone());
            }
        } else if (g instanceof ItemEntity it && b.gear != null) {
            short[] old = worn.get(key);
            if (old == null || old[0] != b.gear[0]) {
                it.setItem(stack(b.gear[0]));
                worn.put(key, b.gear.clone());
            }
        }
    }

    private static void clearGhosts() {
        if (mc.level != null) for (Entity e : ghosts.values()) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        ghosts.clear();
        ghostIds.clear();
        worn.clear();
    }

    /** Players in the replay, to follow: key → name. */
    public static List<int[]> players() {
        List<int[]> out = new ArrayList<>();
        if (data == null) return out;
        for (ReplayData.Actor a : data.actors.values()) if (a.type.equals("minecraft:player")) out.add(new int[]{a.key});
        out.sort(java.util.Comparator.comparingInt(x -> x[0]));
        return out;
    }

    public static String targetName() {
        ReplayData.Actor a = data == null ? null : data.actors.get(target);
        return a == null ? "–" : a.name.isEmpty() ? a.type.replace("minecraft:", "") : a.name;
    }

    public static void nextTarget() {
        List<int[]> p = players();
        if (p.isEmpty()) return;
        int i = 0;
        for (; i < p.size(); i++) if (p.get(i)[0] == target) break;
        target = p.get((i + 1) % p.size())[0];
    }

    // ---------------------------------------------------------------- the camera

    public static void setCam(Cam c) {
        if (lastCam != null && (c == Cam.FREE || c == Cam.PATH)) {
            fx = lastCam[0];
            fy = lastCam[1];
            fz = lastCam[2];
            fyaw = (float) lastCam[3];
            fpitch = (float) lastCam[4];
        }
        cam = c;
    }

    /** Where the camera is this frame: {x, y, z, yaw, pitch}. */
    public static double[] camera(float partial) {
        double t = prevTime + (time - prevTime) * partial;
        flyFrame();
        double[] out = switch (cam) {
            case FOLLOW, POV, TOP -> {
                ReplayData.State s = interp(t, target);
                if (s == null) yield free();
                double x = data.ox + s.x, y = data.oy + s.y, z = data.oz + s.z;
                Entity g = ghosts.get(target);
                double eye = g != null ? g.getEyeHeight() : 1.62;
                if (cam == Cam.POV) yield new double[]{x, y + eye, z, s.headYaw, s.pitch};
                if (cam == Cam.TOP) yield new double[]{x, y + topHeight, z, topYaw, 89.9};
                float yaw = s.headYaw + orbitYaw, pitch = orbitPitch;
                double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
                double dx = -Math.sin(ry) * Math.cos(rp), dy = -Math.sin(rp), dz = Math.cos(ry) * Math.cos(rp);
                // not into walls or trees: stop in front of the first block behind the player
                double dist = followDist;
                if (mc.level != null && mc.player != null) {
                    net.minecraft.world.phys.Vec3 from = new net.minecraft.world.phys.Vec3(x, y + eye, z), to = from.add(-dx * dist, -dy * dist, -dz * dist);
                    var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.VISUAL,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                    if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) dist = Math.max(0.3, hit.getLocation().distanceTo(from) - 0.25);
                }
                yield new double[]{x - dx * dist, y + eye - dy * dist, z - dz * dist, yaw, pitch};
            }
            case PATH -> keys.size() >= 2 ? path(t) : free();
            default -> free();
        };
        lastCam = out;
        return out;
    }

    private static double[] free() {
        return new double[]{fx, fy, fz, fyaw, fpitch};
    }

    /** WASD / Space / Shift fly the free camera (Ctrl faster). */
    private static void flyFrame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (!(cam == Cam.FREE || cam == Cam.PATH && keys.size() < 2) || !(McCompat.screen() instanceof ReplayScreen rs) || rs.typing()) return;
        double f = (down(GLFW.GLFW_KEY_W) ? 1 : 0) - (down(GLFW.GLFW_KEY_S) ? 1 : 0);
        double s = (down(GLFW.GLFW_KEY_D) ? 1 : 0) - (down(GLFW.GLFW_KEY_A) ? 1 : 0);
        double u = (down(GLFW.GLFW_KEY_SPACE) ? 1 : 0) - (down(GLFW.GLFW_KEY_LEFT_SHIFT) ? 1 : 0);
        if (f == 0 && s == 0 && u == 0) return;
        float v = flySpeed * dt * (down(GLFW.GLFW_KEY_LEFT_CONTROL) ? 3 : 1);
        double ry = Math.toRadians(fyaw), rp = Math.toRadians(fpitch);
        double ffx = -Math.sin(ry) * Math.cos(rp), ffy = -Math.sin(rp), ffz = Math.cos(ry) * Math.cos(rp);
        double sx = -Math.cos(ry), sz = -Math.sin(ry);
        double len = Math.sqrt(f * f + s * s + u * u);
        fx += (ffx * f + sx * s) / len * v;
        fy += (ffy * f + u) / len * v;
        fz += (ffz * f + sz * s) / len * v;
    }

    private static boolean down(int key) {
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), key);
    }

    /** Dragging with the mouse: turns the free camera, circles the followed player, turns the top-down view. */
    public static void look(double dx, double dy) {
        switch (cam) {
            case FOLLOW -> {
                orbitYaw += (float) dx * 0.3f;
                orbitPitch = Mth.clamp(orbitPitch + (float) dy * 0.3f, -80, 85);
            }
            case TOP -> topYaw += (float) dx * 0.3f;
            case POV -> {}
            default -> {
                fyaw += (float) dx * 0.25f;
                fpitch = Mth.clamp(fpitch + (float) dy * 0.25f, -90, 90);
            }
        }
    }

    public static void scroll(double v) {
        switch (cam) {
            case FOLLOW -> followDist = Mth.clamp(followDist - (float) v * 0.5f, 1.5f, 16);
            case TOP -> topHeight = Mth.clamp(topHeight - (float) v * 2, 6, 80);
            default -> flySpeed = Mth.clamp(flySpeed + (float) v, 1, 40);
        }
    }

    // ---------------------------------------------------------------- the camera path

    /** A keyframe where the camera is now (the free camera switches to the path once there are two). */
    public static void addKey() {
        if (lastCam == null) return;
        double t = Math.round(time);
        keys.removeIf(k -> k[0] == t);
        keys.add(new double[]{t, lastCam[0], lastCam[1], lastCam[2], lastCam[3], lastCam[4]});
        keys.sort(java.util.Comparator.comparingDouble(k -> k[0]));
        saveKeys();
    }

    public static void removeKey(int i) {
        if (i >= 0 && i < keys.size()) keys.remove(i);
        saveKeys();
    }

    public static void clearKeys() {
        keys.clear();
        saveKeys();
    }

    private static double[] path(double t) {
        int n = keys.size();
        if (t <= keys.get(0)[0]) return pose(keys.get(0));
        if (t >= keys.get(n - 1)[0]) return pose(keys.get(n - 1));
        int i = 0;
        while (i < n - 2 && t >= keys.get(i + 1)[0]) i++;
        double[] p0 = keys.get(Math.max(0, i - 1)), p1 = keys.get(i), p2 = keys.get(i + 1), p3 = keys.get(Math.min(n - 1, i + 2));
        double u = (t - p1[0]) / Math.max(1e-6, p2[0] - p1[0]);
        double[] out = new double[5];
        for (int c = 1; c <= 3; c++) out[c - 1] = catmull(p0[c], p1[c], p2[c], p3[c], u);
        double su = u * u * (3 - 2 * u);
        out[3] = p1[4] + Mth.wrapDegrees(p2[4] - p1[4]) * su;
        out[4] = Mth.lerp(su, p1[5], p2[5]);
        return out;
    }

    private static double[] pose(double[] k) {
        return new double[]{k[1], k[2], k[3], k[4], k[5]};
    }

    private static double catmull(double a, double b, double c, double d, double u) {
        return 0.5 * (2 * b + (-a + c) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (-a + 3 * b - 3 * c + d) * u * u * u);
    }

    private static File keyFile() {
        return file == null ? null : new File(file.getParentFile(), file.getName().replace(".slreplay", "") + ".cam.json");
    }

    private static void saveKeys() {
        File f = keyFile();
        if (f == null) return;
        try {
            JsonArray a = new JsonArray();
            for (double[] k : keys) {
                JsonArray r = new JsonArray();
                for (double v : k) r.add(v);
                a.add(r);
            }
            Files.writeString(f.toPath(), new Gson().toJson(a), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Replay: couldn't save the camera path: {}", e.toString());
        }
    }

    private static void loadKeys() {
        keys.clear();
        File f = keyFile();
        if (f == null || !f.exists()) return;
        try {
            JsonArray a = new Gson().fromJson(Files.readString(f.toPath(), StandardCharsets.UTF_8), JsonArray.class);
            for (JsonElement el : a) {
                JsonArray r = el.getAsJsonArray();
                if (r.size() != 6) continue;
                double[] k = new double[6];
                for (int i = 0; i < 6; i++) k[i] = r.get(i).getAsDouble();
                keys.add(k);
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Replay: couldn't read the camera path: {}", e.toString());
        }
    }
}
