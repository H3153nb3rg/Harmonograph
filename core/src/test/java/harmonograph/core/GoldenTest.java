package harmonograph.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Abgleichtest des Rechenkerns gegen Referenzwerte für alle Galerie-Presets.
 *
 * golden.txt: je Preset eine Zeile
 *   name | hash | period gaps | maxRadius totalLength | x0 y0 x1 y1 ... (Stiftpositionen)
 * Die Periode und die Zahl der Lücken müssen exakt stimmen, Längen und Punkte
 * bis auf eine kleine relative Toleranz (Math.sin/cos dürfen sich je nach
 * Plattform in der letzten Stelle unterscheiden, etwa Desktop-JVM und Android).
 *
 * Aufruf: GoldenTest golden.txt            (prüfen)
 *         GoldenTest --generate hashes.txt  (Referenz aus "name hash"-Zeilen erzeugen)
 */
public class GoldenTest {
  static final int SAMPLES = 64;
  static final double MAX_MINUTES = 5000;
  static final double TOL = 1e-7;

  public static void main(String[] args) throws IOException {
    if (args.length == 2 && args[0].equals("--generate")) { generate(new File(args[1])); return; }
    int n = 0, fail = 0;
    for (String line : lines(new File(args[0]))) {
      String[] f = line.split("\\|");
      String name = f[0].trim();
      String result = compute(f[1].trim());
      String err = compare(f, result.split("\\|"));
      n++;
      if (err != null) { fail++; System.out.println("FEHLER " + name + ": " + err); }
    }
    System.out.println("Abgleich: " + (n - fail) + " von " + n + " Presets stimmen");
    if (n == 0 || fail > 0) System.exit(1);
  }

  static void generate(File hashes) throws IOException {
    PrintStream out = new PrintStream(System.out, true, "UTF-8");
    for (String line : lines(hashes)) {
      String[] f = line.trim().split("\\s+");
      out.println(f[0] + " | " + f[1] + " | " + compute(f[1]));
    }
  }

  /** "period gaps | maxRadius totalLength | Punkte" für einen Hash. */
  static String compute(String hash) {
    Machine m = HashImport.machine(HashImport.parse(hash));
    Analysis a = Analysis.of(m, MAX_MINUTES);
    StringBuilder sb = new StringBuilder();
    sb.append(a.period).append(' ').append(a.gaps).append(" | ")
      .append(a.maxRadius).append(' ').append(a.totalLength).append(" |");
    double[] q = new double[2];
    for (int i = 0; i < SAMPLES; i++) {
      double t = a.period * i / SAMPLES;
      if (m.penOnCanvas(t, q)) sb.append(' ').append(q[0]).append(' ').append(q[1]);
      else sb.append(" NaN NaN");
    }
    return sb.toString();
  }

  static String compare(String[] exp, String[] got) {
    if (!exp[2].trim().equals(got[0].trim())) return "Periode/Lücken " + exp[2].trim() + " != " + got[0].trim();
    String e = close(exp[3], got[1], a -> 0);
    if (e != null) return "Radius/Länge " + e;
    e = close(exp[4], got[2], a -> 1);
    if (e != null) return "Punkte " + e;
    return null;
  }

  interface Scale { double of(double a); }

  static String close(String exp, String got, Scale minScale) {
    String[] a = exp.trim().split(" "), b = got.trim().split(" ");
    if (a.length != b.length) return "Anzahl " + a.length + " != " + b.length;
    double ref = 1;
    for (String s : a) if (!s.equals("NaN")) ref = Math.max(ref, Math.abs(Double.parseDouble(s)));
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("NaN") || b[i].equals("NaN")) {
        if (!a[i].equals(b[i])) return "Wert " + i + ": " + a[i] + " != " + b[i];
        continue;
      }
      double x = Double.parseDouble(a[i]), y = Double.parseDouble(b[i]);
      if (Math.abs(x - y) > TOL * ref) return "Wert " + i + ": " + x + " != " + y;
    }
    return null;
  }

  static List<String> lines(File f) throws IOException {
    List<String> r = new ArrayList<String>();
    BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
    try {
      String s;
      while ((s = in.readLine()) != null) if (s.trim().length() > 0 && !s.startsWith("#")) r.add(s);
    } finally { in.close(); }
    return r;
  }
}
