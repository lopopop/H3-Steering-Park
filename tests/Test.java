package dev.h3.steering;

class Test {
  static void check(boolean c) {
    if (!c) throw new AssertionError();
  }

  static boolean run(Gate g, long t, int mode, int wheel, int gear, double speed, double angle) {
    return "OPEN".equals(g.sample(t, mode, wheel, 2, speed, angle, gear));
  }

  public static void main(String[] args) {
    check(Timing.check(1000, 1000, 1651) == Timing.Result.WAIT);
    check(Timing.check(1000, 1690, 1751) == Timing.Result.READY);
    check(Timing.check(1000, 1690, 2340) == Timing.Result.READY);
    check(Timing.check(1000, 1690, 2341) == Timing.Result.WAIT);
    check(Timing.check(1000, 1690, 2941) == Timing.Result.STOP);
    check(Timing.check(1000, 6500, 6501) == Timing.Result.STOP);
    check(Timing.check(1000, 6500, 6500) == Timing.Result.READY);
    check(Timing.check(1000, 1100, 1099) == Timing.Result.STOP);
    System.out.println("8 timing checks passed");
    check(Panel.open == 6000 && Panel.limits[0][3] == 6);
    check(Panel.startup == 20000 && Panel.limits[8][3] == 20);
    for (int seconds = 10; seconds <= 60; seconds += 5) {
      Panel.set(8, seconds);
      Gate boot = new Gate();
      boot.clock(0, 0);
      int limit = seconds * 1000;
      for (int t = 0; t < limit; t += 500) check(!run(boot,t,1,0,3,0,0));
      check(run(boot,limit,1,0,3,0,0));
      check(!run(boot,limit+500,1,0,3,0,0));
      boot.reset();
      check(!run(boot,limit+1000,1,0,3,0,0));
      check(!run(boot,limit*3,1,0,3,0,0));
      boot.clock(limit*3+15000,limit*3);
      for (int t=0;t<limit;t+=500)
        check(!run(boot,limit*3+15000+t,1,0,3,0,0));
      check(run(boot,limit*4+15000,1,0,3,0,0));
      Gate matching = new Gate();
      for(int t=0;t<=limit;t+=500)check(!run(matching,t,1,2,3,0,0));
      check(!matching.starting);
      Gate leave = new Gate();
      check(!run(leave,0,1,0,3,0,0));
      check(!run(leave,500,1,0,4,0,0));
      check(run(leave,1000,1,0,3,0,0));
    }
    Panel.set(8,20);
    System.out.println("Startup and resume checks passed");
    Gate parked = new Gate();
    check(!run(parked, 0, 1, 0, 3, 0, 0));
    for (int t = 500; t < 23000; t += 500) check(!run(parked, t, 2, 0, 3, 0, t >= 3000 ? 5 : 0));
    check(run(parked, 23000, 2, 0, 3, 0, 5));
    // No drive mode changes. Initial P and speed jitter must not trigger.
    Gate cycle = new Gate();
    check(!run(cycle, 0, 1, 0, 3, 0, 0));
    check(!run(cycle, 500, 1, 0, 3, 1, 0));
    check(!run(cycle, 1000, 1, 0, 3, 0, 0));
    for (int k = 1; k <= 3; k++) {
      long t = 5000L * k;
      check(!run(cycle, t, 1, 0, 4, 10, 0));
      check(!run(cycle, t + 500, 1, 0, 3, 1, 0));
      check(run(cycle, t + 1000, 1, 0, 3, 0, 0));
      check(!run(cycle, t + 1500, 1, 0, 3, 0, 0));
    }
    check(!run(cycle, 20000, 1, 2, 0, 0, 0));
    check("Усилие уже совпадает".equals(cycle.sample(20500, 1, 2, 2, 0, 0, 3)));
    check(!run(cycle, 21000, 1, 0, 3, 0, 0));
    System.out.println("Parking cycles passed");
    new MenuTest().run();
    Gate noise = new Gate();
    for (int t = 0; t < 20000; t += 500)
      check(!run(noise, t, 1, 0, 3, 0, (t / 500 % 2) * 0.1));
    check(run(noise, 20000, 1, 0, 3, 0, 0));
    Gate drift = new Gate();
    for (int t = 0; t < 60000; t += 500)
      check(!run(drift, t, 1, 0, 3, 0, t * 0.0001));
    check(drift.angleResets > 0);
    Guard.Retry q = new Guard.Retry(0, 1, 0, 2, 0);
    check(q.allowed(3000, 1, 0, 2, 0, 3, 0));
    check(!q.allowed(5001, 1, 0, 2, 0, 3, 0));
    check(!q.allowed(3000, 1, 0, 2, 0, 4, 0));
    check(!q.allowed(3000, 1, 0, 2, 0, 3, 1));
    check(!q.allowed(3000, 2, 0, 2, 0, 3, 0));
    check(!q.allowed(3000, 1, 0, 2, 0.1, 3, 0));
    System.out.println("Noise, drift and retry checks passed");
    int n = 0;
    for (int sec = 3; sec <= 20; sec++)
      for (int step = 250; step <= 500; step += 50)
        for (int gear : new int[] {0, 1, 2, 4, 5, 20, 21, 99})
          for (int kind = 0; kind < 8; kind++) {
            Panel.open = sec * 1000;
            Gate g = new Gate();
            int mode = kind == 1 ? 1 : 2, wheel = kind == 2 ? 2 : 0;
            check(!run(g, 0, 1, 0, 4, 50, 0));
            g.gap();
            check(!run(g, 5050, mode, wheel, 4, 40, 0));
            check(!run(g, 7200000, mode, wheel, gear, 0, 0));
            for (int i = 1; i <= 25; i++)
              check(!run(g, 7200000 + i * 1000, mode, wheel, gear, 0, 0));
            check(!run(g, 7226000, mode, wheel, 0, 0, 0));
            long t = 7227000;
            if (kind == 3) g.reset();
            if (kind == 4) check(!run(g, t - 500, mode, wheel, 3, 1, 0));
            if (kind == 5) check(!run(g, t - 500, mode, wheel, 3, Double.NaN, 0));
            if (kind == 6) check(!run(g, t - 500, mode, wheel, 3, 0, Double.NaN));
            if (kind == 7) mode = 3;
            check(run(g, t, mode, wheel, 3, 0, 0) == (kind != 2));
            check(!run(g, t + step, mode, wheel, 3, 0, 0));
            // A subsequent change while still in P must wait the full interval.
            t += 2 * step;
            for (int i = 0; i < Panel.open; i += step) check(!run(g, t + i, 4, 0, 3, 0, 0));
            check(run(g, t + Panel.open, 4, 0, 3, 0, 0));
            check(!run(g, t + Panel.open + step, 4, 0, 3, 0, 0));
            n++;
          }
    System.out.println(n + " checks passed");
  }
}
