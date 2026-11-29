package net.slimeclient.replay;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A Slime replay (2.26): the blocks you could see around you when it started, the block changes while it ran, and
 * every player / mob / item nearby, tick by tick. Saved as replays/<date>.slreplay (gzip). Plain Java, no Minecraft
 * classes, so it is the same file in every version.
 */
public final class ReplayData {
    public static final int MAGIC = 0x534C5250; // "SLRP"
    public static final int VERSION = 1;

    public String name = "", server = "", dimension = "";
    public long date, dayTime;
    public int ox, oy, oz;
    /** Blocks: palette of block state strings, and blocks as {dx, dy, dz, palette}. */
    public final List<String> blocks = new ArrayList<>();
    public final List<int[]> placed = new ArrayList<>();
    /** Block changes: {tick, dx, dy, dz, old palette, new palette}. */
    public final List<int[]> changes = new ArrayList<>();
    /** Item ids, for what entities hold and wear. */
    public final List<String> items = new ArrayList<>();
    public final Map<Integer, Actor> actors = new HashMap<>();
    public final List<Frame> frames = new ArrayList<>();

    /** Who's in the replay: an entity type, and for players their name, UUID and skin. */
    public static final class Actor {
        public int key;
        public String type = "", name = "", skin = "", skinSig = "";
        public long uuidHi, uuidLo;
        public boolean local;
    }

    /** One entity in one tick. */
    public static final class State {
        public int key;
        public float x, y, z, yaw, pitch, headYaw, bodyYaw, attack;
        /** 2 crouching, 4 sprinting, 8 on fire, 16 using an item, 32 fall flying, 64 dead. */
        public int flags;
        public int hurt;
        /** Main hand, off hand, feet, legs, chest, head (item palette + 1, 0 = empty); null for non-living. */
        public short[] gear;
    }

    public static final class Frame {
        public final List<State> states = new ArrayList<>();
    }

    public int ticks() {
        return frames.size();
    }

    public int palette(List<String> list, Map<String, Integer> index, String s) {
        return index.computeIfAbsent(s, k -> {
            list.add(k);
            return list.size() - 1;
        });
    }

    // ---------------------------------------------------------------- the file

    public void write(File f) throws IOException {
        f.getParentFile().mkdirs();
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(f), 1 << 16)))) {
            o.writeInt(MAGIC);
            o.writeInt(VERSION);
            o.writeUTF(name);
            o.writeUTF(server);
            o.writeUTF(dimension);
            o.writeLong(date);
            o.writeLong(dayTime);
            o.writeInt(ox);
            o.writeInt(oy);
            o.writeInt(oz);
            o.writeInt(frames.size());
            strings(o, blocks);
            o.writeInt(placed.size());
            for (int[] b : placed) {
                o.writeShort(b[0]);
                o.writeShort(b[1]);
                o.writeShort(b[2]);
                o.writeInt(b[3]);
            }
            o.writeInt(changes.size());
            for (int[] c : changes) for (int v : c) o.writeInt(v);
            strings(o, items);
            o.writeInt(actors.size());
            for (Actor a : actors.values()) {
                o.writeInt(a.key);
                o.writeUTF(a.type);
                o.writeUTF(a.name);
                o.writeUTF(a.skin);
                o.writeUTF(a.skinSig);
                o.writeLong(a.uuidHi);
                o.writeLong(a.uuidLo);
                o.writeBoolean(a.local);
            }
            for (Frame fr : frames) {
                o.writeShort(fr.states.size());
                for (State s : fr.states) {
                    o.writeInt(s.key);
                    o.writeFloat(s.x);
                    o.writeFloat(s.y);
                    o.writeFloat(s.z);
                    o.writeFloat(s.yaw);
                    o.writeFloat(s.pitch);
                    o.writeFloat(s.headYaw);
                    o.writeFloat(s.bodyYaw);
                    o.writeFloat(s.attack);
                    o.writeByte(s.flags);
                    o.writeByte(s.hurt);
                    o.writeBoolean(s.gear != null);
                    if (s.gear != null) for (short g : s.gear) o.writeShort(g);
                }
            }
        }
    }

    private static void strings(DataOutputStream o, List<String> l) throws IOException {
        o.writeInt(l.size());
        for (String s : l) o.writeUTF(s);
    }

    private static void strings(DataInputStream in, List<String> l) throws IOException {
        int n = in.readInt();
        for (int i = 0; i < n; i++) l.add(in.readUTF());
    }

    /** Just the header (name, server, date, length) – for the list, without reading the whole file. */
    public static ReplayData header(File f) throws IOException {
        return read(f, true);
    }

    public static ReplayData read(File f) throws IOException {
        return read(f, false);
    }

    private static ReplayData read(File f, boolean headerOnly) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(f), 1 << 16)))) {
            if (in.readInt() != MAGIC) throw new IOException("Not a Slime replay");
            int v = in.readInt();
            if (v > VERSION) throw new IOException("This replay is from a newer Slime Client");
            ReplayData d = new ReplayData();
            d.name = in.readUTF();
            d.server = in.readUTF();
            d.dimension = in.readUTF();
            d.date = in.readLong();
            d.dayTime = in.readLong();
            d.ox = in.readInt();
            d.oy = in.readInt();
            d.oz = in.readInt();
            int ticks = in.readInt();
            if (headerOnly) {
                for (int i = 0; i < ticks; i++) d.frames.add(null);
                return d;
            }
            strings(in, d.blocks);
            int n = in.readInt();
            for (int i = 0; i < n; i++) d.placed.add(new int[]{in.readShort(), in.readShort(), in.readShort(), in.readInt()});
            n = in.readInt();
            for (int i = 0; i < n; i++) d.changes.add(new int[]{in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt()});
            strings(in, d.items);
            n = in.readInt();
            for (int i = 0; i < n; i++) {
                Actor a = new Actor();
                a.key = in.readInt();
                a.type = in.readUTF();
                a.name = in.readUTF();
                a.skin = in.readUTF();
                a.skinSig = in.readUTF();
                a.uuidHi = in.readLong();
                a.uuidLo = in.readLong();
                a.local = in.readBoolean();
                d.actors.put(a.key, a);
            }
            for (int t = 0; t < ticks; t++) {
                Frame fr = new Frame();
                int m = in.readShort();
                for (int i = 0; i < m; i++) {
                    State s = new State();
                    s.key = in.readInt();
                    s.x = in.readFloat();
                    s.y = in.readFloat();
                    s.z = in.readFloat();
                    s.yaw = in.readFloat();
                    s.pitch = in.readFloat();
                    s.headYaw = in.readFloat();
                    s.bodyYaw = in.readFloat();
                    s.attack = in.readFloat();
                    s.flags = in.readByte() & 0xFF;
                    s.hurt = in.readByte() & 0xFF;
                    if (in.readBoolean()) {
                        s.gear = new short[6];
                        for (int g = 0; g < 6; g++) s.gear[g] = in.readShort();
                    }
                    fr.states.add(s);
                }
                d.frames.add(fr);
            }
            return d;
        }
    }

    /** The state of an entity in a tick, or null when it isn't there then. */
    public State at(int tick, int key) {
        if (tick < 0 || tick >= frames.size()) return null;
        for (State s : frames.get(tick).states) if (s.key == key) return s;
        return null;
    }
}
