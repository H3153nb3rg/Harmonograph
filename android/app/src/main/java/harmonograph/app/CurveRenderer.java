package harmonograph.app;

import android.opengl.GLES20;
import android.opengl.GLES30;
import harmonograph.core.Palette;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Zeichnet eine Kurve mit OpenGL ES 3 (Konzept 8.3).
 *
 * Jedes Segment ist eine Instanz eines Rechtecks; die Instanz-Attribute sind
 * Punkt i und Punkt i+1 aus demselben Puffer. Die Farbe kommt aus einer
 * Palettentextur (LUT mit 1024 Einträgen), Zyklen, Phase und Spiegeln sind
 * Uniforms. Gezeichnet wird in einen Fließkomma-Puffer (RGBA16F), damit sich
 * viele halbtransparente Linien so weich überlagern wie im 16-Bit-Rasterizer
 * des Desktops, und dann auf den Bildschirm kopiert.
 */
final class CurveRenderer {
  private static final String CURVE_VS =
      "#version 300 es\n"
    + "layout(location=0) in vec2 aCorner;\n"      // x: 0..1 entlang, y: -1/+1 quer
    + "layout(location=1) in vec4 aA;\n"
    + "layout(location=2) in vec4 aB;\n"
    + "uniform vec2 uFocus;\n"
    + "uniform vec2 uRot;\n"                         // cos, sin
    + "uniform float uScale;\n"                      // Pixel je Welteinheit
    + "uniform vec2 uViewport;\n"
    + "uniform float uHalfWidth;\n"                  // halbe Strichbreite in Pixel
    + "out float vU;\n"
    + "void main() {\n"
    + "  if (aB.w < 0.5) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); vU = 0.0; return; }\n"
    + "  vec2 a = aA.xy - uFocus, b = aB.xy - uFocus;\n"
    + "  mat2 r = mat2(uRot.x, uRot.y, -uRot.y, uRot.x);\n"
    + "  vec2 pa = r * a * uScale, pb = r * b * uScale;\n"
    + "  vec2 d = pb - pa; float len = length(d);\n"
    + "  vec2 dir = len > 1e-6 ? d / len : vec2(1.0, 0.0);\n"
    + "  vec2 nrm = vec2(-dir.y, dir.x);\n"
    + "  vec2 p = mix(pa, pb, aCorner.x) + nrm * aCorner.y * uHalfWidth + dir * (aCorner.x * 2.0 - 1.0) * uHalfWidth * 0.5;\n"
    + "  gl_Position = vec4(p.x * 2.0 / uViewport.x, -p.y * 2.0 / uViewport.y, 0.0, 1.0);\n"
    + "  vU = aB.z;\n"
    + "}\n";

  private static final String CURVE_FS =
      "#version 300 es\n"
    + "precision highp float;\n"
    + "in float vU;\n"
    + "uniform sampler2D uLut;\n"
    + "uniform float uCycles, uPhase, uMirror, uAlpha;\n"
    + "out vec4 outColor;\n"
    + "void main() {\n"
    + "  float v = fract(vU * uCycles + uPhase);\n"
    + "  if (uMirror > 0.5) { v *= 2.0; if (v > 1.0) v = 2.0 - v; }\n"
    + "  vec4 c = texture(uLut, vec2(v * (1023.0 / 1024.0) + 0.5 / 1024.0, 0.5));\n"
    + "  float a = clamp(c.a * uAlpha, 0.0, 1.0);\n"
    + "  outColor = vec4(c.rgb * a, a);\n"            // vormultipliziert
    + "}\n";

  private static final String COPY_VS =
      "#version 300 es\n"
    + "layout(location=0) in vec2 aPos;\n"
    + "out vec2 vTex;\n"
    + "void main() { vTex = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }\n";

  private static final String COPY_FS =
      "#version 300 es\n"
    + "precision mediump float;\n"
    + "in vec2 vTex;\n"
    + "uniform sampler2D uTex;\n"
    + "uniform float uFade;\n"
    + "uniform vec3 uBg;\n"
    + "out vec4 outColor;\n"
    + "void main() { vec3 c = texture(uTex, vTex).rgb; outColor = vec4(mix(uBg, c, uFade), 1.0); }\n";

