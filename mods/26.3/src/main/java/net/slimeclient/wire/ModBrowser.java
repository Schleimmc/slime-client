package net.slimeclient.wire;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * SlimeWire's mod list (2.23): Fabric mods for this Minecraft version from Modrinth and CurseForge – search, and the
 * newest fitting file plus every mod it needs, downloaded and handed to {@link SlimeWire}. Same requests as the
 * launcher's pack search (CurseForge through the curse.tools mirror, its own API needs a key). Blocking – call it off
 * the render thread.
 */
public final class ModBrowser {
    private ModBrowser() {}

    public enum Source { MODRINTH, CURSEFORGE }

    public record Hit(Source source, String id, String slug, String title, String author, String description, long downloads) {
        /** Already in the game: a loaded mod with this slug as its id, or with this name. */
        public boolean installed() {
            for (var m : FabricLoader.getInstance().getAllMods()) {
                var md = m.getMetadata();
                if (md.getId().equalsIgnoreCase(slug) || md.getId().equalsIgnoreCase(slug.replace("-", "_")) || md.getName().equalsIgnoreCase(title)) return true;
            }
            return false;
        }
    }

    private static final String MODRINTH = "https://api.modrinth.com/v2";
    // curse.tools answers /v1/cf/... with a redirect to plain http – the https address of the same API is /v1/...
    private static final String CF = "https://api.curse.tools/v1";
    private static final String FABRIC_API_MR = "P7dR8mSH";
    private static final int FABRIC_API_CF = 306612, CF_FABRIC = 4, CF_MC = 432, CF_MODS = 6;
    public static final int PAGE = 20;

