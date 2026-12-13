import harmonograph.core.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import processing.data.JSONObject;

/**
 * Export in voller Größe (Konzept 6.1 bis 6.3): PNG 16 Bit mit 360 dpi,
 * SVG und Sidecar-JSON, alle mit demselben Dateistamm im Ordner images/.
 */
public class Exporter {
  public volatile double progress;
  public volatile String status = "";
  public volatile boolean running;
  public volatile String lastStem;
  public volatile String error;

  /** Dateistamm harmonograph_yyyyMMdd-HHmmss_preset (Lokalzeit), bei Kollision mit -2, -3 ... */
  public static String makeStem(File dir, String preset) {
    String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
    String safe = preset.replaceAll("[^A-Za-z0-9._-]", "_");
    String stem = "harmonograph_" + ts + "_" + safe;
    String s = stem;
    int n = 2;
    while (exists(dir, s)) s = stem + "-" + (n++);
    return s;
  }

  static boolean exists(File dir, String stem) {
    for (String ext : new String[] { ".png", ".svg", ".json", ".mp4" })
      if (new File(dir, stem + ext).exists()) return true;
    return false;
  }

  /** Exportiert PNG, SVG und JSON. Läuft synchron; für die UI in einem Thread starten. */
  public void exportAll(Params input, Library lib, File dir, boolean png, boolean svg) throws IOException {
    running = true; error = null; progress = 0;
    try {
      dir.mkdirs();
      long t0 = System.currentTimeMillis();
      Params p = input.copy();
      Palette pal = lib.resolvePalette(p);
      Library.embedPalette(p, pal);
      Generator m = CoreJson.generator(p.machine());
      status = "Analyse";
      Analysis a = Analysis.of(m, p.render().getDouble("maxMinutes", 5000));
      String stem = makeStem(dir, p.name());
      lastStem = stem;
      String json = p.toJSONString();
      int size = p.exportSizePx();
      double dpi = p.export().getDouble("dpi", 360);

      if (png) {
        status = "PNG rendern (" + size + " × " + size + " px)";
        Drawing d = new Drawing(p, m, a, pal, size);
        d.drawAll(v -> progress = v * 0.6);
        status = "PNG schreiben";
        Map<String, String> text = new LinkedHashMap<>();
        text.put("Software", Params.SOFTWARE);
        text.put("Creation Time", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        text.put("Title", p.name());
        PngIO.write16(new File(dir, stem + ".png"), d.raster, dpi, text, Library.PNG_KEY, json,
          v -> progress = 0.6 + v * 0.25);
      }
      if (svg) {
        status = "SVG schreiben";
        SvgWriter.write(new File(dir, stem + ".svg"), p, m, a, pal, json, v -> progress = 0.85 + v * 0.13);
      }

      status = "JSON schreiben";
      JSONObject side = JSONObject.parse(json);
      JSONObject info = new JSONObject();
      info.setInt("widthPx", size);
      info.setInt("heightPx", size);
      info.setDouble("dpi", dpi);
      info.setDouble("sizeCm", p.export().getDouble("sizeCm", 42));
      info.setInt("bitDepth", 16);
      info.setString("colorSpace", "sRGB");
      info.setLong("renderMs", System.currentTimeMillis() - t0);
      info.setString("software", Params.SOFTWARE);
      info.setString("created", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
      info.setDouble("periodMinutes", a.period);
      info.setBoolean("periodTruncated", a.truncated);
      info.setLong("impossiblePositions", a.gaps);
      side.setJSONObject("exportInfo", info);
      java.nio.file.Files.write(new File(dir, stem + ".json").toPath(),
        side.format(2).getBytes(StandardCharsets.UTF_8));
      progress = 1;
      status = "Gespeichert: " + stem;
    } catch (IOException | RuntimeException e) {
      error = e.toString();
      status = "Fehler: " + e.getMessage();
      throw e;
    } finally {
      running = false;
    }
  }
}