  private int curveProg, copyProg;
  private int quadVbo, screenVbo, pointVbo, lutTex;
  private int fbo, fboTex, fboW, fboH;
  private int pointCount;
  private Curve curve;

  void init() {
    curveProg = program(CURVE_VS, CURVE_FS);
    copyProg = program(COPY_VS, COPY_FS);
    int[] ids = new int[3];
    GLES20.glGenBuffers(3, ids, 0);
    quadVbo = ids[0];
    screenVbo = ids[1];
    pointVbo = ids[2];
    upload(quadVbo, new float[] { 0, -1, 1, -1, 0, 1, 1, 1 });
    upload(screenVbo, new float[] { -1, -1, 1, -1, -1, 1, 1, 1 });
    int[] t = new int[1];
    GLES20.glGenTextures(1, t, 0);
    lutTex = t[0];
    curve = null;
    pointCount = 0;
    fbo = 0;
  }

  Curve curve() {
    return curve;
  }

  void setCurve(Curve c) {
    curve = c;
    pointCount = c == null ? 0 : c.count;
    if (c == null) return;
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, pointVbo);
    c.points.position(0);
    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, c.count * Curve.FLOATS_PER_POINT * 4, c.points, GLES20.GL_STATIC_DRAW);
    setPalette(c.palette);
  }

  void setPalette(Palette pal) {
    ByteBuffer b = ByteBuffer.allocateDirect(Palette.LUT_SIZE * 4).order(ByteOrder.nativeOrder());
    for (int i = 0; i < Palette.LUT_SIZE * 4; i++) {
      b.put((byte) Math.round(Math.max(0, Math.min(1, pal.lut[i])) * 255));
    }
    b.flip();
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex);
    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, Palette.LUT_SIZE, 1, 0, GLES20.GL_RGBA,
      GLES20.GL_UNSIGNED_BYTE, b);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
  }

  /** Ansicht für ein Bild. */
  static final class View {
    float focusX, focusY, rotation, zoom = 1, fade = 1, drawn = 1, phaseShift;
  }

  void draw(int width, int height, View v, Palette pal) {
    ensureFbo(width, height);
    boolean white = curve != null && curve.whiteBackground;
    float bg = white ? 1f : 0f;

    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
    GLES20.glViewport(0, 0, width, height);
    GLES20.glClearColor(bg, bg, bg, 1);
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);

    int segments = (int) Math.min(pointCount - 1L, Math.round((pointCount - 1L) * (double) v.drawn));
    if (curve != null && segments > 0) {
      GLES20.glUseProgram(curveProg);
      float minDim = Math.min(width, height);
      float margin = (float) AppJson.obj(curve.params, "export").optDouble("marginRel", 0.05);
      float scale = (float) ((0.5 - margin) * minDim / curve.maxRadius * v.zoom);
      float half = curve.strokeWorld * scale / 2f;
      float alpha = curve.alphaFactor;
      // dünner als ein Pixel: Breite 1 px, Deckkraft entsprechend der Abdeckung
      if (half < 0.5f) {
        alpha *= half * 2f;
        half = 0.5f;
      }
      uniform2(curveProg, "uFocus", v.focusX, v.focusY);
      uniform2(curveProg, "uRot", (float) Math.cos(v.rotation), (float) Math.sin(v.rotation));
      uniform1(curveProg, "uScale", scale);
      uniform2(curveProg, "uViewport", width, height);
      uniform1(curveProg, "uHalfWidth", half);
      uniform1(curveProg, "uCycles", (float) pal.cycles);
      uniform1(curveProg, "uPhase", (float) (pal.phase + v.phaseShift));
      uniform1(curveProg, "uMirror", pal.mirror ? 1f : 0f);
      uniform1(curveProg, "uAlpha", alpha);
      GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex);
      GLES20.glUniform1i(GLES20.glGetUniformLocation(curveProg, "uLut"), 0);

      GLES20.glEnable(GLES20.GL_BLEND);
      switch (curve.blendMode) {
        case "add": GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE); break;
        case "multiply": GLES20.glBlendFunc(GLES20.GL_DST_COLOR, GLES20.GL_ONE_MINUS_SRC_ALPHA); break;
        default: GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); break;
      }

      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo);
      GLES20.glEnableVertexAttribArray(0);
      GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
      GLES30.glVertexAttribDivisor(0, 0);
      int stride = Curve.FLOATS_PER_POINT * 4;
      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, pointVbo);
      GLES20.glEnableVertexAttribArray(1);
      GLES20.glVertexAttribPointer(1, 4, GLES20.GL_FLOAT, false, stride, 0);
      GLES30.glVertexAttribDivisor(1, 1);
      GLES20.glEnableVertexAttribArray(2);
      GLES20.glVertexAttribPointer(2, 4, GLES20.GL_FLOAT, false, stride, stride);
      GLES30.glVertexAttribDivisor(2, 1);
      GLES30.glDrawArraysInstanced(GLES20.GL_TRIANGLE_STRIP, 0, 4, segments);
      GLES30.glVertexAttribDivisor(1, 0);
      GLES30.glVertexAttribDivisor(2, 0);
      GLES20.glDisableVertexAttribArray(1);
      GLES20.glDisableVertexAttribArray(2);
      GLES20.glDisable(GLES20.GL_BLEND);
    }

    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    GLES20.glViewport(0, 0, width, height);
    GLES20.glUseProgram(copyProg);
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTex);
    GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProg, "uTex"), 0);
    uniform1(copyProg, "uFade", v.fade);
    GLES20.glUniform3f(GLES20.glGetUniformLocation(copyProg, "uBg"), bg, bg, bg);
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, screenVbo);
    GLES20.glEnableVertexAttribArray(0);
    GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
  }

  private void ensureFbo(int w, int h) {
    if (fbo != 0 && w == fboW && h == fboH) return;
    if (fbo != 0) {
      GLES20.glDeleteFramebuffers(1, new int[] { fbo }, 0);
      GLES20.glDeleteTextures(1, new int[] { fboTex }, 0);
    }
    int[] t = new int[1];
    GLES20.glGenTextures(1, t, 0);
    fboTex = t[0];
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTex);
    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, w, h, 0, GLES20.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    GLES20.glGenFramebuffers(1, t, 0);
    fbo = t[0];
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
    GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTex, 0);
    if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
      // Gerät kann nicht in Fließkomma-Puffer zeichnen (fehlt bei ES < 3.2 ohne Erweiterung):
      // auf 8 Bit ausweichen statt schwarz zu bleiben
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTex);
      GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
      GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTex, 0);
    }
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    fboW = w;
    fboH = h;
  }

  private static void upload(int vbo, float[] data) {
    FloatBuffer fb = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    fb.put(data).flip();
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.length * 4, fb, GLES20.GL_STATIC_DRAW);
  }

  private static void uniform1(int prog, String name, float v) {
    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, name), v);
  }

  private static void uniform2(int prog, String name, float a, float b) {
    GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, name), a, b);
  }

  private static int program(String vs, String fs) {
    int p = GLES20.glCreateProgram();
    GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs));
    GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs));
    GLES20.glLinkProgram(p);
    int[] ok = new int[1];
    GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
    if (ok[0] == 0) throw new IllegalStateException("Shader-Programm: " + GLES20.glGetProgramInfoLog(p));
    return p;
  }

  private static int shader(int type, String src) {
    int s = GLES20.glCreateShader(type);
    GLES20.glShaderSource(s, src);
    GLES20.glCompileShader(s);
    int[] ok = new int[1];
    GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
    if (ok[0] == 0) throw new IllegalStateException("Shader: " + GLES20.glGetShaderInfoLog(s));
    return s;
  }
}
