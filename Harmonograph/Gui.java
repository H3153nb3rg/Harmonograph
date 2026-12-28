import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PFont;
import processing.event.KeyEvent;
import processing.event.MouseEvent;

/**
 * Small immediate GUI toolkit for the sketch (replaces ControlP5).
 *
 * Widgets: sliders, toggles, buttons, labels and drop-down lists. The toolkit
 * registers itself for Processing's draw, mouse and key events and reports
 * user changes through {@link Listener}. Setting values from code never fires
 * an event.
 *
 * An open drop-down list is modal: it is drawn on top of everything, takes all
 * mouse and key input, and a click outside closes it without reaching the
 * widgets underneath.
 */
public class Gui {
  /** Called after the user changed a widget. */
  public interface Listener {
    void guiEvent(Widget w);
  }

  // Colours (ARGB)
  static final int BG = 0xff3c3c3c, BG_HOVER = 0xff4a4a4a, FG = 0xff5a96dc, FG_ACTIVE = 0xff78beff;
  static final int TEXT = 0xffe6e6e6, TEXT_DIM = 0xffaaaaaa, LIST_BG = 0xff2a2a2a, BORDER = 0xff707070;

  final PApplet app;
  final PFont font;
  final Listener listener;
  final Map<String, Widget> widgets = new LinkedHashMap<String, Widget>();

  private Dropdown open;
  private Slider dragging;
  private float dragStartX, dragStartValue;
  private Button pressed;
  private Slider editing;
  private String editText = "";
  private long lastPressMs;
  private Widget lastPressed;

  public Gui(PApplet app, Listener listener) {
    this.app = app;
    this.listener = listener;
    this.font = app.createFont("SansSerif", 12, true);
    app.registerMethod("draw", this);
    app.registerMethod("mouseEvent", this);
    app.registerMethod("keyEvent", this);
  }

  // ------------------------------------------------------------------ building

  public Slider slider(String name, String label, float x, float y, float w, float h, float min, float max) {
    return add(new Slider(name, label, x, y, w, h, min, max));
  }

  public Toggle toggle(String name, String label, float x, float y) {
    return add(new Toggle(name, label, x, y));
  }

  public Button button(String name, String label, float x, float y, float w) {
    return add(new Button(name, label, x, y, w, 20));
  }

  public Label label(String name, String text, float x, float y, int color) {
    Label l = add(new Label(name, x, y, color));
    l.text = text;
    return l;
  }

  public Dropdown dropdown(String name, String caption, List<String> items, float x, float y, float w, int maxRows) {
    Dropdown d = add(new Dropdown(name, caption, x, y, w, maxRows));
    d.setItems(items);
    return d;
  }

  private <T extends Widget> T add(T w) {
    widgets.put(w.name, w);
    return w;
  }

  public Widget get(String name) {
    return widgets.get(name);
  }

  /** True while the user types a value into a slider; the sketch should ignore shortcut keys then. */
  public boolean isTyping() {
    return editing != null;
  }

  /** True while a drop-down list is open. */
  public boolean isListOpen() {
    return open != null;
  }

  // ------------------------------------------------------------------ drawing

  public void draw() {
    app.pushStyle();
    app.textFont(font);
    app.strokeWeight(1);
    for (Widget w : widgets.values()) if (w.visible) w.draw();
    if (open != null) open.drawList();
    app.popStyle();
  }

  // ------------------------------------------------------------------ input

  public void mouseEvent(MouseEvent e) {
    float mx = e.getX(), my = e.getY();
    switch (e.getAction()) {
      case MouseEvent.PRESS: press(mx, my, e); break;
      case MouseEvent.DRAG: drag(mx, e); break;
      case MouseEvent.RELEASE: release(mx, my); break;
      case MouseEvent.WHEEL: wheel(mx, my, e.getCount(), e); break;
      default: break;
    }
  }

  private void press(float mx, float my, MouseEvent e) {
    if (editing != null) commitEdit();
    if (open != null) {
      int i = open.itemAt(mx, my);
      if (i >= 0) choose(open, i);
      else if (!open.listContains(mx, my)) open = null;   // click outside closes, nothing below reacts
      else open.scrollbarPress(my);
      return;
    }
    Widget hit = hitTest(mx, my);
    long now = System.currentTimeMillis();
    boolean doubleClick = hit != null && hit == lastPressed && now - lastPressMs < 350;
    lastPressMs = now;
    lastPressed = hit;
    if (hit instanceof Dropdown) {
      open = (Dropdown) hit;
      open.revealSelected();
    } else if (hit instanceof Slider) {
      Slider s = (Slider) hit;
      if (doubleClick) {
        startEdit(s);
        return;
      }
      dragging = s;
      dragStartX = mx;
      dragStartValue = s.value;
      if (!e.isShiftDown()) setSliderFromMouse(s, mx);
    } else if (hit instanceof Toggle) {
      Toggle t = (Toggle) hit;
      t.on = !t.on;
      fire(t);
    } else if (hit instanceof Button) {
      pressed = (Button) hit;
    }
  }

