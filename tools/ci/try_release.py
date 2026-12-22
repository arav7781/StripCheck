"""Installs the release APK on a running emulator and uses it as a new user would. Usage: try_release.py <folder with the apk> <out>

The other device tests run on the debug build. This one tries the very file that people download, after R8 has shrunk it.
"""
import pathlib, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP = "com.stripcheck.app"
dist, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
out.mkdir(exist_ok=True)
photos = pathlib.Path(__file__).parent / "photos"


def adb(*args, wait=60):
    return subprocess.run(["adb", *args], capture_output=True, timeout=wait).stdout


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
        if any("isn't responding" in n[0] for n in now):
            for text, x, y in now:
                if text == "Wait":
                    adb("shell", "input", "tap", str(x), str(y))
        if time.time() > end:
            shot("missing")
            raise SystemExit(f"FAILED: {choices} did not appear. On the screen: {[n[0] for n in now]}")
        time.sleep(1)


def tap(words):
    x, y = see(words)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def shot(name):
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
apk = next(dist.glob("*.apk"))
print(apk.name, subprocess.run(["adb", "install", str(apk)], capture_output=True, text=True, timeout=300, check=True).stdout.strip())
adb("shell", "pm", "grant", APP, "android.permission.POST_NOTIFICATIONS")
adb("logcat", "-c")
crash = ""
try:
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity", wait=120)
    see("Check your medicine strip", seconds=90); shot("1-welcome"); tap("Continue")
    see("does not mean safe"); shot("2-limits"); tap("Continue")
    see("Get warned in time"); see("Groq key"); shot("3-ready"); tap("Start")
    see("Is your strip on a failed list?"); shot("4-home")

    # A batch that is in the table inside the APK
    tap("Or type the batch number"); adb("shell", "input", "text", "56002197")
    see("ASPIRIN"); shot("5-search"); tap("ASPIRIN")
    see("This batch failed a quality test"); shot("6-failed")
    adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    see("until a doctor or pharmacist"); shot("7-failed-more")
    adb("shell", "input", "keyevent", "BACK"); time.sleep(1.5)

    # A batch that nobody listed must never look cleared
    tap("Clear search"); tap("Or type the batch number"); adb("shell", "input", "text", "XYZ12345")
    adb("shell", "input", "keyevent", "ENTER")
    see("Not on any list we searched"); shot("8-not-listed")
    adb("shell", "input", "keyevent", "BACK"); time.sleep(1.5)

    for tab, words in (("Family", "Family cabinet"), ("Ask", "Batch Buddy"), ("Alerts", "Load new alert")):
        tap(tab); see(words); shot(f"9-{tab.lower()}")
    # Reads a picture of a test card with ML Kit: once with its code, once with print only
    adb("shell", "pm", "grant", APP, "android.permission.CAMERA")
    for picture in ("card_print", "card_code"):
        adb("push", str(photos / f"{picture}.png"), f"/sdcard/Pictures/{picture}.png")
        adb("shell", "content", "call", "--uri", "content://media/external/file", "--method", "scan_volume", "--arg", "external_primary"); time.sleep(3)
        tap("Home"); tap("Scan"); see("Gallery"); shot(f"10-{picture}-camera"); tap("Gallery"); time.sleep(3)
        shot(f"10-{picture}-picker"); tap("Photo taken")
        see("Does this match your strip?", seconds=90); see("56002197"); shot(f"10-{picture}-read")
        tap("Yes, check this batch"); see("This batch failed a quality test"); shot(f"10-{picture}-result")
        adb("shell", "input", "keyevent", "BACK"); time.sleep(1.5)

    if "--feed" in sys.argv:
        tap("Alerts")
        tap("Load new alert"); see("Added:", "already have every published list", seconds=90); shot("11-loaded")
        tap("Home"); tap("Clear search"); tap("Or type the batch number"); adb("shell", "input", "text", "T26E247A")
        see("Letrozole"); shot("12-november")  # only on the list of November 2026, which is not inside the APK
finally:
    log = adb("logcat", "-d").decode(errors="replace")
    (out / "logcat.txt").write_text("\n".join(l for l in log.splitlines() if "StripCheck" in l or "AndroidRuntime" in l or APP in l))
    crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    (out / "crash.txt").write_text(crash)
    if APP in crash:
        print("The app crashed:\n" + crash[:4000])
        raise SystemExit(1)
print("OK: the release APK works on this emulator")
