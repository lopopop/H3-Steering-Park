package dev.h3.steering;

import java.util.List;

// Android and the test tree use exactly the same group and target checks.
abstract class Menu<N> {
  static final String HEADING = "Режим усилия на руле";
  static final String[] titles = {"Комфорт", "Спорт", "Лёгкий"};
  abstract List<N> find(N root, String text);
  abstract String text(N n);
  abstract N parent(N n);
  abstract boolean visible(N n);
  abstract boolean clickable(N n);
  abstract boolean available(N n);

  N heading(N root) {
    List<N> list = find(root, HEADING);
    if (list.size() != 1) return null;
    N h = list.get(0);
    return visible(h) && HEADING.equals(text(h)) ? h : null;
  }

  N button(N h, int goal) {
    N group = parent(h);
    for (int d = 0; d < 3 && group != null; d++, group = parent(group)) {
      java.util.ArrayList<N> choices = new java.util.ArrayList<>();
      for (int i = 0; i < 3; i++) {
        N option = null;
        for (N n : find(group, new String[] {"Комфорт", "Спорт", "гкий"}[i])) {
          String label = text(n).trim().replace('ё', 'е');
          if (!visible(n) || !(label.equalsIgnoreCase(titles[i].replace('ё', 'е'))
              || i == 0 && label.equalsIgnoreCase("Комфортный")
              || i == 1 && label.equalsIgnoreCase("Спортивный"))) continue;
          if (option != null) return null;
          option = n;
        }
        if (option != null) choices.add(option);
      }
      if (choices.size() != 3) continue;
      N label = choices.get(goal);
      if (!available(label)) return null;
      N n = clickable(label) ? label : parent(label);
      if (n == null || n.equals(group) || !visible(n) || !available(n) || !clickable(n))
        return null;
      for (N other : choices)
        if (!other.equals(label) && (n.equals(other) || n.equals(parent(other)))) return null;
      return n;
    }
    return null;
  }
}