  private void drag(float mx, MouseEvent e) {
    if (dragging == null) return;
    if (e.isShiftDown()) {
      // fine adjustment: a tenth of the normal speed
      float dv = (mx - dragStartX) / dragging.w * (dragging.max - dragging.min) / 10f;
      setSliderValue(dragging, dragStartValue + dv);
    } else {
      setSliderFromMouse(dragging, mx);
    }
  }

  private void release(float mx, float my) {
    dragging = null;
    if (pressed != null) {
      Button b = pressed;
      pressed = null;
      if (b.visible && b.contains(mx, my)) fire(b);
    }
  }

  private void wheel(float mx, float my, int count, MouseEvent e) {
    if (open != null) {
      open.scroll(count);
      return;
    }
    Widget hit = hitTest(mx, my);
    if (hit instanceof Slider) {
      Slider s = (Slider) hit;
      float step = s.integer ? 1 : (s.max - s.min) / (e.isShiftDown() ? 1000f : 100f);
      setSliderValue(s, s.value - count * step);
    } else if (hit instanceof Dropdown) {
      Dropdown d = (Dropdown) hit;
      int i = PApplet.constrain(d.selected + count, 0, d.items.size() - 1);
      if (i != d.selected && i >= 0) choose(d, i);
    }
  }

  public void keyEvent(KeyEvent e) {
    if (e.getAction() != KeyEvent.PRESS) return;
    char k = e.getKey();
    int code = e.getKeyCode();
    if (editing != null) {
      if (k == PConstants.ENTER || k == PConstants.RETURN) commitEdit();
      else if (k == PConstants.ESC) { editing = null; app.key = 0; }
      else if (k == PConstants.BACKSPACE) { if (editText.length() > 0) editText = editText.substring(0, editText.length() - 1); }
      else if ("0123456789.-eE".indexOf(k) >= 0) editText += k;
      return;
    }
    if (open != null) {
      if (k == PConstants.ESC) { open = null; app.key = 0; }   // keep the sketch window open
      else if (code == PConstants.UP) open.moveHover(-1);
      else if (code == PConstants.DOWN) open.moveHover(1);
      else if (k == PConstants.ENTER || k == PConstants.RETURN) { if (open.hover >= 0) choose(open, open.hover); }
      else if (Character.isLetterOrDigit(k)) open.jumpTo(k);
    }
  }

  private Widget hitTest(float mx, float my) {
    Widget hit = null;
    for (Widget w : widgets.values()) if (w.visible && w.interactive() && w.contains(mx, my)) hit = w;
    return hit; // last added wins, like drawing order
  }

  private void choose(Dropdown d, int i) {
    d.selected = i;
    open = null;
    fire(d);
  }

  private void setSliderFromMouse(Slider s, float mx) {
    float f = PApplet.constrain((mx - s.x) / s.w, 0, 1);
    setSliderValue(s, s.min + f * (s.max - s.min));
  }

  private void setSliderValue(Slider s, float v) {
    v = PApplet.constrain(v, s.min, s.max);
    if (s.integer) v = Math.round(v);
    if (v == s.value) return;
    s.value = v;
    fire(s);
  }

  private void startEdit(Slider s) {
    dragging = null;
    editing = s;
    editText = s.format(s.value);
  }

  private void commitEdit() {
    Slider s = editing;
    editing = null;
    try {
      float v = Float.parseFloat(editText.trim());
      if (s.integer) v = Math.round(v);
      // typed values may leave the slider range: widen it instead of clipping
      s.min = Math.min(s.min, v);
      s.max = Math.max(s.max, v);
      if (v != s.value) {
        s.value = v;
        fire(s);
      }
    } catch (NumberFormatException ignored) {
      // keep the old value
    }
  }

  private void fire(Widget w) {
    if (listener != null) listener.guiEvent(w);
  }

  // ------------------------------------------------------------------ widgets

  public abstract class Widget {
    public final String name;
    public String label;
    public float x, y, w, h;
    public boolean visible = true;

    Widget(String name, String label, float x, float y, float w, float h) {
      this.name = name;
      this.label = label;
      this.x = x;
      this.y = y;
      this.w = w;
      this.h = h;
    }

    boolean contains(float mx, float my) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    boolean interactive() {
      return true;
    }

    boolean hover() {
      return open == null && contains(app.mouseX, app.mouseY);
    }

    abstract void draw();

    /** Current value as a number (index for lists, 0/1 for toggles). */
    public abstract float getValue();
  }

