"""Find a UI element by its text in a uiautomator dump and print the tap point.

Usage: python3 tap_target.py /tmp/ui.xml "إغلاق"
Prints "x y" on stdout, or an empty line when the element is not found.
"""
import re
import sys


def main() -> None:
    if len(sys.argv) < 3:
        print("")
        return
    path, label = sys.argv[1], sys.argv[2]
    try:
        text = open(path, encoding="utf-8").read()
    except Exception:
        print("")
        return
    pattern = r'<node[^>]*text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(label)
    match = re.search(pattern, text)
    if not match:
        print("")
        return
    x1, y1, x2, y2 = (int(v) for v in match.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)


if __name__ == "__main__":
    main()
