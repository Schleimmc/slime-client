package net.slimeclient.replay;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;

import java.util.UUID;
import java.util.function.Supplier;

/** The few replay bits that differ between Minecraft versions (here: authlib 6, GameProfile is a class). */
public final class ReplayCompat {
    private ReplayCompat() {}

    /** A player's skin as the server sent it: {value, signature}, or null. */
    public static String[] skin(Minecraft mc, UUID id) {
        if (mc.getConnection() == null) return null;
        PlayerInfo info = mc.getConnection().getPlayerInfo(id);
        if (info == null) return null;
        for (Property p : info.getProfile().getProperties().get("textures")) return new String[]{p.value(), p.signature()};
        return null;
    }

    public static GameProfile profile(UUID id, String name, String skin, String sig) {
        String n = name == null || name.isEmpty() ? "Player" : name.length() > 16 ? name.substring(0, 16) : name;
        if (skin == null || skin.isEmpty()) return new GameProfile(id, n);
        Property p = new Property("textures", skin, sig == null || sig.isEmpty() ? null : sig);
        GameProfile gp = new GameProfile(id, n);
        gp.getProperties().put("textures", p);
        return gp;
    }

    /** Loads the skin (in the background) – the supplier gives the default skin until it's there. */
    public static Supplier<PlayerSkin> skinLookup(GameProfile profile) {
        return Minecraft.getInstance().getSkinManager().lookupInsecure(profile);
    }
}