  public class Slider extends Widget {
    public float min, max, value;
    public boolean integer;

    Slider(String name, String label, float x, float y, float w, float h, float min, float max) {
      super(name, label, x, y, w, h);
      this.min = min;
      this.max = max;
      this.value = min;
    }

    public Slider setRange(float lo, float hi) {
      min = lo;
      max = hi;
      return this;
    }

    public Slider setValue(float v) {
      value = v;
      return this;
    }

    public Slider setInteger(boolean on) {
      integer = on;
      return this;
    }

    public float getValue() {
      return value;
    }

    String format(float v) {
      if (integer) return String.valueOf(Math.round(v));
      // fewer decimals for wide ranges, more for narrow ones
      float span = max - min;
      int decimals = span >= 1000 ? 1 : span >= 10 ? 2 : span >= 0.5f ? 3 : 4;
      return String.format(Locale.ROOT, "%." + decimals + "f", v);
    }

    void draw() {
      boolean active = dragging == this || editing == this;
      app.noStroke();
      app.fill(hover() || active ? BG_HOVER : BG);
      app.rect(x, y, w, h);
      float f = max > min ? PApplet.constrain((value - min) / (max - min), 0, 1) : 0;
      app.fill(active ? FG_ACTIVE : FG);
      app.rect(x, y, w * f, h);
      app.textAlign(PConstants.LEFT, PConstants.CENTER);
      if (editing == this) {
        app.fill(0xff000000);
        app.rect(x, y, w, h);
        app.fill(0xffffffff);
        String caret = (app.millis() / 500) % 2 == 0 ? "|" : "";
        app.text(editText + caret, x + 4, y + h / 2f - 1);
      } else {
        app.fill(TEXT);
        app.text(format(value), x + 4, y + h / 2f - 1);
      }
      app.fill(TEXT);
      app.text(label, x + w + 6, y + h / 2f - 1);
    }
  }

  public class Toggle extends Widget {
    public boolean on;

    Toggle(String name, String label, float x, float y) {
      super(name, label, x, y, 14, 14);
    }

    @Override boolean contains(float mx, float my) {
      // the label is clickable too
      float tw = 20 + app.textWidth(label);
      return mx >= x && mx < x + tw && my >= y - 1 && my < y + h + 1;
    }

    public Toggle setOn(boolean v) {
      on = v;
      return this;
    }

    public float getValue() {
      return on ? 1 : 0;
    }

    void draw() {
      app.stroke(BORDER);
      app.fill(on ? FG : (hover() ? BG_HOVER : BG));
      app.rect(x, y, w, h);
      if (on) {
        app.stroke(0xffffffff);
        app.strokeWeight(2);
        app.line(x + 3, y + 7, x + 6, y + 10);
        app.line(x + 6, y + 10, x + 11, y + 4);
        app.strokeWeight(1);
      }
      app.noStroke();
      app.fill(TEXT);
      app.textAlign(PConstants.LEFT, PConstants.CENTER);
      app.text(label, x + w + 6, y + h / 2f - 1);
    }
  }

  public class Button extends Widget {
    Button(String name, String label, float x, float y, float w, float h) {
      super(name, label, x, y, w, h);
    }

    public float getValue() {
      return 0;
    }

    void draw() {
      app.noStroke();
      app.fill(pressed == this ? FG_ACTIVE : hover() ? FG : BG);
      app.rect(x, y, w, h);
      app.fill(TEXT);
      app.textAlign(PConstants.CENTER, PConstants.CENTER);
      app.text(label, x + w / 2f, y + h / 2f - 1);
    }
  }

  public class Label extends Widget {
    public String text = "";
    public int color;

    Label(String name, float x, float y, int color) {
      super(name, "", x, y, 0, 14);
      this.color = color;
    }

    public Label setText(String t) {
      text = t;
      return this;
    }

    @Override boolean interactive() {
      return false;
    }

    public float getValue() {
      return 0;
    }

    void draw() {
      app.fill(color);
      app.textAlign(PConstants.LEFT, PConstants.TOP);
      app.text(text, x, y);
    }
  }

  public class Dropdown extends Widget {
    static final int ITEM_H = 18;
    public final List<String> items = new ArrayList<String>();
    public int selected = -1;
    public String caption;
    final int maxRows;
    int first;       // first visible row
    int hover = -1;  // row under the mouse or chosen with the arrow keys

    Dropdown(String name, String caption, float x, float y, float w, int maxRows) {
      super(name, caption, x, y, w, 20);
      this.caption = caption;
      this.maxRows = Math.max(1, maxRows);
    }

    public Dropdown setItems(List<String> list) {
      items.clear();
      items.addAll(list);
      if (selected >= items.size()) selected = -1;
      first = 0;
      return this;
    }

