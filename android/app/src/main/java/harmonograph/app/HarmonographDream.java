package harmonograph.app;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.service.dreams.DreamService;

/**
 * Bildschirmschoner (Konzept 7.1): Autopilot im Vollbild, gedrosselt auf 30 fps.
 * Passiv (jede Berührung beendet ihn) oder interaktiv mit den Gesten der App.
 */
public class HarmonographDream extends DreamService implements HarmonographView.Host {
  private HarmonographView view;

  @Override public void onAttachedToWindow() {
    super.onAttachedToWindow();
    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
    boolean interactive = Prefs.dreamInteractive(prefs);
    setInteractive(interactive);
    setFullscreen(true);
    setScreenBright(true);
    view = new HarmonographView(this, Show.Mode.AUTOPILOT, interactive, 30, this);
    setContentView(view);
  }

  @Override public void onDreamingStarted() {
    super.onDreamingStarted();
    view.onResume();
  }

  @Override public void onDreamingStopped() {
    view.onPause();
    super.onDreamingStopped();
  }

  @Override public void onDetachedFromWindow() {
    if (view != null) view.shutdown();
    super.onDetachedFromWindow();
  }

  @Override public void onMessage(String text) {
    // im Bildschirmschoner keine Hinweise einblenden
  }

  @Override public void onLongPress() {
    finish();
  }
}
