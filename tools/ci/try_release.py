"""Installs the release APK on a running emulator and uses it as a new user would.

Usage: try_release.py type|scan <folder with the apk> <out>

The other device tests run on the debug build. This one tries the very file that people download, after R8 has shrunk it.
When everything works it leaves <out>/ok.txt, and when the app is at fault <out>/app-failed.txt. GitHub's emulators sometimes die by
themselves, or are so slow that Android stops the app for not answering; then there is neither, and a new emulator gets a try. An app
that really hangs does so on every one of them, and then the trial has failed as well.
"""
import pathlib, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP = "com.stripcheck.app"
part, dist, out = sys.argv[1], pathlib.Path(sys.argv[2]), pathlib.Path(sys.argv[3])
out.mkdir(exist_ok=True)
photos = pathlib.Path(__file__).parent / "photos"


class AppFailed(Exception):
    pass


class TooSlow(Exception):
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
        # Notices of Android itself that lie over the app when the emulator is slow.
        for text, x, y in now:
            if (text == "Wait" and any("isn't responding" in n[0] for n in now)) or (text == "Got it" and any("Viewing full screen" == n[0] for n in now)):
                adb("shell", "input", "tap", str(x), str(y))
        if APP in adb("logcat", "-d", "-b", "crash").decode(errors="replace"):
            raise AppFailed("the app crashed")
        if f"ANR in {APP}" in adb("logcat", "-d", "-s", "ActivityManager:E").decode(errors="replace"):
            shot("no-answer")
            raise TooSlow("Android stopped the app, because it did not answer for five seconds")
        if time.time() > end:
            shot("missing")
            raise AppFailed(f"{choices} did not appear. On the screen: {[n[0] for n in now]}")
        time.sleep(1)


def tap(words):
    x, y = see(words)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def go_on(button, words):
    """Taps the button that turns the page. A busy emulator can lose a tap, so a page that has not turned gets a second one."""
    tap(button)
    if not any(words.lower() in text.lower() for text, _, _ in nodes()):
        time.sleep(4)
        if any(button == text for text, _, _ in nodes()) and not any(words.lower() in text.lower() for text, _, _ in nodes()):
            tap(button)
    see(words)


def write(batch):
    """Puts a batch in the search field of the home screen. An emulator that is still starting loses keys, so it is checked."""
    for _ in range(4):
        if any(text == "Clear search" for text, _, _ in nodes()):
            tap("Clear search")
        tap("Or type the batch number")
        for _ in range(15):  # nobody types before the keyboard is there
            if keyboard():
                break
            time.sleep(1)
        adb("shell", "input", "text", batch)
        time.sleep(2)
        if any(text == batch for text, _, _ in nodes()):
            break


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(1.5)


def shot(name):
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def start():
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    apk = next(dist.glob("*.apk"))
    adb("uninstall", APP)  # a new user has no data of an earlier try
    print(apk.name, adb("install", str(apk), wait=300).decode().strip(), flush=True)
    for permission in ("POST_NOTIFICATIONS", "CAMERA"):
        adb("shell", "pm", "grant", APP, f"android.permission.{permission}")
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity", wait=120)
    see("Check your medicine strip", seconds=90); shot("1-welcome"); go_on("Continue", "does not mean safe")
    shot("2-limits"); go_on("Continue", "Get warned in time")
    see("Groq key"); shot("3-ready"); go_on("Start", "Is your strip on a failed list?")
    shot("4-home")


def home():
    for _ in range(8):
        now = nodes()
        if any("Is your strip on a failed list?" in text for text, _, _ in now):
            return
        # An empty answer only means that the page could not be read yet. "Back" on the home page would leave the app.
        back() if now else time.sleep(2)
    see("Is your strip on a failed list?")


def failed_batch():
    """In the table inside the APK."""
    write("56002197"); see("ASPIRIN"); shot("5-search"); tap("ASPIRIN")
    see("This batch failed a quality test"); shot("6-failed")
    adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    see("until a doctor or pharmacist"); shot("7-failed-more")
    # Short steps: a line that lies behind the buttons at the bottom does not count as seen.
    for words in ("Do not break, crush or chew it", "Strength: 75 mg"):
        for _ in range(5):
            if any(words in text for text, _, _ in nodes()):
                break
            adb("shell", "input", "swipe", "540", "1300", "540", "1000", "400")
        see(words)
    shot("7-failed-whole")


def unlisted_batch():
    """On no list. It must never look cleared."""
    write("XYZ12345"); adb("shell", "input", "keyevent", "ENTER")
    see("Not on any list we searched"); see("has not been cleared by anyone"); shot("8-not-listed")


