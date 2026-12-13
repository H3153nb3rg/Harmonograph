import harmonograph.core.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Eigener SVG-Writer (Konzept 6.2): Einheiten in mm, Kurve in Gruppen gleicher
 * Farbe zerlegt (256 Stufen), je Farbe ein &lt;path&gt;, vereinfacht mit
 * Douglas-Peucker. Parameter-JSON steht in &lt;metadata&gt;.
 * Mit export.svgMono entsteht ein einziger schwarzer, deckender Pfad auf weißem
 * Grund (z. B. für Plotter), Palette, Hintergrund und Mischmodus werden ignoriert.
 */
public class SvgWriter {
  public static final String NS = "https://github.com/H3153nb3rg/Harmonograph";
  static final int LEVELS = 256;

  public static void write(File file, Params params, Generator m, Analysis a, Palette pal,
      String json, PngIO.Progress progress) throws IOException {
    double sizeMm = params.export().getDouble("sizeCm", 42) * 10.0;
    double scale = a.scale(sizeMm, params.marginRel(), params.zoom());
    double tolMm = 0.05;
    PathTracer pt = new PathTracer(m, a.period, 0.1 / scale);
    StringBuilder[] groups = new StringBuilder[LEVELS];
    float af = params.alphaFactor();
    boolean mono = params.svgMono();

    double[] run = new double[1 << 12];
    int runN = 0;
    int runLevel = -1;
    long n = 0;
    double lastX = 0, lastY = 0;
    while (pt.next()) {
      double x = sizeMm / 2 + pt.x * scale, y = sizeMm / 2 + pt.y * scale; // y nach unten wie im Original
      if (!pt.connected) {
        emit(groups, runLevel, run, runN, tolMm);
        runN = 0; runLevel = -1;
      } else {
        int level = mono ? 0 : pal.index(Drawing.mappingValue(pal.mapping, pt, a)) * LEVELS / Palette.LUT_SIZE;
        if (level != runLevel) {
          emit(groups, runLevel, run, runN, tolMm);
          runN = 0; runLevel = level;
          run[runN++] = lastX; run[runN++] = lastY;
        }
        if (runN + 2 > run.length) run = java.util.Arrays.copyOf(run, run.length * 2);
        run[runN++] = x; run[runN++] = y;
      }
      lastX = x; lastY = y;
      if (progress != null && (++n & 0xffff) == 0) progress.update(pt.progress() * 0.9);
    }
    emit(groups, runLevel, run, runN, tolMm);

    boolean black = !mono && params.blackBackground();
    String blend = params.blendMode();
    String mix = mono ? null : "add".equals(blend) ? "plus-lighter" : "multiply".equals(blend) ? "multiply" : null;
    double sw = params.strokeWidthRel() * sizeMm;

    try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 20)) {
      w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
      w.write(String.format(Locale.ROOT,
        "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:harmonograph=\"%s\" width=\"%smm\" height=\"%smm\" viewBox=\"0 0 %s %s\">\n",
        NS, num(sizeMm), num(sizeMm), num(sizeMm), num(sizeMm)));
      w.write("<metadata>\n<harmonograph:params><![CDATA[");
      w.write(json.replace("]]>", "]]]]><![CDATA[>"));
      w.write("]]></harmonograph:params>\n</metadata>\n");
      w.write(String.format(Locale.ROOT, "<rect width=\"%s\" height=\"%s\" fill=\"%s\"/>\n",
        num(sizeMm), num(sizeMm), black ? "#000000" : "#ffffff"));
      String clip = "";
      if (params.cut()) {
        w.write(String.format(Locale.ROOT, "<defs><clipPath id=\"cut\"><circle cx=\"%s\" cy=\"%s\" r=\"%s\"/></clipPath></defs>\n",
          num(sizeMm / 2), num(sizeMm / 2), num(sizeMm / 2)));
        clip = " clip-path=\"url(#cut)\"";
      }
      w.write(String.format(Locale.ROOT,
        "<g fill=\"none\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke-width=\"%s\"%s%s>\n",
        num(sw), clip, mix != null ? " style=\"isolation:isolate\"" : ""));
      if (mono) {
        if (groups[0] != null) {
          w.write("<path stroke=\"#000000\" d=\"");
          w.append(groups[0]);
          w.write("\"/>\n");
        }
      } else for (int lv = 0; lv < LEVELS; lv++) {
        if (groups[lv] == null) continue;
        int k = (lv * Palette.LUT_SIZE / LEVELS) * 4;
        float[] l = pal.lut;
        int r = Math.round(l[k] * 255), g = Math.round(l[k + 1] * 255), b = Math.round(l[k + 2] * 255);
        float alpha = Math.min(1f, l[k + 3] * af);
        w.write(String.format(Locale.ROOT, "<path stroke=\"#%02x%02x%02x\" stroke-opacity=\"%s\"%s d=\"",
          r, g, b, num(alpha), mix != null ? " style=\"mix-blend-mode:" + mix + "\"" : ""));
        w.append(groups[lv]);
        w.write("\"/>\n");
      }
      w.write("</g>\n</svg>\n");
    }
    if (progress != null) progress.update(1);
  }

  static void emit(StringBuilder[] groups, int level, double[] pts, int n, double tol) {
    if (level < 0 || n < 4) return;
    int count = n / 2;
    boolean[] keep = new boolean[count];
    keep[0] = keep[count - 1] = true;
    simplify(pts, 0, count - 1, tol * tol, keep);
    StringBuilder sb = groups[level];
    if (sb == null) sb = groups[level] = new StringBuilder();
    boolean first = true;
    for (int i = 0; i < count; i++) {
      if (!keep[i]) continue;
      sb.append(first ? 'M' : 'L').append(num(pts[i * 2])).append(' ').append(num(pts[i * 2 + 1]));
      first = false;
    }
  }

  /** Douglas-Peucker, iterativ (keine tiefe Rekursion bei langen Läufen). */
  static void simplify(double[] p, int first, int last, double tol2, boolean[] keep) {
    int[] stack = new int[64];
    int sp = 0;
    stack[sp++] = first; stack[sp++] = last;
    while (sp > 0) {
      int b = stack[--sp], a = stack[--sp];
      if (b <= a + 1) continue;
      double ax = p[a * 2], ay = p[a * 2 + 1], bx = p[b * 2], by = p[b * 2 + 1];
      double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
      double maxD = -1; int idx = -1;
      for (int i = a + 1; i < b; i++) {
        double px = p[i * 2] - ax, py = p[i * 2 + 1] - ay;
        double d2;
        if (l2 < 1e-18) d2 = px * px + py * py;
        else {
          double t = (px * dx + py * dy) / l2;
          t = Math.max(0, Math.min(1, t));
          double ex = px - t * dx, ey = py - t * dy;
          d2 = ex * ex + ey * ey;
        }
        if (d2 > maxD) { maxD = d2; idx = i; }
      }
      if (maxD > tol2) {
        keep[idx] = true;
        if (sp + 4 > stack.length) stack = java.util.Arrays.copyOf(stack, stack.length * 2);
        stack[sp++] = a; stack[sp++] = idx;
        stack[sp++] = idx; stack[sp++] = b;
      }
    }
  }

  static String num(double v) {
    String s = String.format(Locale.ROOT, "%.3f", v);
    int e = s.length();
    while (e > 0 && s.charAt(e - 1) == '0') e--;
    if (e > 0 && s.charAt(e - 1) == '.') e--;
    s = s.substring(0, e);
    return s.equals("-0") ? "0" : s;
  }

  /** Parameter-JSON aus einer SVG-Datei lesen, sonst null. */
  public static String readParams(File file) throws IOException {
    String s = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    int a = s.indexOf("<harmonograph:params>");
    int b = s.indexOf("</harmonograph:params>");
    if (a < 0 || b < 0) return null;
    String inner = s.substring(a + "<harmonograph:params>".length(), b);
    StringBuilder out = new StringBuilder();
    int i = 0;
    while (i < inner.length()) {
      int c0 = inner.indexOf("<![CDATA[", i);
      if (c0 < 0) { out.append(inner.substring(i)); break; }
      out.append(inner, i, c0);
      int c1 = inner.indexOf("]]>", c0);
      out.append(inner, c0 + 9, c1);
      i = c1 + 3;
    }
    return out.toString().trim();
  }
}
