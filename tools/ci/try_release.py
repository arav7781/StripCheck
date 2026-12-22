"""Installs the release APK on a running emulator and uses it as a new user would.

Usage: try_release.py type|scan <folder with the apk> <out> [--feed]

The other device tests run on the debug build. This one tries the very file that people download, after R8 has shrunk it.
When the app is at fault it leaves <out>/app-failed.txt. GitHub's emulators sometimes die by themselves; then there is no such file.
"""
import pathlib, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP = "com.stripcheck.app"
part, dist, out = sys.argv[1], pathlib.Path(sys.argv[2]), pathlib.Path(sys.argv[3])
out.mkdir(exist_ok=True)
photos = pathlib.Path(__file__).parent / "photos"


class AppFailed(Exception):
    pass


def adb(*args, wait=60):
    done = subprocess.run(["adb", *args], capture_output=True, timeout=wait)
    if done.returncode and (b"no devices" in done.stderr or b"offline" in done.stderr or b"not found" in done.stderr and b"device" in done.stderr):
        raise ConnectionError(done.stderr.decode())
    return done.stdout


def nodes():
    """Everything on the screen: its text or description, and the middle of it."""
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    try:
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
    except ET.ParseError:
        return []
    found = []
    for node in tree.iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        for words in (node.get("text"), node.get("content-desc")):
            if words:
                found.append((words, (x1 + x2) // 2, (y1 + y2) // 2))
    return found


def see(*choices, seconds=40):
    """Waits until one of the given words is on the screen and returns where. A whole match goes before a part of a sentence."""
    end = time.time() + seconds
    while True:
        now = nodes()
        for words in choices:
            for fits in (str.__eq__, str.__contains__):
                for text, x, y in now:
                    if fits(text.lower(), words.lower()):
                        return x, y
        for text, x, y in now:
            if text == "Wait" and any("isn't responding" in n[0] for n in now):
                adb("shell", "input", "tap", str(x), str(y))
        if APP in adb("logcat", "-d", "-b", "crash").decode(errors="replace"):
            raise AppFailed("the app crashed")
        if time.time() > end:
            shot("missing")
            raise AppFailed(f"{choices} did not appear. On the screen: {[n[0] for n in now]}")
        time.sleep(1)


def tap(words):
    x, y = see(words)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def write(batch):
    """Puts a batch in the search field of the home screen."""
    if any(text == "Clear search" for text, _, _ in nodes()):
        tap("Clear search")
    tap("Or type the batch number")
    adb("shell", "input", "text", batch)


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(1.5)


def shot(name):
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def start():
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    apk = next(dist.glob("*.apk"))
    print(apk.name, adb("install", str(apk), wait=300).decode().strip())
    for permission in ("POST_NOTIFICATIONS", "CAMERA"):
        adb("shell", "pm", "grant", APP, f"android.permission.{permission}")
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity", wait=120)
    see("Check your medicine strip", seconds=90); shot("1-welcome"); tap("Continue")
    see("does not mean safe"); shot("2-limits"); tap("Continue")
    see("Get warned in time"); see("Groq key"); shot("3-ready"); tap("Start")
    see("Is your strip on a failed list?"); shot("4-home")


def type_batches():
    # In the table inside the APK
    write("56002197"); see("ASPIRIN"); shot("5-search"); tap("ASPIRIN")
    see("This batch failed a quality test"); shot("6-failed")
    adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    see("until a doctor or pharmacist"); shot("7-failed-more"); back()
    # On no list. It must never look cleared.
    write("XYZ12345"); adb("shell", "input", "keyevent", "ENTER")
    see("Not on any list we searched"); shot("8-not-listed"); back()
    tap("Family"); see("Family cabinet"); shot("9-family")
    tap("Ask"); see("Ask about a batch"); shot("9-ask"); back()  # the chat covers the tabs
    tap("Alerts"); see("Load new alert"); shot("9-alerts")
    if "--feed" in sys.argv:
        tap("Load new alert"); see("Added:", "already have every published list", seconds=90); shot("10-loaded")
        # Only on the list of November 2026, which is not inside the APK
        tap("Home"); write("T26E247A"); see("Letrozole"); shot("11-november")


def scan():
    """Reads a picture of a test card with ML Kit: once with print only, once with its code."""
    for picture in ("card_print", "card_code"):
        adb("push", str(photos / f"{picture}.png"), f"/sdcard/Pictures/{picture}.png")
        adb("shell", "content", "call", "--uri", "content://media/external/file", "--method", "scan_volume", "--arg", "external_primary")
        time.sleep(3)
        tap("Scan the strip"); see("Gallery"); shot(f"5-{picture}-camera"); tap("Gallery")
        time.sleep(3); shot(f"6-{picture}-picker"); tap("Photo taken")
        see("Does this match your strip?", seconds=90); see("56002197"); shot(f"7-{picture}-read")
        tap("Yes, check this batch"); see("This batch failed a quality test"); shot(f"8-{picture}-result")
        for _ in range(3):
            if any("Is your strip on a failed list?" in text for text, _, _ in nodes()):
                break
            back()


try:
    start()
    type_batches() if part == "type" else scan()
    print(f"OK: the release APK works on this emulator ({part})")
except AppFailed as problem:
    text = f"FAILED: {problem}\n" + adb("logcat", "-d", "-b", "crash").decode(errors="replace")[:4000]
    (out / "app-failed.txt").write_text(text)
    log = adb("logcat", "-d").decode(errors="replace").splitlines()
    (out / "logcat.txt").write_text("\n".join(line for line in log if "StripCheck" in line or "AndroidRuntime" in line or APP in line))
    sys.exit(text)
