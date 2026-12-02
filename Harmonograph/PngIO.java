import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

/**
 * Schlanker PNG-Writer für 16 Bit RGB (Konzept 6.1) und Leser für die
 * eingebetteten Metadaten. Schreibt die Chunks IHDR, sRGB, pHYs, tEXt, iTXt,
 * IDAT, IEND. Kommt ohne externe Bibliothek aus.
 */
public class PngIO {
  static final byte[] SIGNATURE = { (byte) 137, 80, 78, 71, 13, 10, 26, 10 };

  public interface Progress { void update(double p); }

  public static void write16(File file, Raster16 img, double dpi, Map<String, String> text,
      String itxtKey, String itxtValue, Progress progress) throws IOException {
    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(file), 1 << 20)) {
      os.write(SIGNATURE);
      ByteArrayOutputStream ih = new ByteArrayOutputStream();
      DataOutputStream d = new DataOutputStream(ih);
      d.writeInt(img.w); d.writeInt(img.h);
      d.writeByte(16); // Bit-Tiefe
      d.writeByte(2);  // Farbtyp RGB
      d.writeByte(0); d.writeByte(0); d.writeByte(0);
      chunk(os, "IHDR", ih.toByteArray());

      chunk(os, "sRGB", new byte[] { 0 }); // perceptual

      int ppm = (int) Math.round(dpi / 0.0254);
      ByteArrayOutputStream ph = new ByteArrayOutputStream();
      DataOutputStream pd = new DataOutputStream(ph);
      pd.writeInt(ppm); pd.writeInt(ppm); pd.writeByte(1);
      chunk(os, "pHYs", ph.toByteArray());

      if (text != null) for (Map.Entry<String, String> e : text.entrySet()) {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        t.write(e.getKey().getBytes(StandardCharsets.ISO_8859_1));
        t.write(0);
        t.write(e.getValue().getBytes(StandardCharsets.ISO_8859_1));
        chunk(os, "tEXt", t.toByteArray());
      }
      if (itxtKey != null) {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        t.write(itxtKey.getBytes(StandardCharsets.ISO_8859_1));
        t.write(0); // Ende Keyword
        t.write(0); // nicht komprimiert
        t.write(0); // Methode
        t.write(0); // Sprache leer
        t.write(0); // übersetztes Keyword leer
        t.write(itxtValue.getBytes(StandardCharsets.UTF_8));
        chunk(os, "iTXt", t.toByteArray());
      }

      // Bilddaten: Filter "Sub" pro Zeile, Deflate in IDAT-Blöcken
      ChunkStream idat = new ChunkStream(os, "IDAT", 1 << 20);
      Deflater def = new Deflater(6);
      try (DeflaterOutputStream z = new DeflaterOutputStream(idat, def, 1 << 16)) {
        int rowBytes = img.w * 6;
        byte[] raw = new byte[rowBytes];
        byte[] row = new byte[rowBytes + 1];
        row[0] = 1; // Sub
        for (int y = 0; y < img.h; y++) {
          int base = y * img.w * 3;
          for (int i = 0; i < img.w * 3; i++) {
            char c = img.data[base + i];
            raw[i * 2] = (byte) (c >> 8);
            raw[i * 2 + 1] = (byte) c;
          }
          for (int i = 0; i < rowBytes; i++) {
            int left = i >= 6 ? raw[i - 6] : 0;
            row[i + 1] = (byte) (raw[i] - left);
          }
          z.write(row);
          if (progress != null && (y & 63) == 0) progress.update((double) y / img.h);
        }
        z.finish();
      }
      def.end();
      idat.flushChunk();
      chunk(os, "IEND", new byte[0]);
    }
    if (progress != null) progress.update(1);
  }

  static void chunk(OutputStream os, String type, byte[] data) throws IOException {
    DataOutputStream d = new DataOutputStream(os);
    d.writeInt(data.length);
    byte[] t = type.getBytes(StandardCharsets.US_ASCII);
    d.write(t);
    d.write(data);
    CRC32 crc = new CRC32();
    crc.update(t);
    crc.update(data);
    d.writeInt((int) crc.getValue());
    d.flush();
  }

  /** Puffert Daten und schreibt sie als Chunks fester Maximalgröße. */
  static class ChunkStream extends OutputStream {
    final OutputStream os; final String type; final byte[] buf; int n;
    ChunkStream(OutputStream os, String type, int size) { this.os = os; this.type = type; this.buf = new byte[size]; }
    public void write(int b) throws IOException { if (n == buf.length) flushChunk(); buf[n++] = (byte) b; }
    public void write(byte[] b, int off, int len) throws IOException {
      while (len > 0) {
        if (n == buf.length) flushChunk();
        int k = Math.min(len, buf.length - n);
        System.arraycopy(b, off, buf, n, k);
        n += k; off += k; len -= k;
      }
    }
    void flushChunk() throws IOException {
      if (n == 0) return;
      chunk(os, type, java.util.Arrays.copyOf(buf, n));
      n = 0;
    }
    public void close() { /* Chunks werden über flushChunk geschrieben, Datei bleibt offen */ }
  }

  /** Liest den Text eines iTXt- oder tEXt-Chunks mit dem Keyword, sonst null. */
  public static String readText(File file, String keyword) throws IOException {
    try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
      byte[] sig = new byte[8];
      in.readFully(sig);
      if (!java.util.Arrays.equals(sig, SIGNATURE)) throw new IOException("keine PNG-Datei");
      while (true) {
        int len = in.readInt();
        byte[] tb = new byte[4];
        in.readFully(tb);
        String type = new String(tb, StandardCharsets.US_ASCII);
        if (type.equals("IDAT") || type.equals("IEND")) return null; // Metadaten stehen vorne
        byte[] data = new byte[len];
        in.readFully(data);
        in.readInt(); // CRC
        if (type.equals("iTXt") || type.equals("tEXt")) {
          int z = 0;
          while (z < data.length && data[z] != 0) z++;
          String key = new String(data, 0, z, StandardCharsets.ISO_8859_1);
          if (!key.equals(keyword)) continue;
          if (type.equals("tEXt")) return new String(data, z + 1, data.length - z - 1, StandardCharsets.ISO_8859_1);
          int p = z + 1;
          int compressed = data[p++];
          p++; // Methode
          while (data[p] != 0) p++; p++; // Sprache
          while (data[p] != 0) p++; p++; // übersetztes Keyword
          byte[] body = java.util.Arrays.copyOfRange(data, p, data.length);
          if (compressed == 1) body = inflate(body);
          return new String(body, StandardCharsets.UTF_8);
        }
      }
    }
  }

  static byte[] inflate(byte[] in) throws IOException {
    Inflater inf = new Inflater();
    inf.setInput(in);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    try {
      while (!inf.finished()) {
        int n = inf.inflate(buf);
        if (n == 0 && inf.needsInput()) break;
        out.write(buf, 0, n);
      }
    } catch (java.util.zip.DataFormatException e) {
      throw new IOException(e);
    } finally {
      inf.end();
    }
    return out.toByteArray();
  }
}