    public static String minecraft() {
        return FabricLoader.getInstance().getModContainer("minecraft").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ---------------------------------------------------------------- search

    public static List<Hit> search(Source source, String query, int offset) throws Exception {
        String mc = minecraft(), q = enc(query.trim());
        List<Hit> out = new ArrayList<>();
        if (source == Source.MODRINTH) {
            String facets = enc("[[\"categories:fabric\"],[\"versions:" + mc + "\"],[\"project_type:mod\"]]");
            JsonObject r = get(MODRINTH + "/search?query=" + q + "&facets=" + facets + "&limit=" + PAGE + "&offset=" + offset
                    + "&index=" + (query.isBlank() ? "downloads" : "relevance")).getAsJsonObject();
            for (JsonElement e : r.getAsJsonArray("hits")) {
                JsonObject h = e.getAsJsonObject();
                out.add(new Hit(source, str(h, "project_id"), str(h, "slug"), str(h, "title"), str(h, "author"), str(h, "description"), h.has("downloads") ? h.get("downloads").getAsLong() : 0));
            }
        } else {
            JsonObject r = get(CF + "/mods/search?gameId=" + CF_MC + "&classId=" + CF_MODS + "&gameVersion=" + enc(mc) + "&modLoaderType=" + CF_FABRIC
                    + "&searchFilter=" + q + "&pageSize=" + PAGE + "&index=" + offset + "&sortField=" + (query.isBlank() ? 2 : 1) + "&sortOrder=desc").getAsJsonObject();
            for (JsonElement e : r.getAsJsonArray("data")) {
                JsonObject m = e.getAsJsonObject();
                JsonArray authors = m.getAsJsonArray("authors");
                String author = authors != null && !authors.isEmpty() ? str(authors.get(0).getAsJsonObject(), "name") : "";
                out.add(new Hit(source, m.get("id").getAsString(), str(m, "slug"), str(m, "name"), author, str(m, "summary"), m.has("downloadCount") ? m.get("downloadCount").getAsLong() : 0));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- download + install

    /** Downloads the mod and the mods it needs (not the ones already in the game), then puts them in with SlimeWire. */
    public static List<SlimeWire.Result> add(Hit hit, java.util.function.Consumer<String> stage) throws Exception {
        Path dir = FabricLoader.getInstance().getGameDir().resolve(".slimewire").resolve("downloads");
        Files.createDirectories(dir);
        List<Path> jars = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        fetch(hit.source(), hit.id(), hit.title(), dir, jars, seen, stage, 0);
        if (jars.isEmpty()) throw new IllegalStateException("No file of " + hit.title() + " for Fabric " + minecraft());
        stage.accept("Starting " + hit.title());
        List<List<SlimeWire.Result>> out = new ArrayList<>();
        // SlimeWire runs on the render thread (entrypoints, keys, resource reload)
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.submit(() -> {
            out.add(SlimeWire.install(jars, null));
        }).get();
        for (Path p : jars) try { Files.deleteIfExists(p); } catch (Exception ignored) {}
        return out.get(0);
    }

    private static void fetch(Source src, String id, String title, Path dir, List<Path> jars, Set<String> seen, java.util.function.Consumer<String> stage, int depth) throws Exception {
        if (!seen.add(src + ":" + id) || depth > 6) return;
        String mc = minecraft();
        List<String[]> deps = new ArrayList<>(); // {source, id}
        String url, name;
        if (src == Source.MODRINTH) {
            JsonArray versions = get(MODRINTH + "/project/" + id + "/version?loaders=" + enc("[\"fabric\"]") + "&game_versions=" + enc("[\"" + mc + "\"]")).getAsJsonArray();
            JsonObject v = pick(versions, "version_type", "release");
            if (v == null) {
                if (depth == 0) return;
                throw new IllegalStateException("Needs a mod that has no version for " + mc);
            }
            JsonObject file = null;
            for (JsonElement f : v.getAsJsonArray("files")) if (file == null || f.getAsJsonObject().get("primary").getAsBoolean()) file = f.getAsJsonObject();
            if (file == null) return;
            url = str(file, "url");
            name = str(file, "filename");
            for (JsonElement d : v.getAsJsonArray("dependencies")) {
                JsonObject o = d.getAsJsonObject();
                if (!"required".equals(str(o, "dependency_type")) || o.get("project_id").isJsonNull()) continue;
                String pid = str(o, "project_id");
                if (pid.equals(FABRIC_API_MR) && FabricLoader.getInstance().isModLoaded("fabric-api")) continue;
                deps.add(new String[]{"MODRINTH", pid});
            }
        } else {
            JsonArray files = get(CF + "/mods/" + id + "/files?gameVersion=" + enc(mc) + "&modLoaderType=" + CF_FABRIC + "&pageSize=20").getAsJsonObject().getAsJsonArray("data");
            JsonObject f = null;
            for (JsonElement e : files) {
                JsonObject o = e.getAsJsonObject();
                if (o.has("isAvailable") && !o.get("isAvailable").getAsBoolean()) continue;
                if (f == null || (o.get("releaseType").getAsInt() == 1 && f.get("releaseType").getAsInt() != 1)) f = o;
            }
            if (f == null) {
                if (depth == 0) return;
                throw new IllegalStateException("Needs a mod that has no version for " + mc);
            }
            name = str(f, "fileName");
            url = "https://www.curseforge.com/api/v1/mods/" + id + "/files/" + f.get("id").getAsString() + "/download";
            String direct = str(f, "downloadUrl");
            if (!direct.isEmpty()) url = direct;
            JsonArray ds = f.getAsJsonArray("dependencies");
            if (ds != null) for (JsonElement d : ds) {
                JsonObject o = d.getAsJsonObject();
                if (o.get("relationType").getAsInt() != 3) continue; // 3 = required
                int mid = o.get("modId").getAsInt();
                if (mid == FABRIC_API_CF && FabricLoader.getInstance().isModLoaded("fabric-api")) continue;
                deps.add(new String[]{"CURSEFORGE", String.valueOf(mid)});
            }
        }
        stage.accept("Downloading " + (depth == 0 ? title : name));
        Path out = dir.resolve(name.replaceAll("[\\\\/:*?\"<>|]", "_"));
        download(url, out);
        // a library the game already has: not needed
        if (depth > 0 && alreadyLoaded(out)) {
            Files.deleteIfExists(out);
            return;
        }
        jars.add(out);
        for (String[] d : deps) fetch(Source.valueOf(d[0]), d[1], d[1], dir, jars, seen, stage, depth + 1);
    }

    private static boolean alreadyLoaded(Path jar) {
        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            Path fmj = fs.getPath("fabric.mod.json");
            if (!Files.exists(fmj)) return false;
            JsonObject o = JsonParser.parseString(Files.readString(fmj)).getAsJsonObject();
            return FabricLoader.getInstance().isModLoaded(str(o, "id"));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonObject pick(JsonArray list, String typeKey, String want) {
        JsonObject first = null;
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            if (first == null) first = o;
            if (want.equals(str(o, typeKey))) return o;
        }
        return first;
    }

    // ---------------------------------------------------------------- http

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestProperty("User-Agent", "SlimeClient/" + net.slimeclient.SlimeClient.VERSION + " (SlimeWire)");
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        return c;
    }

    /** Opens the URL and follows redirects, also to other hosts (curse.tools and CurseForge's CDN do that). */
    private static HttpURLConnection follow(String url, boolean json) throws Exception {
        HttpURLConnection c = open(url);
        if (json) c.setRequestProperty("Accept", "application/json");
        for (int i = 0; i < 5 && c.getResponseCode() / 100 == 3 && c.getHeaderField("Location") != null; i++) {
            String next = URI.create(c.getURL().toString()).resolve(c.getHeaderField("Location")).toString();
            c = open(next);
            if (json) c.setRequestProperty("Accept", "application/json");
        }
        return c;
    }

    private static JsonElement get(String url) throws Exception {
        HttpURLConnection c = follow(url, true);
        int code = c.getResponseCode();
        if (code != 200) throw new IllegalStateException((url.contains("curse") ? "CurseForge" : "Modrinth") + " answered " + code);
        try (InputStream in = c.getInputStream()) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void download(String url, Path to) throws Exception {
        HttpURLConnection c = follow(url, false);
        if (c.getResponseCode() != 200) throw new IllegalStateException("Download failed (" + c.getResponseCode() + ")");
        Path part = to.resolveSibling(to.getFileName() + ".part");
        try (InputStream in = c.getInputStream()) {
            Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
