import harmonograph.core.Palette;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Favoriten (Android-Konzept Abschnitt 4): eine JSON-Datei pro Favorit in
 * data/favorites/, Schema 1.0 mit aufgelöster Palette inline. Die Android-App
 * liest denselben Ordner (später per Cloud-Sync).
 *
 * Ein Favorit ist der Bildinhalt: Maschine, Stift samt Palette und Hintergrund.
 * Daraus wird ein Fingerabdruck berechnet; der Dateiname endet darauf
 * (fav_<name>_<fingerabdruck>.json). So erkennt der Herz-Schalter ohne
 * Dateivergleich, ob der aktuelle Stand schon ein Favorit ist.
 */
public class Favorites {
  public final File dir;

  public Favorites(File dataDir) {
    dir = new File(dataDir, "favorites");
  }

  /** Favoriten-Dateien, nach Name sortiert. */
  public List<File> files() {
    File[] f = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
    List<File> r = new ArrayList<>();
    if (f != null) r.addAll(Arrays.asList(f));
    r.sort(Comparator.comparing(File::getName));
    return r;
  }

  /** Anzeigename einer Favoriten-Datei. */
  public static String label(File f) {
    String n = f.getName().replaceAll("\\.json$", "");
    if (n.startsWith("fav_")) n = n.substring(4);
    return n;
  }

  public boolean contains(Params p, Palette resolved) {
    return !find(fingerprint(p, resolved)).isEmpty();
  }

  /** Aktuellen Stand als Favorit speichern; liefert die Datei. */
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

  /** Alle Dateien mit dem Fingerabdruck des aktuellen Stands löschen; liefert die Anzahl. */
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
   * Fingerabdruck des Bildinhalts: SHA-1 (erste 8 Hex-Zeichen) über eine
   * kanonische Form von machine, pen (Palette aufgelöst) und Hintergrund.
   * Kanonisch: Schlüssel sortiert, Zahlen als double, Name und Quelle zählen nicht.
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
      // float-Werte (Palette) auf 6 Stellen runden, damit 0.4f und 0.4 gleich sind
      sb.append(String.format(Locale.ROOT, "%.6g", ((Number) v).doubleValue()));
    } else {
      sb.append(String.valueOf(v));
    }
  }

  static String safe(String s) {
    String r = s.replaceAll("[^A-Za-z0-9._-]+", "-");
    return r.isEmpty() ? "ohne-name" : r;
  }
}
