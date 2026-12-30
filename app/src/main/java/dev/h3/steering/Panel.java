package dev.h3.steering;

final class Panel {
  static volatile int open = 6000,
      drive = 5000,
      idle = 1000,
      fast = 500,
      first = 650,
      scan = 350,
      refresh = 600,
      retry = 30000,
      startup = 20000;
  static final int[][] limits = {
    {3, 20, 1, 6},
    {650, 3000, 50, 650},
    {200, 800, 50, 350},
    {2, 10, 1, 5},
    {500, 1000, 100, 1000},
    {250, 500, 50, 500},
    {300, 2000, 100, 600},
    {10, 60, 5, 30},
    {10, 60, 5, 20}
  };
  static final String[] names = {
    "Смена режима уже в P",
    "До поиска кнопки",
    "Повтор поиска",
    "В движении",
    "На стоянке",
    "При переключении",
    "Обновление экрана",
    "После потери связи",
    "После запуска или сна"
  };

  static int bound(int i, int v) {
    return Math.max(limits[i][0], Math.min(limits[i][1], v));
  }

  static void set(int i, int n) {
    int v = bound(i, n);
    switch (i) {
      case 0:
        open = v * 1000;
        break;
      case 1:
        first = v;
        break;
      case 2:
        scan = v;
        break;
      case 3:
        drive = v * 1000;
        break;
      case 4:
        idle = v;
        break;
      case 5:
        fast = v;
        break;
      case 6:
        refresh = v;
        break;
      case 7:
        retry = v * 1000;
        break;
      case 8:
        startup = v * 1000;
        break;
    }
  }
}
