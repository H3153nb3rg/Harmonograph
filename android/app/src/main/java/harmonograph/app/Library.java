package harmonograph.app;

import android.content.Context;
import android.content.res.AssetManager;
import harmonograph.core.Palette;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Modelle und Paletten der App: alle mitgelieferten Presets aller Modi (Assets aus
 * Harmonograph/data/presets) und Favoriten in filesDir/favorites, im selben
 * Format wie am Desktop (fav_<name>_<fingerabdruck>.json).
 */
final class Library {
  /** Ein darstellbares Modell: Parameter-JSON plus aufgelöste Palette. */
  static final class Entry {
    final String name;
    final JSONObject params;
    final boolean favoriteFile;

    Entry(String name, JSONObject params, boolean favoriteFile) {
      this.name = name;
      this.params = params;
      this.favoriteFile = favoriteFile;
    }
  }

  final List<Entry> presets = new ArrayList<>();
  final List<Entry> favorites = new ArrayList<>();
  final TreeMap<String, JSONObject> palettes = new TreeMap<>();
  final File favoriteDir;

  Library(Context ctx) {
    favoriteDir = new File(ctx.getFilesDir(), "favorites");
    AssetManager am = ctx.getAssets();
    try {
      for (String f : sorted(am.list("palettes"))) {
        JSONObject o = new JSONObject(read(am.open("palettes/" + f)));
        palettes.put(o.optString("name", f.replaceAll("\\.json$", "")), o);
      }
      for (String f : sorted(am.list("presets"))) {
        JSONObject o = AppJson.normalize(new JSONObject(read(am.open("presets/" + f))));
        presets.add(new Entry(o.optString("name", f), o, false));
      }
    } catch (IOException | JSONException e) {
      throw new IllegalStateException("Assets nicht lesbar", e);
    }
    reloadFavorites();
  }

  void reloadFavorites() {
    favorites.clear();
    File[] files = favoriteDir.listFiles((d, n) -> n.endsWith(".json"));
    if (files == null) return;
    Arrays.sort(files);
    for (File f : files) {
      try {
        JSONObject o = AppJson.normalize(new JSONObject(read(new FileInputStream(f))));
        favorites.add(new Entry(o.optString("name", f.getName()), o, true));
      } catch (IOException | JSONException e) {
        // unlesbare Datei überspringen
      }
    }
  }

  List<String> paletteNames() {
    return new ArrayList<>(palettes.keySet());
  }

  /** Palette auflösen wie Library.resolvePalette() am Desktop. */
  Palette resolvePalette(JSONObject params) {
    JSONObject pen = AppJson.obj(params, "pen");
    JSONObject spec = pen.optJSONObject("palette");
    if (spec == null) spec = new JSONObject();
    JSONObject base;
    if (spec.has("stops")) {
      base = spec;
    } else {
      String ref = spec.optString("ref", "default-" + pen.optString("style", "colored"));
      base = palettes.get(ref);
      if (base == null) base = palettes.get("default-colored");
      base = base == null ? new JSONObject() : AppJson.copy(base);
      for (java.util.Iterator<String> it = spec.keys(); it.hasNext(); ) {
        String k = it.next();
        if (!k.equals("ref")) AppJson.put(base, k, spec.opt(k));
      }
    }
    return AppJson.palette(base);
  }

  /**
   * Palette für die Anzeige: wie resolvePalette(), aber dunkle Paletten (etwa
   * "ink") werden auf schwarzem Grund aufgehellt, solange keine Farbvariante
   * gewählt ist. Fingerabdruck und Favoriten nutzen weiter resolvePalette().
   */
  Palette displayPalette(JSONObject params, boolean brightenDark) {
    Palette p = resolvePalette(params);
    if (!brightenDark || !variant(params).equals("original")) return p;
    boolean white = "white".equals(AppJson.obj(params, "export").optString("background", "black"));
    if (!white && p.meanLightness() < DARK_LIGHTNESS) p.applyVariant("hell");
    return p;
  }

