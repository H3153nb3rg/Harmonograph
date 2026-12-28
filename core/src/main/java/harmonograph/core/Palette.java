package harmonograph.core;

/**
 * Colour palette (concept section 4): colour stops, interpolation and mapping.
 * Shared core: each platform reads and writes the JSON format itself.
 *
 * JSON:
 * { "name": "...", "interpolation": "rgb|hsb|oklab",
 *   "stops": [ { "pos": 0, "color": "#RRGGBB", "alpha": 1 }, ... ],
 *   "mapping": "pathLength|time|angle|radius|speed|curvature",
 *   "cycles": 1, "mirror": false, "phase": 0,
 *   "variant": "original|hell|dunkel|pastell|analog|komplementaer|triadisch" }
 *
 * The variant changes the colour stops harmoniously (in the OKLCh colour space,
 * so hue and chroma stay consistent). Exported palettes contain the already
 * changed stops and no "variant" any more, so nothing is applied twice.
 */
public class Palette {
  public static final int LUT_SIZE = 1024;
  public static final String[] MAPPINGS = { "pathLength", "time", "angle", "radius", "speed", "curvature" };
  public static final String[] INTERPOLATIONS = { "rgb", "hsb", "oklab" };
  /** Harmonious variations of a palette, see {@link #applyVariant(String)}. */
  public static final String[] VARIANTS = { "original", "hell", "dunkel", "pastell", "analog", "komplementaer", "triadisch" };

  public String name = "palette";
  public String interpolation = "rgb";
  public String mapping = "pathLength";
  public double cycles = 1, phase = 0;
  public boolean mirror = false;
  public float[] pos, r, g, b, a;

  /** Colour table: LUT_SIZE entries, r,g,b,a each in the range 0..1 (sRGB). */
  public float[] lut;

  /**
   * Set the colour stops and rebuild the colour table. Colours as 0xRRGGBB,
   * opacity 0..1. Without stops the palette becomes plain white.
   */
  public void setStops(float[] stopPos, int[] rgb, float[] alpha) {
    int n = stopPos == null ? 0 : stopPos.length;
    if (n == 0) {
      pos = new float[] { 0 };
      r = new float[] { 1 }; g = new float[] { 1 }; b = new float[] { 1 }; a = new float[] { 1 };
    } else {
      pos = new float[n]; r = new float[n]; g = new float[n]; b = new float[n]; a = new float[n];
      for (int i = 0; i < n; i++) {
        pos[i] = stopPos[i];
        int c = rgb[i];
        r[i] = ((c >> 16) & 255) / 255f;
        g[i] = ((c >> 8) & 255) / 255f;
        b[i] = (c & 255) / 255f;
        a[i] = alpha[i];
      }
    }
    buildLut();
  }

  /**
   * Change the colour stops harmoniously and rebuild the colour table. In OKLCh
   * (lightness L, chroma C, hue h); the ids stay German for file compatibility:
   *   hell          L' = 0.5 + 0.5 L   (lighter: dark palettes like "ink" on black)
   *   dunkel        L' = 0.6 L         (darker: for a white background)
   *   pastell       L' = 0.78 + 0.2 L, C' = 0.45 C   (pastel)
   *   analog        h' = h + 30°       (analogous)
   *   komplementaer h' = h + 180°      (complementary)
   *   triadisch     h' = h + 120°      (triadic)
   * Unknown names and "original" leave the palette unchanged.
   */
  public void applyVariant(String variant) {
    if (variant == null || variant.equals("original") || pos == null) return;
    for (int i = 0; i < pos.length; i++) {
      float[] lab = toOklab(r[i], g[i], b[i]);
      double L = lab[0], C = Math.hypot(lab[1], lab[2]), h = Math.atan2(lab[2], lab[1]);
      switch (variant) {
        case "hell": L = 0.5 + 0.5 * L; break;
        case "dunkel": L = 0.6 * L; break;
        case "pastell": L = 0.78 + 0.2 * L; C *= 0.45; break;
        case "analog": h += Math.toRadians(30); break;
        case "komplementaer": h += Math.PI; break;
        case "triadisch": h += Math.toRadians(120); break;
        default: return;
      }
      float[] out = new float[4];
      fromOklab((float) L, (float) (C * Math.cos(h)), (float) (C * Math.sin(h)), out);
      // round to 8 bits: that way the export (#rrggbb) gives exactly the same palette again
      r[i] = Math.round(out[0] * 255) / 255f;
      g[i] = Math.round(out[1] * 255) / 255f;
      b[i] = Math.round(out[2] * 255) / 255f;
    }
    buildLut();
  }

  /** Mean lightness of the stops (OKLab L, 0 = black, 1 = white). */
  public double meanLightness() {
    double s = 0;
    for (int i = 0; i < pos.length; i++) s += toOklab(r[i], g[i], b[i])[0];
    return pos.length == 0 ? 1 : s / pos.length;
  }

  /** Colour of stop i as "#rrggbb". */
  public String stopHex(int i) {
    return String.format("#%02x%02x%02x", Math.round(r[i] * 255), Math.round(g[i] * 255), Math.round(b[i] * 255));
  }

