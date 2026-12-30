package dev.h3.steering;

class Gate {
  int mode = -1, target = -1, initial = -1;
  boolean pending;
  boolean starting = true;
  long previousSleep = -1;

  // elapsedRealtime includes deep sleep, uptimeMillis excludes it.
  void clock(long elapsed, long uptime) {
    long sleep = elapsed - uptime;
    if (previousSleep >= 0 && sleep - previousSleep >= 10000) {
      reset();
      pending = arriving = false;
      starting = true;
    }
    previousSleep = sleep;
  }

  // Arm only after a non-P sample. A speed fluctuation in P is not a new arrival.
  boolean arriving;
  long last = -1, from = -1;
  final Guard.Angle angle = new Guard.Angle();
  long deadline;
  int angleResets;

  void gap() {
    from = -1;
    deadline = 0;
    initial = -1;
  }

  void reset() {
    gap();
    last = -1;
    mode = -1;
  }

  int delay(boolean active, double speed) {
    return speed != 0 ? Panel.drive : active || from >= 0 ? Panel.fast : Panel.idle;
  }

  String sample(long t, int m, int wheel, int want, double speed, double a, int gear) {
    if (last >= 0 && (t <= last || t - last > 1250)) gap();
    if (m < 0
        || m > 99
        || wheel < 0
        || wheel > 2
        || want < 0
        || want > 2
        || Double.isNaN(speed)
        || Double.isInfinite(speed)
        || Double.isNaN(a)
        || Math.abs(a) > 1080
        || gear < 0) {
      gap();
      return "Нет достоверных данных GWM";
    }
    if (mode >= 0 && m != mode) {
      pending = true;
      gap();
    }
    if (want != target) gap();
    mode = m;
    last = t;
    target = want;
    if (gear != 3 || speed != 0) {
      if (gear != 3) {
        arriving = true;
        starting = false;
      }
      gap();
      return pending ? "Смена режима сохранена • жду P и 0 км/ч" : "Наблюдение • жду P и 0 км/ч";
    }
    boolean justParked = arriving;
    arriving = false;
    if (!starting && !justParked && !pending) return "В P • жду смену режима";
    boolean moved = from >= 0 && !angle.include(a);
    if (moved) angleResets++;
    if (from < 0 || moved || initial != wheel) {
      from = t;
      angle.start(a);
      initial = wheel;
    }
    deadline = from + (starting ? Panel.startup : Panel.open);
    if (starting && t - from < Panel.startup) return "Запуск • жду стабильных данных в P";
    if (!starting && !justParked && t - from < Panel.open) return "В P • проверяю остановку и положение руля";
    starting = false;
    pending = false;
    gap();
    return wheel == want ? "Усилие уже совпадает" : "OPEN";
  }
}
