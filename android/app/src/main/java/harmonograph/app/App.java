package harmonograph.app;

import android.content.Context;

/** Gemeinsame Bibliothek für Activity und Bildschirmschoner (einmal geladen). */
final class App {
  private App() {}

  private static Library library;

  static synchronized Library library(Context ctx) {
    if (library == null) library = new Library(ctx.getApplicationContext());
    return library;
  }
}
