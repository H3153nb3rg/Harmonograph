import harmonograph.core.Palette;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Favourites (Android concept section 4): one JSON file per favourite in
 * data/favorites/, schema 1.0 with the resolved palette inline. The Android
 * app reads the same folder (later through cloud sync).
 *
 * A favourite is the picture content: machine, pen with palette, and
 * background. A fingerprint is computed from it and ends the file name
 * (fav_<name>_<fingerprint>.json). That way the favourite toggle can tell
 * whether the current state is already a favourite without comparing files.
 */
public class Favorites {
  public final File dir;

  public Favorites(File dataDir) {
    dir = new File(dataDir, "favorites");
  }

  /** Favourite files, sorted by name. */
  public List<File> files() {
    File[] f = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
    List<File> r = new ArrayList<>();
    if (f != null) r.addAll(Arrays.asList(f));
    r.sort(Comparator.comparing(File::getName));
    return r;
  }

  /** Display name of a favourite file. */
  public static String label(File f) {
    String n = f.getName().replaceAll("\\.json$", "");
    if (n.startsWith("fav_")) n = n.substring(4);
    return n;
  }

  public boolean contains(Params p, Palette resolved) {
    return !find(fingerprint(p, resolved)).isEmpty();
  }

  /** Save the current state as a favourite; returns the file. */
  public File add(Params p, Palette resolved) throws IOException {
    String fp = fingerprint(p, resolved);
    List<File> existing = find(fp);
    if (!existing.isEmpty()) return existing.get(0);
    Params c = p.copy();
    Library.embedPalette(c, resolved);
    dir.mkdirs();
    File f = new File(dir, "fav_" + safe(c.name()) + "_" + fp + ".json");
    java.nio.file.Files.write(f.toPath(), c.json.format(2).getBytes(StandardCharsets.UTF_8));
    return f;
  }

  /** Delete all files with the fingerprint of the current state; returns the count. */
  public int remove(Params p, Palette resolved) {
    int n = 0;
    for (File f : find(fingerprint(p, resolved))) if (f.delete()) n++;
    return n;
  }

  List<File> find(String fp) {
    List<File> r = new ArrayList<>();
    for (File f : files()) if (f.getName().endsWith("_" + fp + ".json")) r.add(f);
    return r;
  }

  /**
   * Fingerprint of the picture content: SHA-1 (first 8 hex digits) over a
   * canonical form of machine, pen (palette resolved) and background.
   * Canonical: keys sorted, numbers as double, name and source do not count.
   */
  public static String fingerprint(Params p, Palette resolved) {
    Params c = p.copy();
    Library.embedPalette(c, resolved);
    c.pen().getJSONObject("palette").remove("ref");
    c.pen().getJSONObject("palette").remove("name");
    StringBuilder sb = new StringBuilder();
    sb.append("machine=");
    canonical(c.machine(), sb);
    sb.append(";pen=");
    canonical(c.pen(), sb);
    sb.append(";background=").append(c.blackBackground() ? "black" : "white");
    try {
      byte[] h = MessageDigest.getInstance("SHA-1").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (int i = 0; i < 4; i++) hex.append(String.format("%02x", h[i] & 255));
      return hex.toString();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  static void canonical(Object v, StringBuilder sb) {
    if (v instanceof JSONObject) {
      JSONObject o = (JSONObject) v;
      List<String> keys = new ArrayList<>();
      for (Object k : o.keys()) keys.add((String) k);
      Collections.sort(keys);
      sb.append('{');
      for (String k : keys) {
        sb.append(k).append(':');
        canonical(o.get(k), sb);
        sb.append(',');
      }
      sb.append('}');
    } else if (v instanceof JSONArray) {
      JSONArray a = (JSONArray) v;
      sb.append('[');
      for (int i = 0; i < a.size(); i++) { canonical(a.get(i), sb); sb.append(','); }
      sb.append(']');
    } else if (v instanceof Number) {
      // round float values (palette) to 6 digits so that 0.4f and 0.4 are equal
      sb.append(String.format(Locale.ROOT, "%.6g", ((Number) v).doubleValue()));
    } else {
      sb.append(String.valueOf(v));
    }
  }

  static String safe(String s) {
    String r = s.replaceAll("[^A-Za-z0-9._-]+", "-");
    return r.isEmpty() ? "ohne-name"
 : r;
  }
}