def tabs():
    tap("Family"); see("Family cabinet"); shot("9-family")
    tap("Ask"); see("Ask about a batch"); shot("9-ask"); back()  # the chat covers the tabs
    tap("Alerts"); see("Load new alert"); shot("9-alerts"); tap("Home")


def feed():
    """Lists that are not inside the APK come from the public repository."""
    tap("Alerts"); tap("Load new alert"); see("Added:", "already have every published list", seconds=90); shot("10-loaded")
    tap("Home"); write("T26E247A"); see("Letrozole"); shot("11-november")


def keyboard():
    return b"mInputShown=true" in adb("shell", "dumpsys", "input_method")


def close_keyboard():
    if keyboard():
        back()


def fill(label, words):
    """Types into the field with this label. The label is on the screen twice: above the field and as its name."""
    for _ in range(4):
        spots = [(x, y) for text, x, y in nodes() if text == label]
        if not spots:
            adb("shell", "input", "swipe", "540", "1500", "540", "900", "400")
            continue
        adb("shell", "input", "tap", *map(str, spots[-1]))
        time.sleep(1.5)
        adb("shell", "input", "keyevent", "KEYCODE_MOVE_END", *["KEYCODE_DEL"] * 40)
        adb("shell", "input", "text", words.replace(" ", "%s"))
        time.sleep(2)
        typed = any(text == words for text, _, _ in nodes())
        close_keyboard()
        if typed:
            return
    see(words)


def say_back():
    """Asks the real server. When it does not answer, the word list on the phone gives the same warning."""
    # While there is text in the search field, the home page shows what it found.
    if any(text == "Clear search" for text, _, _ in nodes()):
        tap("Clear search")
    close_keyboard()
    tap("Say it back"); see("How do you take it?")
    fill("What you do", "main aadhi goli leti hoon"); fill("Full name printed on the strip", "Metoprolol SR 50 mg"); shot("12-say")
    tap("Compare with the strip"); see("Ask the three AI agents too?"); shot("12-say-consent"); tap("Ask the agents")
    see("These two do not go together", seconds=60); shot("12-say-clash")
    for _ in range(3):
        adb("shell", "input", "swipe", "540", "1800", "540", "600", "400")
    shot("12-say-agents")


def scan(picture):
    """Reads a picture of a test card with ML Kit."""
    adb("push", str(photos / f"{picture}.png"), f"/sdcard/Pictures/{picture}.png")
    adb("shell", "content", "call", "--uri", "content://media/external/file", "--method", "scan_volume", "--arg", "external_primary")
    time.sleep(3)
    tap("Scan the strip"); see("Gallery"); shot(f"5-{picture}-camera"); tap("Gallery")
    time.sleep(3); shot(f"6-{picture}-picker"); tap("Photo taken")
    # On a slow emulator the tap can count as a long press. The gallery then shows the photo first, with a button to take it.
    time.sleep(2)
    now = [text for text, _, _ in nodes()]
    if "Add" in now and "Navigate up" in now:
        tap("Add")
    see("Does this match your strip?", seconds=90); see("56002197"); shot(f"7-{picture}-read")
    tap("Yes, check this batch"); see("This batch failed a quality test"); shot(f"8-{picture}-result")


STEPS = {
    "type": [("failed batch", failed_batch), ("unlisted batch", unlisted_batch), ("tabs", tabs), ("feed", feed), ("say it back", say_back)],
    "scan": [("print", lambda: scan("card_print")), ("code", lambda: scan("card_code"))],
}[part]
try:
    start()
    # After an emulator died, the next one carries on with the steps that have not passed yet.
    done = out / "passed.txt"
    done.touch()
    for name, step in STEPS:
        if name not in done.read_text().splitlines():
            step()
            home()
            with done.open("a") as f:
                f.write(name + "\n")
            print("Passed:", name, flush=True)
    (out / "ok.txt").touch()
    print(f"OK: the release APK works on this emulator ({part})")
except (AppFailed, TooSlow) as problem:
    text = f"FAILED: {problem}\n" + adb("logcat", "-d", "-b", "crash").decode(errors="replace")[:4000]
    if isinstance(problem, AppFailed):
        (out / "app-failed.txt").write_text(text)
    log = adb("logcat", "-d").decode(errors="replace").splitlines()
    with (out / "logcat.txt").open("a") as f:
        f.write("\n".join(line for line in log if "StripCheck" in line or "AndroidRuntime" in line or APP in line) + "\n")
    sys.exit(text)
