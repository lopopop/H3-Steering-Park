package dev.h3.steering;

final class Guard {
  // Bound the entire spread, never accumulate successive small movements.
  static final class Angle {
    double low, high;
    void start(double a) { low = high = a; }
    boolean include(double a) {
      low = Math.min(low, a);
      high = Math.max(high, a);
      return high - low <= 0.100000001;
    }
  }

  static final class Retry {
    final long since;
    final int mode, wheel, want;
    final double angle;
    Retry(long t, int m, int w, int goal, double a) {
      since = t;
      mode = m;
      wheel = w;
      want = goal;
      angle = a;
    }
    boolean allowed(long t, int m, int w, int goal, double a, int gear, double speed) {
      return t >= since && t - since <= 5000 && mode == m && wheel == w
          && want == goal && a == angle && gear == 3 && speed == 0;
    }
  }
}
