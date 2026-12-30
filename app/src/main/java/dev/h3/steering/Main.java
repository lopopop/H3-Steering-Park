package dev.h3.steering;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;

public class Main extends Activity {
  static final String[] titles = Menu.titles;
  static volatile String state = "Подключение к GWM";
  static volatile boolean connected;
  static volatile Selection helper;
  static volatile Reading sample;
  static volatile Job request;

  static Guard.Retry retry;
  static long deadline;
  static int checks, clicks, confirmed, angleResets;
  static String outcome = "Проверок пока нет";
  static String buttonId = "—";

  static boolean auto(Context c) {
    return prefs(c).getBoolean("auto", false);
  }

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
    final long time, received;

    Reading(String[] a, long t) {
      mode = Integer.parseInt(a[0]);
      wheel = Integer.parseInt(a[1]);
      speed = Double.parseDouble(a[2]);
      angle = Double.parseDouble(a[3]);
      gear = Integer.parseInt(a[4]);
      time = t;
      received = now();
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
          + " км/ч   /   " + angle + "°";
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
          && auto(c)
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
    boolean waited, leaveOpen;
  }

  static void cancel() {
    request = null;
    retry = null;
    deadline = 0;
  }

  static void finishJob(Context c, String msg) {
    cancel();
    outcome = state = msg;
    record(c, msg);
  }

  static void begin(Context c, Reading r, int want, boolean second) {
    deadline = 0;
    if (!second) checks++;
    if (!auto(c)) {
      finishJob(c, "Только наблюдение • нужен «" + titles[want] + "»");
      return;
    }
    if (!enabled(c) || !connected || !r.safe() || target(c) != want || r.wheel == want) {
      finishJob(c, "Пропуск • изменились условия или устарели данные");
      return;
    }
    String reason = "Служба автовыбора недоступна";
    if (helper != null) {
      try {
        if (helper.stableActive()) {
          finishJob(c, "Отключите службу автовыбора 1.8.4");
          return;
        }
        if (helper.available() && r.safe()) {
          request = new Job(r, want);
          state = "Выбираю «" + titles[want] + "»";
          record(c, state);
          helper.launch(request);
          return;
        }
        reason = "Другое окно • нужен главный экран или GWM";
      } catch (RuntimeException e) {
        reason = "Не удалось открыть меню GWM";
      }
    }
    finishJob(c, reason + (second ? " • пропуск" : " • повтор через 3 с"));
    if (!second) {
      retry = new Guard.Retry(now(), r.mode, r.wheel, want, r.angle);
      deadline = retry.since + 3000;
    }
  }

  static boolean retryPending(Context c, Reading r) {
    Guard.Retry q = retry;
    if (q == null) return false;
    if (!auto(c) || !r.safe() ||
        !q.allowed(now(), r.mode, r.wheel, target(c), r.angle, r.gear, r.speed)) {
      finishJob(c, "Повтор отменён • данные или условия изменились");
      return false;
    }
    if (r.time >= q.since + 3000) {
      retry = null;
      begin(c, r, q.want, true);
    }
    return true;
  }

  static void advance(Context c, Reading r) {
    Job j = request;
    if (j == null) return;
    if (!j.matches(c) || now() - r.time > 1250 || helper == null) {
      finishJob(c, "Условия изменились • выбор отменён");
      return;
    }
    if (j.clicked > 0 && r.time > j.clicked && r.wheel == j.want && j.valid(c)) {
      confirmed++;
      if (!j.leaveOpen) helper.back(j);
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
