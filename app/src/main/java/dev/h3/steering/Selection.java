package dev.h3.steering;

import static dev.h3.steering.Main.*;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

public abstract class Selection extends AccessibilityService {
  static final String PK = "com.gwm.app.vehicle.center";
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
    if (request != null) finishJob(this, "Служба прервана");
  }

  public void onDestroy() {
    if (helper == this) {
      helper = null;
      if (request != null) finishJob(this, "Служба отключена");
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
    } else if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
      if (j.clicked == 0) finishJob(this, "Автовыбор остановлен • нажатие в GWM");
      else if (now() - j.clicked > 200) j.leaveOpen = true;
    }
  }

  // Accept one focused application window. Ignore ordinary system bars.
  boolean clearWindow(int id) {
    boolean found = false;
    int layer = Integer.MIN_VALUE;
    List<AccessibilityWindowInfo> windows = getWindows();
    for (AccessibilityWindowInfo w : windows) {
      if (w.getId() == id && w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION
          && w.isFocused() && w.isActive()) {
        found = true;
        layer = w.getLayer();
      }
    }
    if (!found) return false;
    android.graphics.Rect area = new android.graphics.Rect();
    for (AccessibilityWindowInfo w : windows) if (w.getId() == id) w.getBoundsInScreen(area);
    for (AccessibilityWindowInfo w : windows) {
      if (w.getId() == id || w.getLayer() <= layer) continue;
      android.graphics.Rect top = new android.graphics.Rect();
      w.getBoundsInScreen(top);
      if (android.graphics.Rect.intersects(area, top)) return false;
    }
    return true;
  }

  boolean stableActive() {
    String services = android.provider.Settings.Secure.getString(getContentResolver(),
        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    return services != null && services.contains("dev.h3.steering.park/");
  }

  boolean available() {
    if (stableActive()) return false;
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || !clearWindow(root.getWindowId())) return false;
    String pkg = String.valueOf(root.getPackageName());
    if (PK.equals(pkg)) return parser.heading(root) == null;
    if (getPackageName().equals(pkg)) return true;
    Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    ComponentName component = home.resolveActivity(getPackageManager());
    return component != null && pkg.equals(component.getPackageName());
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

  private final Menu<AccessibilityNodeInfo> parser = new Menu<AccessibilityNodeInfo>() {
    List<AccessibilityNodeInfo> find(AccessibilityNodeInfo root, String text) {
      return root.findAccessibilityNodeInfosByText(text);
    }
    String text(AccessibilityNodeInfo n) { return String.valueOf(n.getText()); }
    AccessibilityNodeInfo parent(AccessibilityNodeInfo n) { return n.getParent(); }
    boolean visible(AccessibilityNodeInfo n) {
      return n.isVisibleToUser() && PK.equals(String.valueOf(n.getPackageName()));
    }
    boolean clickable(AccessibilityNodeInfo n) { return n.isClickable(); }
    boolean available(AccessibilityNodeInfo n) {
      return n.isEnabled() && !n.isSelected() && !n.isChecked();
    }
  };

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
      AccessibilityNodeInfo h = screen(root, j) ? parser.heading(root) : null;
      AccessibilityNodeInfo n = h == null ? null : parser.button(h, j.want);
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
      AccessibilityNodeInfo current = getRootInActiveWindow();
      if (!screen(current, j) || current.getWindowId() != root.getWindowId()
          || !clearWindow(root.getWindowId()) || stableActive() || !n.refresh()
          || !n.isVisibleToUser() || !n.isEnabled() || !n.isClickable()
          || n.isChecked() || n.isSelected()) {
        finishJob(this, "Выбор отменён • окно перекрыто или кнопка изменилась");
        return;
      }
      AccessibilityNodeInfo title = parser.heading(current);
      if (title == null || !n.equals(parser.button(title, j.want))) {
        finishJob(this, "Выбор отменён • меню изменилось");
        return;
      }
      String id = n.getViewIdResourceName();
      buttonId = id == null ? "GWM не передал ID" : id;
      if (!ready(j)) return;
      clicks++;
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
      if (j.valid(this) && screen(root, j) && clearWindow(root.getWindowId()) && parser.heading(root) != null && now() - j.clicked < 2300)
        performGlobalAction(GLOBAL_ACTION_BACK);
    } catch (RuntimeException ignored) {
      record(this, "Закройте меню вручную");
    }
  }
}