  /** Unter dieser mittleren Helligkeit (OKLab L) gilt eine Palette auf Schwarz als zu dunkel. */
  static final double DARK_LIGHTNESS = 0.45;

  /** Gewählte Farbvariante (pen.palette.variant), sonst "original". */
  static String variant(JSONObject params) {
    JSONObject spec = AppJson.obj(params, "pen").optJSONObject("palette");
    return spec == null ? "original" : spec.optString("variant", "original");
  }

  /** Parameter mit anderer Farbvariante derselben Palette (Wischen nach unten). */
  JSONObject withVariant(JSONObject params, String variant) {
    JSONObject c = AppJson.copy(params);
    JSONObject pal = AppJson.obj(AppJson.obj(c, "pen"), "palette");
    if (variant.equals("original")) pal.remove("variant");
    else AppJson.put(pal, "variant", variant);
    return c;
  }

  /** Parameter mit einer anderen Palette aus der Bibliothek (Tippen = nächste Palette). */
  JSONObject withPalette(JSONObject params, String paletteName) {
    JSONObject c = AppJson.copy(params);
    JSONObject pal = new JSONObject();
    AppJson.put(pal, "ref", paletteName);
    String v = variant(params);
    if (!v.equals("original")) AppJson.put(pal, "variant", v); // Variante bleibt beim Wechsel
    AppJson.put(AppJson.obj(c, "pen"), "palette", pal);
    return c;
  }

  boolean isFavorite(JSONObject params) {
    return !findFavorites(AppJson.fingerprint(params, resolvePalette(params))).isEmpty();
  }

  /** Favorit setzen oder aufheben; liefert den neuen Zustand. */
  boolean toggleFavorite(JSONObject params) throws IOException {
    Palette pal = resolvePalette(params);
    String fp = AppJson.fingerprint(params, pal);
    List<File> existing = findFavorites(fp);
    if (!existing.isEmpty()) {
      for (File f : existing) //noinspection ResultOfMethodCallIgnored
        f.delete();
      reloadFavorites();
      return false;
    }
    JSONObject c = AppJson.copy(params);
    JSONObject old = AppJson.obj(c, "pen").optJSONObject("palette");
    JSONObject embedded = AppJson.toJSON(pal);
    if (old != null && old.has("ref")) AppJson.put(embedded, "ref", old.optString("ref"));
    AppJson.put(AppJson.obj(c, "pen"), "palette", embedded);
    if (!favoriteDir.isDirectory() && !favoriteDir.mkdirs()) throw new IOException("Ordner nicht anlegbar: " + favoriteDir);
    String safe = c.optString("name", "ohne-name").replaceAll("[^A-Za-z0-9._-]+", "-");
    File f = new File(favoriteDir, "fav_" + (safe.isEmpty() ? "ohne-name" : safe) + "_" + fp + ".json");
    try (OutputStream out = new FileOutputStream(f)) {
      out.write(c.toString(2).getBytes(StandardCharsets.UTF_8));
    } catch (JSONException e) {
      throw new IOException(e);
    }
    reloadFavorites();
    return true;
  }

  private List<File> findFavorites(String fp) {
    List<File> r = new ArrayList<>();
    File[] files = favoriteDir.listFiles((d, n) -> n.endsWith("_" + fp + ".json"));
    if (files != null) r.addAll(Arrays.asList(files));
    return r;
  }

  private static List<String> sorted(String[] a) {
    List<String> r = new ArrayList<>();
    if (a != null) for (String s : a) if (s.endsWith(".json")) r.add(s);
    Collections.sort(r);
    return r;
  }

  static String read(InputStream in) throws IOException {
    try (InputStream i = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buf = new byte[8192];
      int n;
      while ((n = i.read(buf)) > 0) out.write(buf, 0, n);
      return out.toString("UTF-8");
    }
  }
}
