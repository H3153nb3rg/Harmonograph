import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Presets und Paletten aus dem data-Ordner, Laden aus Dateien
 * (JSON, PNG, SVG) und Import von htmlspirograph-URLs.
 */
public class Library {
  public final File presetDir, paletteDir;
  public final TreeMap<String, File> presets = new TreeMap<>();
  public final TreeMap<String, JSONObject> palettes = new TreeMap<>();

  public static final String PNG_KEY = "harmonograph:params";

  public Library(File dataDir) {
    presetDir = new File(dataDir, "presets");
    paletteDir = new File(dataDir, "palettes");
    reload();
  }

  public void reload() {
    presets.clear();
    palettes.clear();
    File[] pf = presetDir.listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
    if (pf != null) for (File f : pf) presets.put(f.getName().replaceAll("\\.json$", ""), f);
    File[] cf = paletteDir.listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
    if (cf != null) for (File f : cf) {
      try {
        JSONObject o = JSONObject.parse(read(f));
        palettes.put(o.getString("name", f.getName().replaceAll("\\.json$", "")), o);
      } catch (Exception e) {
        System.err.println("Palette nicht lesbar: " + f + ": " + e);
      }
    }
  }

  public List<String> presetNames() { return new ArrayList<>(presets.keySet()); }
  public List<String> paletteNames() { return new ArrayList<>(palettes.keySet()); }

  public Params loadPreset(String name) throws IOException {
    File f = presets.get(name);
    if (f == null) throw new IOException("Preset nicht gefunden: " + name);
    return new Params(JSONObject.parse(read(f)));
  }

  /** Parameter aus Preset-JSON, Sidecar-JSON, PNG oder SVG laden. */
  public Params loadFile(File f) throws IOException {
    String n = f.getName().toLowerCase();
    String json;
    if (n.endsWith(".png")) json = PngIO.readText(f, PNG_KEY);
    else if (n.endsWith(".svg")) json = SvgWriter.readParams(f);
    else json = read(f);
    if (json == null) throw new IOException("Keine Harmonograph-Parameter in " + f.getName());
    JSONObject o = JSONObject.parse(json);
    o.remove("exportInfo"); // Sidecar: Exportinfos gehören nicht zu den Parametern
    return new Params(o);
  }

  /** Palette auflösen: Referenz aus der Bibliothek plus Überschreibungen aus pen.palette. */
  public Palette resolvePalette(Params p) {
    JSONObject spec = p.pen().getJSONObject("palette");
    if (spec == null) spec = new JSONObject();
    JSONObject base;
    if (spec.hasKey("stops")) base = spec;
    else {
      String ref = spec.getString("ref", "default-" + p.pen().getString("style", "colored"));
      base = palettes.get(ref);
      if (base == null) base = palettes.get("default-colored");
      if (base == null) base = new JSONObject();
      base = JSONObject.parse(base.toString());
      for (Object k : spec.keys()) {
        String key = (String) k;
        if (key.equals("ref")) continue;
        base.put(key, spec.get(key));
      }
    }
    return Palette.fromJSON(base);
  }

  /** Aufgelöste Palette inline in die Parameter schreiben (Export, Konzept 4). */
  public static void embedPalette(Params p, Palette pal) {
    JSONObject old = p.pen().getJSONObject("palette");
    JSONObject o = pal.toJSON();
    if (old != null && old.hasKey("ref")) o.setString("ref", old.getString("ref"));
    p.pen().setJSONObject("palette", o);
  }

  /**
   * htmlspirograph-URL (oder nur der Hash) in Parameter umwandeln.
   * Feldzuordnung laut Konzept Abschnitt 2, nicht am Original-Skript geprüft.
   */
  public static Params fromHash(String urlOrHash, String name) {
    String h = urlOrHash.trim();
    int i = h.indexOf('#');
    if (i >= 0) h = h.substring(i + 1);
    String[] parts = h.split(",");
    if (parts.length < 17) throw new IllegalArgumentException("Erwarte 20 Zahlen im Hash, gefunden: " + parts.length);
    double[] v = new double[parts.length];
    for (int k = 0; k < parts.length; k++) v[k] = Double.parseDouble(parts[k].trim());

    JSONObject o = new JSONObject();
    o.setString("schemaVersion", Params.SCHEMA_VERSION);
    o.setString("type", "harmonograph-preset");
    o.setString("name", name);
    JSONObject src = new JSONObject();
    src.setString("site", "htmlspirograph.com");
    src.setString("url", urlOrHash.contains("#") ? urlOrHash.trim() : "https://htmlspirograph.com/#" + h);
    JSONArray raw = new JSONArray();
    for (double d : v) raw.append(d);
    src.setJSONArray("rawHash", raw);
    src.setBoolean("mappingVerified", false);
    o.setJSONObject("source", src);

    JSONObject m = new JSONObject();
    m.setDouble("canvasRotationRpm", v[5]);
    JSONObject b = new JSONObject();
    b.setDouble("offsetX", v[6]); b.setDouble("offsetY", v[7]); b.setDouble("handDistance", v[8]);
    m.setJSONObject("base", b);
    JSONObject l = new JSONObject();
    l.setDouble("speedRpm", v[9]); l.setDouble("arm1Length", v[10]); l.setDouble("arm2Length", v[11]);
    l.setDouble("offsetAngleDeg", v[16]);
    m.setJSONObject("leftHand", l);
    JSONObject r = new JSONObject();
    r.setDouble("speedRpm", v[12]); r.setDouble("arm1Length", v[13]); r.setDouble("arm2Length", v[14]);
    r.setDouble("arm2Extension", v[15]);
    m.setJSONObject("rightHand", r);
    o.setJSONObject("machine", m);

    int style = (int) Math.max(0, Math.min(Params.PEN_STYLES.length - 1, v[2]));
    JSONObject pen = new JSONObject();
    pen.setString("style", Params.PEN_STYLES[style]);
    // Feld 5 (Helligkeit) wird nicht übernommen, es bleibt nur in rawHash.
    JSONObject pal = new JSONObject();
    pal.setString("ref", "default-" + Params.PEN_STYLES[style]);
    pen.setJSONObject("palette", pal);
    o.setJSONObject("pen", pen);

    JSONObject rd = new JSONObject();
    rd.setBoolean("live", v[0] != 0);
    rd.setDouble("acceleration", v[1]);
    rd.setBoolean("cutOutsidePixels", v[3] != 0);
    o.setJSONObject("render", rd);

    if (v.length > 17) {
      JSONObject un = new JSONObject();
      for (int k = 17; k < v.length; k++) un.setDouble("f" + (k + 1), v[k]);
      o.setJSONObject("unmapped", un);
    }
    return new Params(o);
  }

  static String read(File f) throws IOException {
    return new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
  }
}