  public static int parseHex(String s) {
    s = s.trim();
    if (s.startsWith("#")) s = s.substring(1);
    if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
    return (int) Long.parseLong(s, 16);
  }

  public void buildLut() {
    lut = new float[LUT_SIZE * 4];
    float[] c = new float[4];
    for (int i = 0; i < LUT_SIZE; i++) {
      sample(i / (float) (LUT_SIZE - 1), c);
      System.arraycopy(c, 0, lut, i * 4, 4);
    }
  }

  /** Interpolate the colour at position u (0..1) over the stops. */
  void sample(float u, float[] out) {
    int n = pos.length;
    if (u <= pos[0] || n == 1) { set(out, 0); return; }
    if (u >= pos[n - 1]) { set(out, n - 1); return; }
    int i = 0;
    while (i < n - 2 && u > pos[i + 1]) i++;
    float span = pos[i + 1] - pos[i];
    float f = span <= 0 ? 0 : (u - pos[i]) / span;
    out[3] = a[i] + (a[i + 1] - a[i]) * f;
    if ("hsb".equals(interpolation)) {
      float[] h0 = rgbToHsb(r[i], g[i], b[i]), h1 = rgbToHsb(r[i + 1], g[i + 1], b[i + 1]);
      float dh = h1[0] - h0[0];
      if (dh > 0.5f) dh -= 1; else if (dh < -0.5f) dh += 1;
      float h = h0[0] + dh * f;
      h -= (float) Math.floor(h);
      hsbToRgb(h, h0[1] + (h1[1] - h0[1]) * f, h0[2] + (h1[2] - h0[2]) * f, out);
    } else if ("oklab".equals(interpolation)) {
      float[] l0 = toOklab(r[i], g[i], b[i]), l1 = toOklab(r[i + 1], g[i + 1], b[i + 1]);
      fromOklab(l0[0] + (l1[0] - l0[0]) * f, l0[1] + (l1[1] - l0[1]) * f, l0[2] + (l1[2] - l0[2]) * f, out);
    } else {
      out[0] = r[i] + (r[i + 1] - r[i]) * f;
      out[1] = g[i] + (g[i + 1] - g[i]) * f;
      out[2] = b[i] + (b[i + 1] - b[i]) * f;
    }
  }

  void set(float[] out, int i) { out[0] = r[i]; out[1] = g[i]; out[2] = b[i]; out[3] = a[i]; }

  /** Map a mapping value (0..1, before repetition) to a LUT index. */
  public int index(double u) {
    double v = u * cycles + phase;
    v -= Math.floor(v);
    if (mirror) { v *= 2; if (v > 1) v = 2 - v; }
    int i = (int) Math.round(v * (LUT_SIZE - 1));
    return Math.max(0, Math.min(LUT_SIZE - 1, i));
  }

  // ---- colour spaces ----
  static float[] rgbToHsb(float r, float g, float b) {
    float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
    float h = 0, s = max == 0 ? 0 : (max - min) / max, v = max;
    float d = max - min;
    if (d > 0) {
      if (max == r) h = ((g - b) / d) / 6f;
      else if (max == g) h = ((b - r) / d + 2) / 6f;
      else h = ((r - g) / d + 4) / 6f;
      if (h < 0) h += 1;
    }
    return new float[] { h, s, v };
  }

  static void hsbToRgb(float h, float s, float v, float[] out) {
    float hh = (h - (float) Math.floor(h)) * 6f;
    int i = (int) hh;
    float f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
    switch (i % 6) {
      case 0: out[0] = v; out[1] = t; out[2] = p; break;
      case 1: out[0] = q; out[1] = v; out[2] = p; break;
      case 2: out[0] = p; out[1] = v; out[2] = t; break;
      case 3: out[0] = p; out[1] = q; out[2] = v; break;
      case 4: out[0] = t; out[1] = p; out[2] = v; break;
      default: out[0] = v; out[1] = p; out[2] = q; break;
    }
  }

  static float lin(float c) { return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4); }
  static float gam(float c) {
    c = Math.max(0, Math.min(1, c));
    return c <= 0.0031308f ? c * 12.92f : (float) (1.055 * Math.pow(c, 1 / 2.4) - 0.055);
  }

  static float[] toOklab(float r, float g, float b) {
    float lr = lin(r), lg = lin(g), lb = lin(b);
    double l = Math.cbrt(0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb);
    double m = Math.cbrt(0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb);
    double s = Math.cbrt(0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb);
    return new float[] {
      (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s),
      (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s),
      (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s) };
  }

  static void fromOklab(float L, float A, float B, float[] out) {
    double l = L + 0.3963377774 * A + 0.2158037573 * B;
    double m = L - 0.1055613458 * A - 0.0638541728 * B;
    double s = L - 0.0894841775 * A - 1.2914855480 * B;
    l = l * l * l; m = m * m * m; s = s * s * s;
    out[0] = gam((float) (4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s));
    out[1] = gam((float) (-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s));
    out[2] = gam((float) (-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s));
  }
}
