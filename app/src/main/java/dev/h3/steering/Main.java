package dev.h3.steering;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;

public class Main extends Activity {
  static final String[] titles = {"Комфорт", "Спорт", "Лёгкий"};
  static volatile String state = "Подключение к GWM";
  static volatile boolean connected;
  static volatile Selection helper;
  static volatile Reading sample;
  static volatile Job request;

  static long now() {
    return SystemClock.elapsedRealtime();
  }

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("trace", 0);
  }

  static int target(Context c) {
    return Math.max(0, Math.min(2, prefs(c).getInt("want", 0)));
  }

  static boolean enabled(Context c) {
    return prefs(c).getBoolean("enabled", true);
  }

  static int interval(Context c, int i) {
    return Panel.bound(i, prefs(c).getInt("interval" + i, Panel.limits[i][3]));
  }

  static void load(Context c) {
    for (int i = 0; i < Panel.limits.length; i++) Panel.set(i, interval(c, i));
  }

  static void record(Context c, String m) {
    String s =
        new java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date())
            + "   "
            + m
            + "\n"
            + prefs(c).getString("log", "");
    prefs(c).edit().putString("log", s.substring(0, Math.min(26000, s.length()))).apply();
  }

  static class Reading {
    final int mode, wheel, gear;
    final double speed, angle;
    final long time;

    Reading(String[] a, long t) {
      mode = Integer.parseInt(a[0]);
      wheel = Integer.parseInt(a[1]);
      speed = Double.parseDouble(a[2]);
      angle = Double.parseDouble(a[3]);
      gear = Integer.parseInt(a[4]);
      time = t;
    }

    boolean valid() {
      return mode >= 0
          && mode <= 99
          && wheel >= 0
          && wheel < 3
          && gear >= 0
          && Math.abs(angle) <= 1080
          && !Double.isInfinite(speed)
          && !Double.isNaN(speed);
    }

    boolean safe() {
      return valid() && gear == 3 && speed == 0 && now() - time <= 650;
    }

    String summary() {
      return "Режим "
          + mode
          + "   /   "
          + titles[wheel]
          + "   /   КП "
          + (gear == 3 ? "P" : gear)
          + "   /   "
          + speed
          + " км/ч";
    }
  }

  static class Job {
    final Reading before;
    final int want;
    final long start = now();
    long clicked;
    int window = -1;

    Job(Reading r, int w) {
      before = r;
      want = w;
    }

    boolean matches(Context c) {
      Reading r = sample;
      return request == this
          && enabled(c)
          && connected
          && target(c) == want
          && r != null
          && r.valid()
          && r.gear == 3
          && r.speed == 0
          && r.mode == before.mode
          && r.angle == before.angle
          && (r.wheel == before.wheel || clicked != 0 && r.wheel == want);
    }

    boolean valid(Context c) {
      return matches(c) && sample.safe();
    }

    String reason = "нет свежего ответа GWM";
    boolean waited;
  }

  static void cancel() {
    request = null;
  }

  static void finishJob(Context c, String msg) {
    cancel();
    state = msg;
    record(c, msg);
  }

  static void begin(Context c, Reading r, int want) {
    if (helper == null) {
      finishJob(c, "Включите службу автовыбора");
      return;
    }
    request = new Job(r, want);
    state = "Выбираю «" + titles[want] + "»";
    record(c, state);
    try {
      helper.launch(request);
    } catch (RuntimeException e) {
      finishJob(c, "Не удалось открыть меню GWM");
    }
  }

  static void advance(Context c, Reading r) {
    Job j = request;
    if (j == null) return;
    if (!j.matches(c) || now() - r.time > 1250 || helper == null) {
      finishJob(c, "Условия изменились • выбор отменён");
      return;
    }
    if (j.clicked > 0 && r.time > j.clicked && r.wheel == j.want && j.valid(c)) {
      helper.back(j);
      finishJob(c, "Подтверждено • " + titles[j.want]);
    }
  }

  public static class Watch extends Monitor {}

  public static class ReturnService extends Selection {}

  public static class Boot extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
      if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())
          && enabled(c)
          && prefs(c).getBoolean("boot", false)) c.startService(new Intent(c, Watch.class));
    }
  }

  Dashboard dashboard;

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    load(this);
    dashboard = new Dashboard(this);
    dashboard.show(b == null ? 0 : b.getInt("tab", 0));
    if (enabled(this)) startService(new Intent(this, Watch.class));
  }

  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", dashboard.tab);
  }

  protected void onStart() {
    super.onStart();
    dashboard.run();
  }

  protected void onStop() {
    dashboard.stop();
    super.onStop();
  }

  protected void onActivityResult(int k, int code, Intent data) {
    super.onActivityResult(k, code, data);
    if (k == 9 && code == RESULT_OK && data != null)
      try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
        out.write(prefs(this).getString("log", "").getBytes("UTF-8"));
        dashboard.toast("Журнал сохранён");
      } catch (Exception e) {
        dashboard.toast("Не удалось сохранить журнал");
      }
  }
}
