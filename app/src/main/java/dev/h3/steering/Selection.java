package dev.h3.steering;

import static dev.h3.steering.Main.*;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

public abstract class Selection extends AccessibilityService {
  static final String PK = "com.gwm.app.vehicle.center", HEADING = "Режим усилия на руле";
  private final Handler handler = new Handler(Looper.getMainLooper());

  static Intent menu() {
    return new Intent(
            Intent.ACTION_VIEW,
            Uri.parse("gwm://vehicle/menu?data_id=car.drive_setting.steering_wheel_assist_mode"))
        .setPackage(PK)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }

  public void onServiceConnected() {
    helper = this;
    record(this, "Служба автовыбора подключена");
  }

  public void onInterrupt() {
    cancel();
  }

  public void onDestroy() {
    if (helper == this) {
      helper = null;
      cancel();
    }
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }

  public void onAccessibilityEvent(AccessibilityEvent e) {
    Job j = request;
    if (j == null || !PK.equals(String.valueOf(e.getPackageName()))) return;
    if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
      if (j.window != -1 && j.window != e.getWindowId()) {
        finishJob(this, "Выбор отменён • сменилось окно GWM");
        return;
      }
      j.window = e.getWindowId();
    } else if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED && j.clicked == 0)
      finishJob(this, "Автовыбор остановлен • нажатие в GWM");
  }

  void launch(Job j) {
    startActivity(menu());
    handler.postDelayed(() -> select(j), Panel.first);
  }

  boolean screen(AccessibilityNodeInfo root, Job j) {
    return root != null
        && PK.equals(String.valueOf(root.getPackageName()))
        && (j.window == -1 || root.getWindowId() == j.window);
  }

  AccessibilityNodeInfo heading(AccessibilityNodeInfo root) {
    List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(HEADING);
    if (list.size() != 1) return null;
    AccessibilityNodeInfo h = list.get(0);
    return h.isVisibleToUser() && HEADING.equals(String.valueOf(h.getText())) ? h : null;
  }

  // Only accept a single unambiguous three-option group near the exact heading.
  AccessibilityNodeInfo button(AccessibilityNodeInfo h, int goal) {
    AccessibilityNodeInfo group = h.getParent();
    for (int d = 0; d < 3 && group != null; d++, group = group.getParent()) {
      AccessibilityNodeInfo[] options = new AccessibilityNodeInfo[3];
      for (int i = 0; i < 3; i++) {
        for (AccessibilityNodeInfo n :
            group.findAccessibilityNodeInfosByText(new String[] {"Комфорт", "Спорт", "гкий"}[i])) {
          String label = String.valueOf(n.getText()).trim().replace('ё', 'е');
          if (!n.isVisibleToUser()
              || !(label.equalsIgnoreCase(titles[i].replace('ё', 'е'))
                  || i == 0 && label.equalsIgnoreCase("Комфортный")
                  || i == 1 && label.equalsIgnoreCase("Спортивный"))) continue;
          if (options[i] != null) return null;
          options[i] = n;
        }
      }
      if (options[0] == null || options[1] == null || options[2] == null) continue;
      AccessibilityNodeInfo n = options[goal];
      if (n.isSelected() || n.isChecked()) return null;
      if (!n.isClickable()) n = n.getParent();
      if (n == null
          || !n.isVisibleToUser()
          || !n.isEnabled()
          || !n.isClickable()
          || n.isSelected()
          || n.isChecked()) return null;
      for (int i = 0; i < 3; i++) if (i != goal && n.equals(options[i].getParent())) return null;
      return n;
    }
    return null;
  }

  boolean ready(Job j) {
    if (!j.matches(this)) {
      finishJob(this, "Выбор отменён • изменились условия");
      return false;
    }
    long t = now();
    switch (Timing.check(j.start, sample.time, t)) {
      case STOP:
        finishJob(this, "Пропуск • " + (t - sample.time > 1250 ? "потеря данных GWM" : j.reason));
        return false;
      case WAIT:
        j.reason = "нет свежего ответа GWM";
        if (!j.waited) {
          j.waited = true;
          record(this, "Жду свежий ответ GWM • возраст " + (t - sample.time) + " мс");
        }
        handler.postDelayed(() -> select(j), Math.min(100, Panel.scan));
        return false;
      default:
        return true;
    }
  }

  void select(Job j) {
    if (request != j || helper != this || j.clicked != 0) return;
    if (!ready(j)) return;
    try {

      AccessibilityNodeInfo root = getRootInActiveWindow();
      AccessibilityNodeInfo h = screen(root, j) ? heading(root) : null;
      AccessibilityNodeInfo n = h == null ? null : button(h, j.want);
      if (n == null) {
        j.reason =
            !screen(root, j)
                ? "нет окна GWM"
                : h == null
                    ? "не найден заголовок раздела руля"
                    : "не удалось однозначно выбрать кнопку";
        handler.postDelayed(() -> select(j), Panel.scan);
        return;
      }
      if (!screen(n, j) || n.getWindowId() != root.getWindowId()) {
        finishJob(this, "Выбор отменён • окно кнопки не совпало");
        return;
      }
      if (!ready(j)) return;
      j.window = root.getWindowId();
      j.clicked = now();
      if (!n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
        finishJob(this, "GWM отклонил выбор");
        return;
      }
      state = "Жду подтверждения GWM";
      record(this, "Кнопка нажата • " + (j.clicked - j.start) + " мс после запроса меню");
      handler.postDelayed(
          () -> {
            if (request == j) finishJob(this, "Нет подтверждения GWM");
          },
          2500);
    } catch (RuntimeException e) {
      finishJob(this, "Ошибка меню GWM");
    }
  }

  void back(Job j) {
    try {
      AccessibilityNodeInfo root = getRootInActiveWindow();
      if (j.valid(this) && screen(root, j) && heading(root) != null && now() - j.clicked < 2300)
        performGlobalAction(GLOBAL_ACTION_BACK);
    } catch (RuntimeException ignored) {
      record(this, "Закройте меню вручную");
    }
  }
}
