package dev.h3.steering;

import java.util.*;
import static dev.h3.steering.Test.check;

class MenuTest extends Menu<MenuTest.Node> {
  static class Node {
    String value;
    boolean shown = true, active = true, click = true;
    Node parent;
    List<Node> children = new ArrayList<>();
    Node(Node p, String s) {
      parent = p;
      value = s;
      if (p != null) p.children.add(this);
    }
  }
  List<Node> find(Node root, String text) {
    List<Node> found = new ArrayList<>();
    if (root.value.contains(text)) found.add(root);
    for (Node child : root.children) found.addAll(find(child, text));
    return found;
  }
  Node parent(Node n) { return n.parent; }
  String text(Node n) { return n.value; }
  boolean visible(Node n) { return n.shown; }
  boolean available(Node n) { return n.active; }
  boolean clickable(Node n) { return n.click; }

  void run() {
    Node root = new Node(null, ""), h = new Node(root, HEADING);
    Node a = new Node(root, "Комфортный"), b = new Node(root, "Спортивный");
    check(heading(root) == h && button(h, 0) == null);
    Node parent = new Node(root, ""), c = new Node(parent, "Легкий");
    check(button(h, 0) == a && button(h, 1) == b && button(h, 2) == c);
    c.click = false;
    check(button(h, 2) == parent);
    parent.active = false;
    check(button(h, 2) == null);
    b.shown = false;
    check(button(h, 0) == null);
    b.shown = true;
    a.click = false;
    check(button(h, 0) == null);
    a.click = true;
    new Node(root, "Лёгкий");
    check(button(h, 0) == null);
    h.value += " другой";
    check(heading(root) == null);
    new Node(root, HEADING);
    check(heading(root) == null);
    System.out.println("Menu fixtures passed");
  }
}
