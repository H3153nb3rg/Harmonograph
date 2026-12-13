package harmonograph.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.opengl.GLSurfaceView;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.view.GestureDetector;
import android.view.MotionEvent;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Vollbild-Zeichenfläche für App und Bildschirmschoner (Konzept 6 und 7).
 *
 * Gesten: Wischen links/rechts = anderes Modell, Wischen nach oben = Favorit,
 * Wischen nach unten = Farbvariante, Tippen = nächste Palette, zwei Finger = Zoom, Drehung, Verschieben,
 * langes Drücken = Menü (über den Callback).
 */
@SuppressLint("ViewConstructor")
final class HarmonographView extends GLSurfaceView implements GLSurfaceView.Renderer {
  interface Host extends Show.Listener {
    void onLongPress();
  }

  private final Library lib;
  private final SharedPreferences prefs;
  private final Host host;
  private final boolean interactive;
  private final Show.Mode initialMode;
  private final GestureDetector detector;
  private final int maxFps;

  private Show show;
  private CurveRenderer renderer;
  private int width, height;
  private long lastFrame;

  // zwei Finger
  private boolean twoFinger;
  private float lastSpan, lastAngle, lastCx, lastCy;

  HarmonographView(Context ctx, Show.Mode mode, boolean interactive, int maxFps, Host host) {
    super(ctx);
    this.lib = App.library(ctx);
    this.prefs = PreferenceManager.getDefaultSharedPreferences(ctx);
    this.host = host;
    this.interactive = interactive;
    this.initialMode = mode;
    this.maxFps = maxFps;
    setEGLContextClientVersion(3);
    setPreserveEGLContextOnPause(true);
    setRenderer(this);
    setRenderMode(RENDERMODE_CONTINUOUSLY);
    detector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
      @Override public boolean onDown(MotionEvent e) { return true; }

      @Override public boolean onSingleTapUp(MotionEvent e) {
        queueEvent(() -> { if (show != null) show.nextPalette(); });
        return true;
      }

      @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
        if (twoFinger || e1 == null) return false;
        float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
        float min = 80 * getResources().getDisplayMetrics().density;
        if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > min) {
          int dir = dx < 0 ? 1 : -1;
          queueEvent(() -> { if (show != null) show.swipe(dir); });
          return true;
        }
        if (-dy > Math.abs(dx) && -dy > min) {
          queueEvent(() -> { if (show != null) show.toggleFavorite(); });
          return true;
        }
        if (dy > Math.abs(dx) && dy > min) {
          queueEvent(() -> { if (show != null) show.nextVariant(); });
          return true;
        }
        return false;
      }

      @Override public void onLongPress(MotionEvent e) {
        if (!twoFinger && host != null) host.onLongPress();
      }
    });
    detector.setIsLongpressEnabled(true);
  }

  void setMode(Show.Mode m) {
    queueEvent(() -> { if (show != null) show.setMode(m); });
  }

  void reloadPlaylist() {
    queueEvent(() -> {
      if (show != null) {
        lib.reloadFavorites();
        show.rebuildPlaylist();
      }
    });
  }

  @Override public void onSurfaceCreated(GL10 unused, EGLConfig config) {
    renderer = new CurveRenderer();
    renderer.init();
    if (show == null) show = new Show(lib, prefs, initialMode, text -> {
      if (host != null) post(() -> host.onMessage(text));
    });
    else if (show.curve() != null) {
      renderer.setCurve(show.curve());       // neuer GL-Kontext: Puffer neu laden
      renderer.setPalette(show.palette());
    }
    lastFrame = SystemClock.uptimeMillis();
  }

  @Override public void onSurfaceChanged(GL10 unused, int w, int h) {
    width = w;
    height = h;
  }

  @Override public void onDrawFrame(GL10 unused) {
    long now = SystemClock.uptimeMillis();
    long minFrame = 1000L / Math.max(1, maxFps);
    if (now - lastFrame < minFrame) {
      SystemClock.sleep(minFrame - (now - lastFrame));
      now = SystemClock.uptimeMillis();
    }
    float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
    lastFrame = now;
    show.update(dt);
    if (show.curve() != renderer.curve()) renderer.setCurve(show.curve());
    if (show.takePaletteChange() && show.palette() != null) renderer.setPalette(show.palette());
    renderer.draw(width, height, show.view, show.palette());
  }

  @SuppressLint("ClickableViewAccessibility")
  @Override public boolean onTouchEvent(MotionEvent e) {
    if (!interactive) return false;
    int n = e.getPointerCount();
    int action = e.getActionMasked();
    if (n >= 2) {
      float x0 = e.getX(0), y0 = e.getY(0), x1 = e.getX(1), y1 = e.getY(1);
      float span = (float) Math.hypot(x1 - x0, y1 - y0);
      float angle = (float) Math.atan2(y1 - y0, x1 - x0);
      float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
      if (!twoFinger || action == MotionEvent.ACTION_POINTER_DOWN) {
        twoFinger = true;
      } else if (action == MotionEvent.ACTION_MOVE && lastSpan > 0) {
        float zoom = span / lastSpan;
        float r = angle - lastAngle;
        if (r > Math.PI) r -= (float) (2 * Math.PI);
        if (r < -Math.PI) r += (float) (2 * Math.PI);
        final float rot = r;
        float dx = cx - lastCx, dy = cy - lastCy;
        int w = width, h = height;
        queueEvent(() -> { if (show != null) show.gesture(zoom, rot, dx, dy, w, h); });
      }
      lastSpan = span;
      lastAngle = angle;
      lastCx = cx;
      lastCy = cy;
      // laufende Ein-Finger-Gesten (langes Drücken) abbrechen
      MotionEvent cancel = MotionEvent.obtain(e);
      cancel.setAction(MotionEvent.ACTION_CANCEL);
      detector.onTouchEvent(cancel);
      cancel.recycle();
      return true;
    }
    if (action == MotionEvent.ACTION_DOWN) twoFinger = false;
    if (twoFinger) {
      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) twoFinger = false;
      return true;
    }
    detector.onTouchEvent(e);
    return true;
  }

  void shutdown() {
    queueEvent(() -> { if (show != null) show.shutdown(); });
  }
}
