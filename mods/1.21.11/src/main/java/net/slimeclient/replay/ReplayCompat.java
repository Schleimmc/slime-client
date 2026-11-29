package net.slimeclient.replay;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;
import java.util.function.Supplier;

/** The few replay bits that differ between Minecraft versions (26.2: GameProfile is a record). */
public final class ReplayCompat {
    private ReplayCompat() {}

    /** A player's skin as the server sent it: {value, signature}, or null. */
    public static String[] skin(Minecraft mc, UUID id) {
        if (mc.getConnection() == null) return null;
        PlayerInfo info = mc.getConnection().getPlayerInfo(id);
        if (info == null) return null;
        for (Property p : info.getProfile().properties().get("textures")) return new String[]{p.value(), p.signature()};
        return null;
    }

    public static GameProfile profile(UUID id, String name, String skin, String sig) {
        String n = name == null || name.isEmpty() ? "Player" : name.length() > 16 ? name.substring(0, 16) : name;
        if (skin == null || skin.isEmpty()) return new GameProfile(id, n);
        Property p = new Property("textures", skin, sig == null || sig.isEmpty() ? null : sig);
        return new GameProfile(id, n, new PropertyMap(ImmutableMultimap.of("textures", p)));
    }

    /** Loads the skin (in the background) – the supplier gives the default skin until it's there. */
    public static Supplier<PlayerSkin> skinLookup(GameProfile profile) {
        return Minecraft.getInstance().getSkinManager().createLookup(profile, false);
    }
}
