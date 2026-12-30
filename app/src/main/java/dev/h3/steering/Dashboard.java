package dev.h3.steering;

import static dev.h3.steering.Main.*;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

final class Dashboard implements Runnable {
  final Main c;
  final SharedPreferences p;
  final Handler h = new Handler();
  static final int BG = 0xff121519,
      CARD = 0xff1e2329,
      GRAY = 0xffaeb9c4,
      WHITE = 0xfff4f6f7,
      ORANGE = 0xffff9855,
      GREEN = 0xff75ddba;
  final String[] tabs = {"Руль", "Интервалы", "Диагностика", "Журнал"};
  int tab;
  boolean wide;
  TextView link, live, values, history, detail, assist;
  ScrollView scroll;

  Dashboard(Main context) {
    c = context;
    p = prefs(c);
    wide = c.getResources().getConfiguration().screenWidthDp >= 760;
  }

  int dp(int x) {
    return Math.round(c.getResources().getDisplayMetrics().density * x);
  }

  GradientDrawable box(int color) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    b.setCornerRadius(dp(14));
    return b;
  }

  LinearLayout col() {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(1);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(c);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  void add(LinearLayout l, View v, boolean share) {
    LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(share ? 0 : -1, -2, share ? 1 : 0);
    q.setMargins(dp(4), dp(4), dp(4), dp(4));
    l.addView(v, q);
  }

  TextView label(String t, int size, int color) {
    TextView v = new TextView(c);
    v.setText(t);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setPadding(dp(6), dp(4), dp(6), dp(4));
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  TextView action(String t, boolean selected, View.OnClickListener listener) {
    TextView v = label(t, 15, selected ? BG : WHITE);
    v.setTypeface(Typeface.create("sans-serif-medium", 0));
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(48));
    v.setFocusable(true);
    v.setSelected(selected);
    StateListDrawable bg = new StateListDrawable();
    bg.addState(new int[] {android.R.attr.state_pressed}, box(0xffcc7545));
    bg.addState(new int[] {android.R.attr.state_focused}, box(0xff75523c));
    bg.addState(new int[] {}, box(selected ? ORANGE : 0xff303740));
    v.setBackground(bg);
    v.setOnClickListener(listener);
    return v;
  }

  LinearLayout card(LinearLayout parent, String name) {
    LinearLayout l = col();
    l.setBackground(box(CARD));
    l.setPadding(dp(10), dp(10), dp(10), dp(12));
    l.addView(label(name, 14, ORANGE));
    add(parent, l, false);
    return l;
  }

  void show(int page) {
    tab = page;
    live = values = history = detail = assist = null;
    LinearLayout root = col();
    root.setBackgroundColor(BG);
    root.setPadding(dp(10), dp(6), dp(10), dp(8));
    LinearLayout header = row();
    ImageView logo = new ImageView(c);
    logo.setImageResource(c.getApplicationInfo().icon);
    header.addView(logo, dp(44), dp(44));
    TextView title =
        label(wide ? "H3   /   STEERING PARK   BETA" : "H3 Park Beta", wide ? 21 : 17, WHITE);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    link = label("", 14, GRAY);
    header.addView(link);
    root.addView(header);
    LinearLayout nav = row();
    for (int i = 0; i < 4; i++) {
      final int k = i;
      add(nav, action(tabs[i], i == tab, v -> show(k)), true);
    }
    root.addView(nav);
    scroll = new ScrollView(c);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout body = wide ? row() : col();
    body.setGravity(Gravity.TOP);
    scroll.addView(body);
    LinearLayout a = col(), b = col();
    add(body, a, wide && tab != 3);
    if (tab != 3) add(body, b, wide);
    if (page == 0) home(a, b);
    else if (page == 1) timers(a, b);
    else if (page == 2) diagnostics(a, b);
    else journal(a);
    c.setContentView(root);
    update();
  }

  void home(LinearLayout a, LinearLayout b) {
    LinearLayout l = card(a, "ПРЕДПОЧТИТЕЛЬНОЕ УСИЛИЕ");
    TextView chosen = label(titles[target(c)], 32, WHITE);
    chosen.setTypeface(Typeface.DEFAULT_BOLD);
    l.addView(chosen);
    LinearLayout buttons = row();
    for (int i = 0; i < 3; i++) {
      final int k = i;
      add(
          buttons,
          action(
              titles[k],
              target(c) == k,
              v -> {
                cancel();
                p.edit().putInt("want", k).apply();
                show(0);
              }),
          true);
    }
    l.addView(buttons);
    l.addView(
        label(
            "После запуска — " + Panel.startup / 1000 + " с. При переходе в P и 0 км/ч — сразу. При смене режима уже в P — "
                + Panel.open / 1000
                + " с.",
            16,
            GRAY));
    LinearLayout controls = card(a, "УПРАВЛЕНИЕ");
    toggle(controls, "Наблюдение", "enabled", true);
    toggle(controls, "Автовыбор через меню GWM", "auto", false);
    controls.addView(label("Для автовыбора отключите службу 1.8.4. Оставьте открытым главный экран, бету или GWM.", 15, GRAY));
    toggle(controls, "Автозапуск после загрузки", "boot", false);
    LinearLayout status = card(b, "СОСТОЯНИЕ");
    live = label("", 21, WHITE);
    status.addView(live);
    values = label("", 16, GRAY);
    status.addView(values);
    LinearLayout access = card(b, "ШТАТНОЕ МЕНЮ");
    assist = label("", 16, GREEN);
    access.addView(assist);
    add(
        access,
        action(
            "Настроить автовыбор",
            false,
            v -> open(new Intent("android.settings.ACCESSIBILITY_SETTINGS"))),
        false);
    add(
        access,
        action(
            "Открыть меню GWM",
            false,
            v -> {
              Reading r = sample;
              if (!auto(c)) {
                toast("Только наблюдение • меню отключено");
                return;
              }
              if (request != null || retry != null || !enabled(c) || !connected
                  || r == null
                  || r.gear != 3
                  || r.speed != 0
                  || !r.safe()) {
                toast("Нужны свежие данные, P и 0 км/ч");
                return;
              }
              open(Selection.menu());
            }),
        false);
  }

  void toggle(LinearLayout l, String text, String key, boolean def) {
    Switch s = new Switch(c);
    s.setText(text);
    s.setTextColor(WHITE);
    s.setTextSize(16);
    s.setMinHeight(dp(50));
    s.setChecked(p.getBoolean(key, def));
    s.setOnCheckedChangeListener(
        (v, on) -> {
          p.edit().putBoolean(key, on).apply();
          if (key.equals("auto")) {
            cancel();
            record(c, on ? "Автовыбор разрешён" : "Только наблюдение");
            update();
          }
          if (key.equals("enabled")) {
            Intent intent = new Intent(c, Watch.class);
            if (on) c.startService(intent);
            else {
              cancel();
              c.stopService(intent);
            }
            update();
          }
        });
    l.addView(s);
  }

  void timers(LinearLayout a, LinearLayout b) {
    LinearLayout x = card(a, "МЕНЮ И ВЫБОР"), y = card(b, "ОПРОС И СВЯЗЬ");
    for (int i = 0; i < Panel.limits.length; i++) timer(i < 3 || i == 6 || i == 8 ? x : y, i);
    add(
        a,
        action(
            "Восстановить интервалы",
            false,
            v -> {
              SharedPreferences.Editor ed = p.edit();
              for (int i = 0; i < Panel.limits.length; i++) ed.remove("interval" + i);
              ed.apply();
              load(c);
              show(1);
            }),
        false);
  }

  void timer(LinearLayout l, int i) {
    int[] s = Panel.limits[i];
    TextView name = label("", 16, WHITE);
    l.addView(name);
    SeekBar bar = new SeekBar(c);
    bar.setMax((s[1] - s[0]) / s[2]);
    bar.setMinimumHeight(dp(44));
    bar.setContentDescription(Panel.names[i]);
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ORANGE));
    bar.setThumbTintList(android.content.res.ColorStateList.valueOf(ORANGE));
    SeekBar.OnSeekBarChangeListener listener =
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar b, int n, boolean user) {
            int value = s[0] + n * s[2];
            name.setText(Panel.names[i] + "    " + value + (s[1] < 100 ? " с" : " мс"));
            if (user) {
              p.edit().putInt("interval" + i, value).apply();
              Panel.set(i, value);
            }
          }

          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {}
        };
    bar.setProgress((interval(c, i) - s[0]) / s[2]);
    bar.setOnSeekBarChangeListener(listener);
    listener.onProgressChanged(bar, bar.getProgress(), false);
    l.addView(bar);
  }

  String permission(String key) {
    return key
        + "   "
        + (c.checkCallingOrSelfPermission("com.gwm.android.adapter.permission." + key) == 0
            ? "выдано"
            : "не выдано");
  }

  void diagnostics(LinearLayout a, LinearLayout b) {
    LinearLayout left = card(a, "ПОДКЛЮЧЕНИЕ");
    detail = label("", 17, WHITE);
    left.addView(detail);
    LinearLayout right = card(b, "ПРИЛОЖЕНИЕ И МАГНИТОЛА");
    String adapter;
    try {
      adapter =
          c.getPackageManager().getPackageInfo("com.gwm.android.adapter.server", 0).versionName;
    } catch (Exception e) {
      adapter = "недоступен";
    }
    String center;
    try {
      center = c.getPackageManager().getPackageInfo(Selection.PK, 0).versionName;
    } catch (Exception e) {
      center = "недоступно";
    }
    String report =
        "H3 Steering Park   1.9.0-beta.1\n"
            + c.getPackageName()
            + "\n"
            + ((c.getApplicationInfo().flags & 129) != 0 ? "Системное" : "Пользовательское")
            + " приложение\nAndroid "
            + Build.VERSION.RELEASE
            + "   •   API "
            + Build.VERSION.SDK_INT
            + "\n"
            + Build.MODEL
            + "\n"
            + Build.DISPLAY
            + "\n"
            + Build.VERSION.INCREMENTAL
            + "\nGWM   "
            + adapter + "\nМеню GWM   " + center;
    right.addView(label(report, 16, WHITE));
    add(
        right,
        action("Копировать диагностику", false, v -> copy(report + "\n" + detail.getText())),
        false);
  }

  void journal(LinearLayout a) {
    LinearLayout tools = row();
    add(tools, action("Копировать", false, v -> copy(p.getString("log", ""))), true);
    add(
        tools,
        action(
            "Сохранить TXT",
            false,
            v -> {
              try {
                c.startActivityForResult(
                    new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TITLE, "H3-Steering.txt"),
                    9);
              } catch (RuntimeException e) {
                toast("Используйте копирование");
              }
            }),
        true);
    a.addView(tools);
    history = label("", 15, GRAY);
    history.setTextIsSelectable(true);
    card(a, "СОБЫТИЯ   /   НОВЫЕ СВЕРХУ").addView(history);
  }

  void open(Intent intent) {
    try {
      c.startActivity(intent);
    } catch (RuntimeException e) {
      toast("Экран недоступен");
    }
  }

  void copy(String s) {
    ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE))
        .setPrimaryClip(ClipData.newPlainText("H3", s));
    toast("Скопировано");
  }

  void toast(String s) {
    Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
  }

  void update() {
    Reading r = sample;
    boolean fresh = r != null && now() - r.time <= Math.max(Panel.drive + 1200, 2500);
    String signal = !enabled(c) ? "Пауза" : connected && fresh ? "GWM подключён" : "Нет данных";
    link.setText(signal);
    link.setTextColor(connected && fresh && enabled(c) ? GREEN : GRAY);
    String service = !auto(c) ? "Только наблюдение" : helper == null ? "Автовыбор отключён" : "Автовыбор включён";
    String data = fresh ? r.summary() : "Жду данные автомобиля";
    long left = Math.max(0, deadline - now());
    String countdown = fresh && left > 0 ? " • " + ((left + 999) / 1000) + " с" : "";
    if (live != null) {
      live.setText(enabled(c) ? state + countdown : "Наблюдение остановлено");
      values.setText(enabled(c) ? data : "Включите наблюдение для чтения GWM");
      assist.setText(service);
      assist.setTextColor(!auto(c) || helper == null ? ORANGE : GREEN);
    }
    if (detail != null)
      detail.setText(
          signal
              + "\n"
              + service
              + "\n"
              + data
              + "\nЦель • " + titles[target(c)] + "\n" + state + countdown
              + "\nПоследний результат • " + outcome
              + "\nРасхождений / нажатий / подтверждений   " + checks + " / " + clicks + " / " + confirmed
              + "\nСбросов по углу   " + angleResets
              + "\nID кнопки   " + buttonId
              + "\nОтвет GWM   " + (r == null ? "—" : (r.received - r.time) + " мс")
              + "\nПоследнее чтение   "
              + (r == null ? "—" : (now() - r.time) / 1000 + " с назад")
              + "\n"
              + permission("GET_DATA")
              + "\n"
              + permission("SET_DATA")
              + "\nПрямая запись не используется.");
    if (history != null) {
      String log = p.getString("log", "Событий пока нет");
      if (!log.contentEquals(history.getText())) history.setText(log);
    }
  }

  public void run() {
    update();
    h.postDelayed(this, Panel.refresh);
  }

  void stop() {
    h.removeCallbacks(this);
  }
}