    public Dropdown setCaption(String c) {
      caption = c;
      return this;
    }

    public Dropdown select(int i) {
      selected = i;
      return this;
    }

    public float getValue() {
      return selected;
    }

    int rows() {
      return Math.min(maxRows, items.size());
    }

    /** The list opens below the bar, or above it when there is not enough room. */
    float listY() {
      float hList = rows() * ITEM_H;
      return y + h + hList <= app.height ? y + h : y - hList;
    }

    boolean listContains(float mx, float my) {
      float ly = listY();
      return mx >= x && mx < x + w && my >= ly && my < ly + rows() * ITEM_H;
    }

    boolean hasScrollbar() {
      return items.size() > maxRows;
    }

    int itemAt(float mx, float my) {
      if (!listContains(mx, my)) return -1;
      if (hasScrollbar() && mx >= x + w - 10) return -1;
      int i = first + (int) ((my - listY()) / ITEM_H);
      return i < items.size() ? i : -1;
    }

    void scroll(int rows) {
      first = PApplet.constrain(first + rows, 0, Math.max(0, items.size() - maxRows));
    }

    void scrollbarPress(float my) {
      float f = (my - listY()) / (rows() * ITEM_H);
      first = PApplet.constrain(Math.round(f * items.size() - maxRows / 2f), 0, Math.max(0, items.size() - maxRows));
    }

    void revealSelected() {
      hover = selected;
      if (selected >= 0) first = PApplet.constrain(selected - maxRows / 2, 0, Math.max(0, items.size() - maxRows));
      else first = 0;
    }

    void moveHover(int d) {
      hover = PApplet.constrain(hover + d, 0, items.size() - 1);
      if (hover < first) first = hover;
      if (hover >= first + maxRows) first = hover - maxRows + 1;
    }

    /** Type-ahead: jump to the next item starting with the letter. */
    void jumpTo(char c) {
      String s = String.valueOf(c).toLowerCase(Locale.ROOT);
      int n = items.size();
      for (int k = 1; k <= n; k++) {
        int i = (Math.max(hover, -1) + k) % n;
        if (items.get(i).toLowerCase(Locale.ROOT).startsWith(s)) {
          hover = i;
          moveHover(0);
          return;
        }
      }
    }

    void draw() {
      boolean isOpen = open == this;
      app.noStroke();
      app.fill(isOpen ? FG : hover() ? BG_HOVER : BG);
      app.rect(x, y, w, h);
      app.fill(TEXT);
      app.textAlign(PConstants.LEFT, PConstants.CENTER);
      app.text(fit(caption, w - 22), x + 6, y + h / 2f - 1);
      // arrow
      float ax = x + w - 12, ay = y + h / 2f;
      if (isOpen) app.triangle(ax - 4, ay + 2, ax + 4, ay + 2, ax, ay - 3);
      else app.triangle(ax - 4, ay - 2, ax + 4, ay - 2, ax, ay + 3);
    }

    void drawList() {
      float ly = listY();
      int rows = rows();
      app.stroke(BORDER);
      app.fill(LIST_BG);
      app.rect(x, ly, w, rows * ITEM_H);
      app.noStroke();
      int mouseRow = itemAt(app.mouseX, app.mouseY);
      if (mouseRow >= 0) hover = mouseRow;
      float textW = w - (hasScrollbar() ? 16 : 8);
      for (int r = 0; r < rows; r++) {
        int i = first + r;
        if (i >= items.size()) break;
        float iy = ly + r * ITEM_H;
        if (i == hover) {
          app.fill(FG);
          app.rect(x + 1, iy, w - 2, ITEM_H);
        } else if (i == selected) {
          app.fill(BG_HOVER);
          app.rect(x + 1, iy, w - 2, ITEM_H);
        }
        app.fill(i == selected ? 0xffffffff : TEXT);
        app.textAlign(PConstants.LEFT, PConstants.CENTER);
        app.text(fit(items.get(i), textW), x + 6, iy + ITEM_H / 2f - 1);
      }
      if (hasScrollbar()) {
        float th = rows * ITEM_H;
        float bh = Math.max(12, th * maxRows / items.size());
        float by = ly + (th - bh) * first / Math.max(1, items.size() - maxRows);
        app.fill(0xff555555);
        app.rect(x + w - 8, ly + 1, 6, th - 2);
        app.fill(TEXT_DIM);
        app.rect(x + w - 8, by, 6, bh);
      }
    }

    /** Shorten text with an ellipsis so it fits the width. */
    String fit(String s, float maxW) {
      if (app.textWidth(s) <= maxW) return s;
      String e = "\u2026";
      int n = s.length();
      while (n > 0 && app.textWidth(s.substring(0, n) + e) > maxW) n--;
      return s.substring(0, n) + e;
    }
  }
}
