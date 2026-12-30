package dev.h3.steering;

import static dev.h3.steering.Main.*;

import android.app.*;
import android.content.*;
import android.os.*;

public abstract class Monitor extends Service implements ServiceConnection {
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final HandlerThread thread = new HandlerThread("GWM reader");
  private Handler reader;
  private boolean bound;
  private volatile IBinder remote;
  private volatile boolean done;
  private final Gate gate = new Gate();
  private final Runnable reconnect =
      () -> {
        if (!done && remote == null) {
          release();
          connect();
        }
      };

  public IBinder onBind(Intent i) {
    return null;
  }

  public void onCreate() {
    super.onCreate();
    load(this);
    record(
        this,
        "1.9.0-beta.1 • запуск " + Panel.startup + " мс, при смене режима в P "
            + Panel.open
            + " мс, поиск "
            + Panel.first
            + " мс, опрос "
            + Panel.fast
            + " мс");
    PendingIntent show =
        PendingIntent.getActivity(
            this,
            74,
            new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            0x04000000);
    startForeground(
        74,
        new Notification.Builder(this)
            .setSmallIcon(getApplicationInfo().icon)
            .setContentTitle("H3 Steering Park Beta")
            .setContentText("Наблюдение включено")
            .setContentIntent(show)
            .setOngoing(true)
            .build());
    thread.start();
    reader = new Handler(thread.getLooper());
    connect();
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (!enabled(this)) stopSelf();
    return START_STICKY;
  }

  void release() {
    if (bound) {
      unbindService(this);
      bound = false;
    }
  }

  void connect() {
    state = "Подключение к GWM";
    try {
      bound =
          bindService(
              new Intent()
                  .setClassName(
                      "com.gwm.android.adapter.server",
                      "com.gwm.android.adapter.server.GwmAdapterService"),
              this,
              BIND_AUTO_CREATE);
    } catch (RuntimeException e) {
      record(this, e.toString());
    }
    if (!bound) {
      state = "Сервис GWM недоступен";
      record(this, state);
    }
    ui.postDelayed(reconnect, Panel.retry);
  }

  public void onServiceConnected(ComponentName name, IBinder b) {
    if (done) return;
    ui.removeCallbacks(reconnect);
    remote = b;
    connected = true;
    record(this, "Подключено к GWM");
    reader.post(
        () -> {
          if (remote != b) return;
          gate.reset();
          poll(b);
        });
  }

  public void onServiceDisconnected(ComponentName name) {
    lost();
  }

  void lost() {
    if (done) return;
    remote = null;
    connected = false;
    sample = null;
    cancel();
    release();
    outcome = state = "Связь с GWM потеряна";
    record(this, state);
    ui.removeCallbacks(reconnect);
    ui.postDelayed(reconnect, Panel.retry);
  }

  // Read all five properties in one adapter transaction. No write operation.
  String[] read(IBinder b) throws Exception {
    String api = "com.gwm.android.adapter.IGwmAdapterService";
    if (!api.equals(b.getInterfaceDescriptor())) throw new Exception("Неизвестный сервис");
    Parcel request = Parcel.obtain(), reply = Parcel.obtain();
    try {
      request.writeInterfaceToken(api);
      request.writeInt(1);
      request.writeString(getPackageName());
      request.writeStringArray(
          new String[] {
            "car.drive_setting.drive_mode",
            "car.drive_setting.steering_wheel_assist_mode",
            "car.basic.vehicle_speed",
            "car.basic.steering_wheel_angle",
            "car.basic.gear_status"
          });
      request.writeStringArray(null);
      request.writeInt(1);
      if (!b.transact(1, request, reply, 0)) throw new Exception("Чтение недоступно");
      reply.readException();
      String[] a = reply.createStringArray();
      if (a == null || a.length != 5) throw new Exception("Неполный ответ");
      return a;
    } finally {
      request.recycle();
      reply.recycle();
    }
  }

  private void poll(IBinder b) {
    if (done || remote != b) return;
    long start = now();
    try {
      String[] a = read(b);
      long t = now();
      gate.clock(t, SystemClock.uptimeMillis());
      if (remote != b || done) return;
      if (t - start > 500) throw new IllegalArgumentException("Задержка ответа GWM");
      Reading r = new Reading(a, start);
      if (!r.valid()) throw new IllegalArgumentException("Некорректные данные GWM");
      int want = target(this);
      String message = gate.sample(t, r.mode, r.wheel, want, r.speed, r.angle, r.gear);
      long until = gate.deadline;
      int resets = gate.angleResets;
      int delay = gate.delay(request != null || message.equals("OPEN"), r.speed);
      ui.post(
          () -> {
            if (done || remote != b || !enabled(this)) return;
            Reading old = sample;
            sample = r;
            angleResets = resets;
            if (retryPending(this, r)) return;
            deadline = until;
            if (request != null) {
              advance(this, r);
              return;
            }
            if (message.equals("OPEN")) {
              begin(this, r, want, false);
            } else if (request == null) {
              if (!message.equals(state)
                  || old == null
                  || old.mode != r.mode
                  || old.wheel != r.wheel) record(this, message + " • " + r.summary());
              state = message;
            }
          });
      if (!done) reader.postDelayed(() -> poll(b), delay);
    } catch (Exception e) {
      gate.reset();
      ui.post(
          () -> {
            if (done || remote != b) return;
            if (request != null || retry != null) finishJob(this, "Отмена • нет данных");
            cancel();
            sample = null;
            state = "Нет данных GWM";
            record(this, e.toString());
            if (!(e instanceof IllegalArgumentException)) lost();
          });
      if (e instanceof IllegalArgumentException && !done)
        reader.postDelayed(() -> poll(b), Panel.drive);
    }
  }

  public void onDestroy() {
    done = true;
    remote = null;
    connected = false;
    cancel();
    sample = null;
    state = "Наблюдение остановлено";
    ui.removeCallbacksAndMessages(null);
    reader.removeCallbacksAndMessages(null);
    release();
    thread.quit();
    stopForeground(true);
    super.onDestroy();
  }
}
