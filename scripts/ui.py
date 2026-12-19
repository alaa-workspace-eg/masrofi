#!/usr/bin/env python3
"""Tiny uiautomator helper: find a node by text/id and tap it, or report the screen.

Commands:
  box <id-suffix>   print "x1 y1 x2 y2 screenW screenH" for a view id
  bounds <id-suffix> print "top bottom screenheight" for a view id
  tap <needle>      scroll the control into view if needed, tap it, report whether the screen changed
  long <needle>     same, with a long press
  has <needle>      exit 0 if present
  wait <needle> <s> exit 0 once it appears within s seconds
  count <needle>    print how many nodes match (by id suffix or exact text)
  text              print all visible text
  list              print every node with text/id
"""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

ADB = ["adb", "shell"]


def run(cmd, **kw):
    try:
        return subprocess.run(cmd, timeout=25, **kw)
    except subprocess.TimeoutExpired:
        print("timeout: " + " ".join(cmd))
        class R:
            stdout = b""
            returncode = 1
        return R()


ANR_MARKS = ("isn't responding", "isn\u2019t responding", "Not responding", "لا يستجيب", "لا تستجيب")


_focus_checked = [0.0]


def ensure_focus():
    """Give the app the input focus back when something else has stolen it.

    On this emulator the stock launcher ANRs and keeps the input focus while our app is still the
    visible window, so every tap is delivered to a dead process and nothing moves. Checked at most
    every few seconds, and only acted on when the focused window is not ours.
    """
    now = time.time()
    if now - _focus_checked[0] < 6:
        return
    _focus_checked[0] = now
    out = run(["adb", "shell", "dumpsys", "window"], capture_output=True)
    txt = out.stdout.decode("utf-8", "replace")
    m = re.search(r"mCurrentFocus=Window\{[^}]*? ([\w.]+)/", txt)
    pkg = m.group(1) if m else ""
    if not pkg or pkg == "eg.alaa.masareefy":
        return
    # Bring our task forward instead of force-stopping the launcher: a force-stop makes the
    # system restart the launcher in the foreground, so the app ends up behind it and every
    # later tap lands on the launcher. That is how a run once lost all navigation at the plan
    # screen and spent the rest of its budget typing into the launcher's search box.
    run(ADB + ["am", "start", "-n", "eg.alaa.masareefy/.MainActivity"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(2.5)


_dump_seq = [0]


def _raw_dump():
    """Dump to a fresh path every time.

    A dump that fails leaves the previous file in place, and reading that file back looks like a
    perfectly good hierarchy: every tap then lands on the coordinates of a screen that is gone.
    A unique path per attempt makes a failed dump return nothing instead of a stale screen.
    """
    for attempt in range(6):
        _dump_seq[0] += 1
        path = "/sdcard/ui_%d_%d.xml" % (os.getpid(), _dump_seq[0])
        run(ADB + ["rm", "-f", path], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        run(ADB + ["uiautomator", "dump", path],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        out = run(["adb", "exec-out", "cat", path], capture_output=True)
        txt = out.stdout.decode("utf-8", "replace")
        run(ADB + ["rm", "-f", path], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if "<hierarchy" in txt and "</hierarchy>" in txt:
            return txt
        time.sleep(1.5 + attempt * 0.5)
    return ""


def _clear_anr(txt):
    """A slow emulator throws its own launcher's ANR dialog over the app and eats every tap."""
    ns = nodes(txt)
    blob = " ".join((n["text"] or "") + " " + (n["desc"] or "") for n in ns)
    if not any(m in blob for m in ANR_MARKS):
        return False
    for want in ("Wait", "انتظار", "Close app", "إغلاق التطبيق"):
        b = find(ns, want)
        if b is not None:
            run(ADB + ["input", "tap", str(b["cx"]), str(b["cy"])])
            time.sleep(2)
            return True
    return False


def dump():
    """uiautomator dump fails now and then (animating window, dialog opening), so retry hard.

    The stock launcher on this image takes the window while our app is still on top, and every
    read then describes the launcher instead of the app. Check that before reading, so a plain
    `has` also puts the app back in front.
    """
    ensure_focus()
    txt = _raw_dump()
    for _ in range(3):
        if not txt or not _clear_anr(txt):
            break
        txt = _raw_dump()
    return txt


def nodes(txt):
    out = []
    try:
        root = ET.fromstring(txt)
    except Exception:
        return out
    for n in root.iter("node"):
        b = n.get("bounds", "")
        m = re.findall(r"-?\d+", b)
        if len(m) != 4:
            continue
        x1, y1, x2, y2 = [int(v) for v in m]
        out.append({
            "text": n.get("text", "") or "",
            "desc": n.get("content-desc", "") or "",
            "id": n.get("resource-id", "") or "",
            "cls": n.get("class", "") or "",
            "clickable": n.get("clickable") == "true",
            "checked": n.get("checked", "") or "",
            "focused": n.get("focused", "") or "",
            "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2,
            "x1": x1, "y1": y1, "x2": x2, "y2": y2,
        })
    return out


def _visible(ns):
    """Nodes that actually occupy space.

    A screen can carry a second, hidden copy of a bar or a row (the same id inflated inside a
    collapsed container). It reports bounds [0,0][0,0], sorts first in the tree, and tapping it
    does nothing at all: that is what made every tap on المعاملات land nowhere while the screen
    was plainly showing it.
    """
    live = [n for n in ns if (n["x2"] - n["x1"]) > 0 and (n["y2"] - n["y1"]) > 0]
    return live if live else ns


def _match(ns, needle):
    byid_exact = [n for n in ns if n["id"].endswith(":id/" + needle) or n["id"] == needle]
    if byid_exact:
        return byid_exact[0]
    exact = [n for n in ns if n["text"] == needle or n["desc"] == needle]
    if exact:
        return exact[0]
    part = [n for n in ns if needle in n["text"] or needle in n["desc"]]
    if part:
        return part[0]
    byid = [n for n in ns if needle in n["id"]]
    if byid:
        return byid[0]
    return None


def find(ns, needle):
    """Prefer a node that is really on screen, but never lose one the dump has no geometry for.

    Some views on this image (the bottom bar among them) come back with bounds [0,0][0,0] even
    while they are drawn and readable. Filtering those out without a fallback made the harness
    call a home screen that was plainly there "missing".
    """
    needle = needle.strip()
    return _match(_visible(ns), needle) or _match(ns, needle)


def count(ns, needle):
    needle = needle.strip()
    ns = _visible(ns)
    hits = [n for n in ns if n["id"].endswith(":id/" + needle)
            or n["text"] == needle or n["desc"] == needle]
    return len(hits)


def screen_size():
    out = run(["adb", "shell", "wm", "size"], capture_output=True)
    m = re.search(r"(\d+)x(\d+)", out.stdout.decode("utf-8", "replace"))
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 1920)


def scroll_down(size, frac=0.62):
    run(ADB + ["input", "swipe", str(size[0] // 2), str(int(size[1] * 0.72)),
               str(size[0] // 2), str(int(size[1] * (0.72 - frac))), "300"])


def scroll_up(size, frac=0.5):
    run(ADB + ["input", "swipe", str(size[0] // 2), str(int(size[1] * 0.30)),
               str(size[0] // 2), str(int(size[1] * (0.30 + frac))), "250"])


def find_visible(needle, tries=3):
    """Find a node, scrolling to the top of the list first and then down until it appears."""
    txt = dump()
    ns = nodes(txt)
    n = find(ns, needle)
    if n is not None:
        return n, [x["text"] for x in ns if x["text"]]
    size = screen_size()
    # header controls sit above the list, so try the top before scrolling down
    for _ in range(3):
        scroll_up(size)
        time.sleep(0.5)
    txt = dump()
    ns = nodes(txt)
    n = find(ns, needle)
    if n is not None:
        return n, [x["text"] for x in ns if x["text"]]
    attempt = 0
    while n is None and attempt < tries:
        scroll_down(size)
        time.sleep(1)
        txt = dump()
        ns = nodes(txt)
        n = find(ns, needle)
        attempt += 1
    return n, [x["text"] for x in ns if x["text"]]


def main():
    if len(sys.argv) < 2:
        print("unknown command")
        return 1
    cmd = sys.argv[1]

    if cmd == "wait":
        needle = sys.argv[2]
        limit = float(sys.argv[3]) if len(sys.argv) > 3 else 10
        deadline = time.time() + limit
        while time.time() < deadline:
            if find(nodes(dump()), needle):
                print("yes")
                return 0
            time.sleep(1)
        print("no")
        return 1

    txt = dump()
    ns = nodes(txt)

    if cmd == "list":
        for n in ns:
            if n["text"] or n["id"]:
                print("%-40s %-34s %s" % (n["text"][:40], n["id"].split("/")[-1], (n["cx"], n["cy"])))
        return 0
    if cmd == "text":
        print(" | ".join(n["text"] for n in ns if n["text"]))
        return 0
    if cmd == "clickables":
        # Everything the screen itself says can be pressed, as id|text. This is what the walk
        # presses: no guessing from ids or from how a control happens to be built.
        for n in ns:
            if not n.get("clickable"):
                continue
            short = n["id"].split("/")[-1] if n["id"] else ""
            label = n["text"] or n["desc"]
            cls = (n["cls"] or "").split(".")[-1]
            if short or label:
                print("%s|%s|%s|%s|%d" % (short, label.replace("|", " "), cls, n["checked"], n["cy"]))
        return 0
    if cmd == "ids":
        # One resource id per line, short form: what is actually on this screen, for the walk.
        for n in ns:
            if n["id"]:
                print(n["id"].split("/")[-1])
        return 0
    if cmd == "dialog":
        # Is the top window a dialog, and does it actually contain anything? A dialog panel is
        # inset from the screen; what is inside it is what he would see. An empty one is the
        # failure this exists to catch.
        root = ET.fromstring(txt) if txt else None
        panel = root.find("node") if root is not None else None
        if panel is None:
            print("screen|0|0|")
            return 0
        b = re.findall(r"-?\d+", panel.get("bounds", ""))
        w, h = screen_size()
        inset = len(b) == 4 and (int(b[0]) > 0 or int(b[1]) > 0
                                 or int(b[2]) < w or int(b[3]) < h)
        texts = [n["text"].strip() for n in ns if n["text"].strip()]
        clicks = [n for n in ns if n["clickable"]]
        print("%s|%d|%d|%s" % ("dialog" if inset else "screen", len(texts), len(clicks),
                               " / ".join(texts[:6])))
        return 0
    if cmd == "state":
        # What a toggle says about itself: a switch is judged by its own state, not by whether the
        # words on the screen changed around it. A row that carries a switch has no state of its
        # own, so fall back to the switch drawn inside it.
        needle = sys.argv[2]
        n = find(ns, needle)
        if n is None:
            print("")
            return 0
        if n.get("checked"):
            print(n["checked"])
            return 0
        for kid in ns:
            cls = kid.get("cls") or ""
            if not any(w in cls for w in ("Switch", "CheckBox", "ToggleButton", "RadioButton")):
                continue
            if kid["x1"] >= n["x1"] and kid["x2"] <= n["x2"] \
                    and kid["y1"] >= n["y1"] and kid["y2"] <= n["y2"]:
                print(kid.get("checked", ""))
                return 0
        print("")
        return 0
    if cmd == "has":
        needle = sys.argv[2]
        n = find(ns, needle)
        if n is None:
            # Last resort: the text is plainly on the screen, so report it as there rather than
            # calling a screen missing because a node's geometry made it look hidden.
            n = any(needle in (x["text"] or "") or needle in (x["desc"] or "") for x in ns) or None
        print("yes" if n else "no")
        return 0 if n else 1
    if cmd == "count":
        if not txt:
            print(-1)
            return 4
        print(count(ns, sys.argv[2]))
        return 0
    if cmd == "find":
        needle = sys.argv[2]
        if find(ns, needle) is not None:
            print("yes")
            return 0
        n, _ = find_visible(needle)
        print("yes" if n is not None else "no")
        return 0 if n is not None else 1
    if cmd == "tapamount":
        # The transaction rows in this app are containers with no text of their own, so nothing in
        # "clickables" ever named one and the row was never pressed. The amount inside the row is
        # plain text, and pressing it lands on the row. First one that is a signed figure.
        marks = ("\u2212", "-", "+")
        for n in ns:
            t = (n["text"] or "").strip()
            if not t or t[0] not in marks:
                continue
            if "\u062c.\u0645" not in t:
                continue
            print("tapamount at %d,%d %s" % (n["cx"], n["cy"], t))
            run(ADB + ["input", "tap", str(n["cx"]), str(n["cy"])])
            time.sleep(1.0)
            return 0
        print("no amount to tap")
        return 2
    if cmd == "tapfield":
        idx = int(sys.argv[2]) if len(sys.argv) > 2 else 0
        fields = [n for n in ns if "EditText" in n["cls"]]
        if idx >= len(fields):
            print("no field at %d (only %d)" % (idx, len(fields)))
            return 2
        n = fields[idx]
        print("tapfield %d at %d,%d" % (idx, n["cx"], n["cy"]))
        run(ADB + ["input", "tap", str(n["cx"]), str(n["cy"])])
        time.sleep(0.8)
        return 0
    if cmd == "box":
        suffix = sys.argv[2]
        match = [n for n in ns if n["id"].endswith("/" + suffix) or n["id"].endswith(":" + suffix)]
        if not match:
            print("no view id ending " + suffix)
            return 2
        n = match[0]
        sw, sh = screen_size()
        print("%d %d %d %d %d %d" % (n["x1"], n["y1"], n["x2"], n["y2"], sw, sh))
        return 0
    if cmd == "bounds":
        suffix = sys.argv[2]
        match = [n for n in ns if n["id"].endswith("/" + suffix) or n["id"].endswith(":" + suffix)]
        if not match:
            print("no view id ending " + suffix)
            return 2
        n = match[0]
        print("%d %d %d" % (n["y1"], n["y2"], screen_size()[1]))
        return 0
    if cmd == "tapid":
        suffix = sys.argv[2]
        match = [n for n in ns if n["id"].endswith("/" + suffix) or n["id"].endswith(":" + suffix)]
        tries = 0
        while match and (match[0]["x2"] - match[0]["x1"]) <= 0 and tries < 3:
            # A view laid out a moment ago can report an empty rectangle: wait and read again
            # before tapping at 0,0, which is what made every bar tap do nothing.
            time.sleep(1)
            ns = nodes(dump())
            match = [n for n in ns if n["id"].endswith("/" + suffix) or n["id"].endswith(":" + suffix)]
            tries += 1
        if not match:
            print("no view id ending " + suffix)
            return 2
        n = match[0]
        if (n["x2"] - n["x1"]) <= 0:
            print("view id ending %s has no size; not tapping" % suffix)
            return 4
        ensure_focus()
        print("tapid %s at %d,%d" % (suffix, n["cx"], n["cy"]))
        run(ADB + ["input", "tap", str(n["cx"]), str(n["cy"])])
        time.sleep(0.8)
        return 0
    if cmd in ("tap", "long"):
        needle = sys.argv[2]
        before = [n["text"] for n in ns if n["text"]]
        n = find(ns, needle)
        scrolled = False
        if not n:
            n, before = find_visible(needle)
            scrolled = True
        if not n:
            time.sleep(2)
            n, before = find_visible(needle)
            scrolled = True
        if not n:
            print("not found: " + needle)
            return 2
        ensure_focus()
        print("%s %s at %d,%d%s" % ("long" if cmd == "long" else "tap", needle,
                                    n["cx"], n["cy"], " (after scroll)" if scrolled else ""))
        if cmd == "long":
            run(ADB + ["input", "swipe", str(n["cx"]), str(n["cy"]),
                       str(n["cx"]), str(n["cy"]), "900"])
        else:
            run(ADB + ["input", "tap", str(n["cx"]), str(n["cy"])])
        time.sleep(1.2)
        after = [x["text"] for x in nodes(dump()) if x["text"]]
        if after == before:
            print("WARN no-visible-change after tap on " + needle)
            return 3
        return 0
    print("unknown command")
    return 1


if __name__ == "__main__":
    sys.exit(main())
