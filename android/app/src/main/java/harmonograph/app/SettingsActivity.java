package harmonograph.app;

import android.app.Activity;
import android.os.Bundle;
import android.preference.PreferenceFragment;

/**
 * Einstellungen (Konzept 5.3). Bewusst mit den Framework-Klassen statt AndroidX,
 * die App braucht nur wenige Schalter.
 */
@SuppressWarnings("deprecation")
public class SettingsActivity extends Activity {
  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    if (state == null) {
      getFragmentManager().beginTransaction().replace(android.R.id.content, new Fragment()).commit();
    }
  }

  public static class Fragment extends PreferenceFragment {
    @Override public void onCreate(Bundle state) {
      super.onCreate(state);
      addPreferencesFromResource(R.xml.preferences);
    }
  }
}
