package harmonograph.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Vollbild-Darstellung: startet direkt im Autopiloten (Konzept 3).
 * Langes Drücken öffnet das Menü.
 */
public class MainActivity extends Activity implements HarmonographView.Host {
  private HarmonographView view;
  private Show.Mode mode = Show.Mode.AUTOPILOT;
  private Toast toast;

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) mode = Show.Mode.valueOf(state.getString("mode", mode.name()));
    Window w = getWindow();
    w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    }
    view = new HarmonographView(this, mode, true, 60, this);
    setContentView(view);
    hideSystemBars();
  }

  @Override protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putString("mode", mode.name());
  }

  @Override protected void onResume() {
    super.onResume();
    view.onResume();
    view.reloadPlaylist();
    hideSystemBars();
  }

  @Override protected void onPause() {
    view.onPause();
    super.onPause();
  }

  @Override protected void onDestroy() {
    view.shutdown();
    super.onDestroy();
  }

  @Override public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus) hideSystemBars();
  }

  @SuppressWarnings("deprecation")
  private void hideSystemBars() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      WindowInsetsController c = getWindow().getInsetsController();
      if (c != null) {
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      }
    } else {
      getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
  }

  @Override public void onMessage(String text) {
    if (toast != null) toast.cancel();
    toast = Toast.makeText(this, text, Toast.LENGTH_SHORT);
    toast.show();
  }

  @Override public void onLongPress() {
    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
    boolean onlyFav = Prefs.onlyFavorites(prefs);
    String[] items = {
      mode == Show.Mode.AUTOPILOT ? getString(R.string.menu_browse) : getString(R.string.menu_autopilot),
      onlyFav ? getString(R.string.menu_all_models) : getString(R.string.menu_only_favorites),
      getString(R.string.menu_settings),
      getString(R.string.menu_help),
    };
    new AlertDialog.Builder(this)
      .setItems(items, (d, which) -> {
        switch (which) {
          case 0:
            mode = mode == Show.Mode.AUTOPILOT ? Show.Mode.BROWSE : Show.Mode.AUTOPILOT;
            view.setMode(mode);
            onMessage(mode == Show.Mode.AUTOPILOT ? getString(R.string.menu_autopilot) : getString(R.string.menu_browse));
            break;
          case 1:
            prefs.edit().putBoolean(Prefs.ONLY_FAVORITES, !onlyFav).apply();
            view.reloadPlaylist();
            break;
          case 2:
            startActivity(new Intent(this, SettingsActivity.class));
            break;
          default:
            new AlertDialog.Builder(this).setMessage(R.string.help_text).setPositiveButton(android.R.string.ok, null).show();
        }
      })
      .setOnDismissListener(d -> hideSystemBars())
      .show();
  }
}
