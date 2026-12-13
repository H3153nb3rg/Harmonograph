package harmonograph.app;

import android.content.SharedPreferences;

/** Einstellungen der Darstellung (Konzept 5.3), gespeichert in den Standard-SharedPreferences. */
final class Prefs {
  private Prefs() {}

  static final String DRAW_SECONDS = "draw_seconds";
  static final String TOUR_SECONDS = "tour_seconds";
  static final String ONLY_FAVORITES = "only_favorites";
  static final String SHUFFLE = "shuffle";
  static final String MOTION = "motion";
  static final String GESTURE_PAUSE = "gesture_pause";
  static final String DREAM_INTERACTIVE = "dream_interactive";
  static final String BRIGHTEN_DARK = "brighten_dark";

  static float drawSeconds(SharedPreferences p) { return num(p, DRAW_SECONDS, 180); }
  static float tourSeconds(SharedPreferences p) { return num(p, TOUR_SECONDS, 60); }
  static boolean onlyFavorites(SharedPreferences p) { return p.getBoolean(ONLY_FAVORITES, false); }
  static boolean shuffle(SharedPreferences p) { return p.getBoolean(SHUFFLE, true); }
  /** Bewegungsstärke: ruhig 0.5, mittel 1, lebhaft 1.8. */
  static float motion(SharedPreferences p) { return num(p, MOTION, 1); }
  static float gesturePause(SharedPreferences p) { return num(p, GESTURE_PAUSE, 15); }
  static float maxZoom(SharedPreferences p) { return 1.6f + 1.2f * motion(p); }
  static boolean dreamInteractive(SharedPreferences p) { return p.getBoolean(DREAM_INTERACTIVE, false); }
  /** Dunkle Paletten (z. B. Ink) auf schwarzem Grund automatisch aufhellen. */
  static boolean brightenDark(SharedPreferences p) { return p.getBoolean(BRIGHTEN_DARK, true); }

  /** ListPreference speichert Strings; Zahlen tolerant lesen. */
  private static float num(SharedPreferences p, String key, float def) {
    try {
      return Float.parseFloat(p.getString(key, String.valueOf(def)));
    } catch (ClassCastException | NumberFormatException e) {
      return def;
    }
  }
}
