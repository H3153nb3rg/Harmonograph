import harmonograph.core.Machine;
import harmonograph.core.Palette;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Brücke zwischen dem Parameter-JSON des Sketches (Processing-JSON) und dem
 * gemeinsamen Rechenkern in core/ (harmonograph-core.jar im code-Ordner).
 */
public final class CoreJson {
  private CoreJson() {}

  public static Machine machine(JSONObject machine) {
    Machine m = new Machine();
    m.canvasRpm = machine.getDouble("canvasRotationRpm", 0);
    JSONObject b = machine.getJSONObject("base");
    m.offsetX = b.getDouble("offsetX", 0);
    m.offsetY = b.getDouble("offsetY", -500);
    m.handDistance = b.getDouble("handDistance", 600);
    JSONObject l = machine.getJSONObject("leftHand");
    m.leftRpm = l.getDouble("speedRpm", 1);
    m.leftArm1 = l.getDouble("arm1Length", 100);
    m.leftArm2 = l.getDouble("arm2Length", 600);
    m.leftOffsetRad = Math.toRadians(l.getDouble("offsetAngleDeg", 0));
    JSONObject r = machine.getJSONObject("rightHand");
    m.rightRpm = r.getDouble("speedRpm", 1);
    m.rightArm1 = r.getDouble("arm1Length", 100);
    m.rightArm2 = r.getDouble("arm2Length", 600);
    m.rightExt = r.getDouble("arm2Extension", 0);
    return m;
  }

  public static Palette palette(JSONObject o) {
    Palette p = new Palette();
    p.name = o.getString("name", "palette");
    p.interpolation = o.getString("interpolation", "rgb");
    p.mapping = o.getString("mapping", "pathLength");
    p.cycles = o.getDouble("cycles", 1);
    p.phase = o.getDouble("phase", 0);
    p.mirror = o.getBoolean("mirror", false);
    JSONArray st = o.getJSONArray("stops");
    int n = st == null ? 0 : st.size();
    float[] pos = new float[n], alpha = new float[n];
    int[] rgb = new int[n];
    for (int i = 0; i < n; i++) {
      JSONObject s = st.getJSONObject(i);
      pos[i] = (float) s.getDouble("pos", n == 1 ? 0 : (double) i / (n - 1));
      rgb[i] = Palette.parseHex(s.getString("color", "#ffffff"));
      alpha[i] = (float) s.getDouble("alpha", 1);
    }
    p.setStops(pos, rgb, alpha);
    return p;
  }

  public static JSONObject toJSON(Palette pal) {
    JSONObject o = new JSONObject();
    o.setString("name", pal.name);
    o.setString("interpolation", pal.interpolation);
    o.setString("mapping", pal.mapping);
    o.setDouble("cycles", pal.cycles);
    o.setBoolean("mirror", pal.mirror);
    o.setDouble("phase", pal.phase);
    JSONArray st = new JSONArray();
    for (int i = 0; i < pal.pos.length; i++) {
      JSONObject s = new JSONObject();
      s.setDouble("pos", pal.pos[i]);
      s.setString("color", pal.stopHex(i));
      s.setDouble("alpha", pal.a[i]);
      st.append(s);
    }
    o.setJSONArray("stops", st);
    return o;
  }
}
