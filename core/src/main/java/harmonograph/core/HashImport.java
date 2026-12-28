package harmonograph.core;

/**
 * Read the hash part of an htmlspirograph.com URL (shared core).
 *
 * Field mapping checked against the page source (updateHash/parseHash):
 * live, acceleration, colormode, cutpixels, brightness, Crota, HBx, HBy, Hdist,
 * Lrota, Larm1, Larm2, Rrota, Rarm1, Rarm2, Ext, handlrot, 0 (reserved),
 * hash version, checksum. The platform builds the parameter JSON.
 */
public final class HashImport {
  private HashImport() {}

  public static final int LIVE = 0, ACCELERATION = 1, COLORMODE = 2, CUT = 3, BRIGHTNESS = 4,
    CANVAS_RPM = 5, BASE_X = 6, BASE_Y = 7, HAND_DISTANCE = 8,
    LEFT_RPM = 9, LEFT_ARM1 = 10, LEFT_ARM2 = 11,
    RIGHT_RPM = 12, RIGHT_ARM1 = 13, RIGHT_ARM2 = 14, RIGHT_EXT = 15,
    LEFT_OFFSET_DEG = 16, RESERVED = 17, HASH_VERSION = 18, CHECKSUM = 19;

  /** Pen number in the hash (colormode of the original) -> style name. */
  public static final String[] PEN_STYLES = { "colored", "zebra", "yellow", "analogue", "rainbow" };

  /** Get only the hash part (without "#") from a URL or a hash. */
  public static String hashPart(String urlOrHash) {
    String h = urlOrHash.trim();
    int i = h.indexOf('#');
    return i >= 0 ? h.substring(i + 1) : h;
  }

  /** Numeric values of the hash; at least 17 fields, otherwise IllegalArgumentException. */
  public static double[] parse(String urlOrHash) {
    String[] parts = hashPart(urlOrHash).split(",");
    if (parts.length < 17) throw new IllegalArgumentException("Expected 20 numbers in the hash, found: " + parts.length);
    double[] v = new double[parts.length];
    for (int k = 0; k < parts.length; k++) v[k] = Double.parseDouble(parts[k].trim());
    return v;
  }

  public static String penStyle(int colormode) {
    if (colormode < 0 || colormode >= PEN_STYLES.length) return "colored";
    return PEN_STYLES[colormode];
  }

  /** Machine directly from the hash values (for platforms that need no preset JSON). */
  public static Machine machine(double[] v) {
    Machine m = new Machine();
    m.canvasRpm = v[CANVAS_RPM];
    m.offsetX = v[BASE_X]; m.offsetY = v[BASE_Y]; m.handDistance = v[HAND_DISTANCE];
    m.leftRpm = v[LEFT_RPM]; m.leftArm1 = v[LEFT_ARM1]; m.leftArm2 = v[LEFT_ARM2];
    m.leftOffsetRad = Math.toRadians(v[LEFT_OFFSET_DEG]);
    m.rightRpm = v[RIGHT_RPM]; m.rightArm1 = v[RIGHT_ARM1]; m.rightArm2 = v[RIGHT_ARM2];
    m.rightExt = v[RIGHT_EXT];
    return m;
  }
}
