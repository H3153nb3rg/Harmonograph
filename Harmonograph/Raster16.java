/**
 * Own rasterizer with 16 bits per channel (sRGB).
 *
 * Preview, PNG export and video all draw with it, only at different sizes.
 * That way the preview looks exactly like the export.
 *
 * Lines are drawn as a polyline with a 1 px soft edge and blended straight
 * into the image (normal, add, multiply).
 */
public class Raster16 {
  public final int w, h;
  /** RGB, 0..65535 per channel (Java char is unsigned 16 bit). */
  public final char[] data;

  private float cr, cg, cb, ca;
  private int blend; // 0 normal, 1 add, 2 multiply
  private boolean clipCircle;
  private float clipCx, clipCy, clipR2;

  public Raster16(int w, int h) {
    this.w = w; this.h = h;
    data = new char[w * h * 3];
  }

  public void clear(float r, float g, float b) {
    char cr = (char) Math.round(r * 65535), cg = (char) Math.round(g * 65535), cb = (char) Math.round(b * 65535);
    for (int i = 0; i < data.length; i += 3) { data[i] = cr; data[i + 1] = cg; data[i + 2] = cb; }
  }

  public void setBlend(String mode) {
    blend = "add".equals(mode) ? 1 : "multiply".equals(mode) ? 2 : 0;
  }

  /** Draw only inside a circle ("cut outside pixels"). */
  public void setClipCircle(boolean on, float cx, float cy, float r) {
    clipCircle = on; clipCx = cx; clipCy = cy; clipR2 = r * r;
  }

  /** Set the colour for the following segments. */
  public void setColor(float r, float g, float b, float a) {
    cr = r; cg = g; cb = b; ca = a;
  }

  /**
   * Draw a segment (pixel coordinates) with half stroke width hw.
   * Each segment covers only the pixels whose centre lies in its half-open
   * range [start, end) along the line. Consecutive segments of a polyline
   * therefore do not overlap (no bright joints), while crossings of different
   * parts of the curve still add up as intended.
   */
  public void segment(double x0, double y0, double x1, double y1, double hw) {
    double dx = x1 - x0, dy = y1 - y0;
    double l2 = dx * dx + dy * dy;
    if (l2 < 1e-18) return;
    double rHw = hw < 0.5 ? 0.5 : hw;
    double edge = rHw + 0.5;
    // thin lines: scale coverage to the area instead of vanishing
    double peak = Math.min(1, 2 * hw);
    int minX = (int) Math.floor(Math.min(x0, x1) - edge), maxX = (int) Math.ceil(Math.max(x0, x1) + edge);
    int minY = (int) Math.floor(Math.min(y0, y1) - edge), maxY = (int) Math.ceil(Math.max(y0, y1) + edge);
    if (maxX < 0 || maxY < 0 || minX >= w || minY >= h) return;
    if (minX < 0) minX = 0; if (minY < 0) minY = 0;
    if (maxX >= w) maxX = w - 1; if (maxY >= h) maxY = h - 1;
    double inv = 1 / l2;
    double len = Math.sqrt(l2);
    double nx = -dy / len, ny = dx / len;
    final float k = 1f / 65535f;
    for (int py = minY; py <= maxY; py++) {
      double cy = py + 0.5;
      int row = py * w;
      for (int px = minX; px <= maxX; px++) {
        double cx = px + 0.5;
        double t = ((cx - x0) * dx + (cy - y0) * dy) * inv;
        if (t < 0 || t >= 1) continue;
        double d = Math.abs((cx - x0) * nx + (cy - y0) * ny);
        if (d >= edge) continue;
        double cov = edge - d;
        if (cov > 1) cov = 1;
        cov *= peak;
        if (clipCircle) {
          double qx = cx - clipCx, qy = cy - clipCy;
          if (qx * qx + qy * qy > clipR2) continue;
        }
        float a = (float) cov * ca;
        if (a > 1) a = 1;
        int j = (row + px) * 3;
        float dr = data[j] * k, dg = data[j + 1] * k, db = data[j + 2] * k;
        switch (blend) {
          case 1:
            dr += cr * a; dg += cg * a; db += cb * a;
            break;
          case 2:
            dr = dr * (1 - a) + dr * cr * a; dg = dg * (1 - a) + dg * cg * a; db = db * (1 - a) + db * cb * a;
            break;
          default:
            dr = dr * (1 - a) + cr * a; dg = dg * (1 - a) + cg * a; db = db * (1 - a) + cb * a;
        }
        data[j] = q(dr); data[j + 1] = q(dg); data[j + 2] = q(db);
      }
    }
  }

  /** Compatibility: there is no buffered run any more. */
  public void flush() { }

  private static char q(float v) {
    if (v <= 0) return 0;
    if (v >= 1) return 65535;
    return (char) (v * 65535f + 0.5f);
  }

  /** Convert to 8-bit ARGB (screen, video). */

  public void toARGB(int[] out) {
    for (int i = 0, j = 0; i < out.length; i++, j += 3) {
      out[i] = 0xff000000 | ((data[j] >> 8) << 16) | ((data[j + 1] >> 8) << 8) | (data[j + 2] >> 8);
    }
  }
}
