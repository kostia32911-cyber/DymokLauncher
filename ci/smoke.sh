#!/usr/bin/env bash
# GitHub-hosted Linux runner only. This test owns its disposable API 36 AVD.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-github-hosted}" == github-hosted ]]
apk=${1:?Supply the path to the signed APK}
test -s "$apk"
out=smoke-results
mkdir -p "$out"
sha256sum "$apk" | tee "$out/sha256.txt"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_SERIAL=emulator-5554
export ANDROID_AVD_HOME="$RUNNER_TEMP/avd-dymok"
mkdir -p "$ANDROID_AVD_HOME"
image='system-images;android-36;google_apis;x86_64'
test -c /dev/kvm
if [[ ! -w /dev/kvm ]]; then sudo chown "$(id -u)" /dev/kvm; fi
sdkmanager --install 'emulator' 'platform-tools' "$image" > "$out/sdk.txt" 2>&1 || { tail -c 1500 "$out/sdk.txt"; exit 1; }
echo no | avdmanager create avd --name dymok36 --package "$image" --device pixel_6 --force
adb start-server
emulator -avd dymok36 -port 5554 -accel on -gpu swiftshader -no-window -no-audio -no-snapshot -no-boot-anim -feature -Vulkan -cores 2 -memory 3072 > "$out/emulator.txt" 2>&1 &
emu=$!
finish() {
  result=$?
  trap - EXIT
  set +e
  if [[ "$result" != 0 ]]; then
    tail -n 40 "$out/emulator.txt"
    timeout 10 adb exec-out screencap -p > "$out/failure.png"
  fi
  timeout 12 adb logcat -d -b crash > "$out/crash.txt"
  timeout 10 adb logcat -d -t 1800 > "$out/device.txt"
  timeout 8 adb emu kill >/dev/null
  kill "$emu" 2>/dev/null || true
  exit "$result"
}
trap finish EXIT
for n in {1..120}; do
  kill -0 "$emu"
  if [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
[[ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
[[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" == 36 ]]
adb shell getprop ro.build.fingerprint | tee "$out/device-build.txt"
adb shell wm dismiss-keyguard || true
adb shell input keyevent 82
for animation in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global "$animation" 0
done
adb logcat -c
prior=dist/DymokLauncher-1.2.apk
adb install "$prior" | tee "$out/install.txt"
grep -q Success "$out/install.txt"
adb shell dumpsys package com.dymok.launcher > "$out/package-before.txt"
grep -F 'versionName=1.2' "$out/package-before.txt"
adb install -r "$apk" | tee "$out/upgrade.txt"
grep -q Success "$out/upgrade.txt"
adb shell dumpsys package com.dymok.launcher > "$out/package-after.txt"
grep -F 'versionName=2.0' "$out/package-after.txt"
adb shell pm list packages | grep -F com.dymok | tee "$out/installed.txt"
adb shell wm size 720x1600
adb shell wm density 320
adb shell wm dismiss-keyguard || true
python3 -u - <<'PY' | tee "$out/checks.txt"
import re, subprocess, time, xml.etree.ElementTree as ET
from pathlib import Path
out=Path('smoke-results')
pkg='com.dymok.launcher'
java='com.dymok.lauher'
def adb(*args,timeout=25):
    try:
        return subprocess.check_output(['adb',*map(str,args)], timeout=timeout)
    except subprocess.CalledProcessError as e:
        print(e.output[:360])
        raise
def shell(*args):
    return adb('shell',*args).decode().strip()
def screenshot(name):
    data=adb('exec-out','screencap','-p')
    assert data.startswith(b'\x89PNG')
    (out/(name+'.png')).write_bytes(data)
def wait_for_activity(name):
    for _ in range(25):
        state=shell('dumpsys','activity','activities')
        focus=[l for l in state.splitlines() if 'ResumedActivity' in l or 'topResumedActivity' in l]
        if any(pkg+'/'+java+'.'+name in l or pkg+'/.'+name in l for l in focus):
            print('Foreground:',*focus)
            return
        time.sleep(0.65)
    (out/'activities.txt').write_text(state)
    raise RuntimeError(f'{name} not resumed: {focus}')
def dump(stage):
    shell('rm','-f','/sdcard/ci.xml')
    shell('uiautomator','dump','/sdcard/ci.xml')
    data=adb('exec-out','cat','/sdcard/ci.xml')
    (out/(stage+'.xml')).write_bytes(data)
    return ET.fromstring(data)
def bounds(n):
    return tuple(map(int,re.findall(r'-?\d+',n.get('bounds'))))
def wait_for_node(stage,test,scroll=False):
    for attempt in range(6):
        try:
            root=dump(stage)
            for n in root.iter('node'):
                if n.get('package')==pkg and test(n):
                    x,y,x2,y2=bounds(n)
                    if x2>x and y2>y:
                        screenshot(stage)
                        return n
            if scroll:
                # The setup hub may overflow at compact screen sizes.
                if attempt==2:
                    shell('input','swipe',340,360,340,1430,200)
                else:
                    shell('input','swipe',340,1250,340,650,420)
        except (ET.ParseError,subprocess.SubprocessError) as exc:
            print('UI retry',exc)
        time.sleep(0.65)
    raise AssertionError('Expected control missing in '+stage)
def tap(n):
    x,y,x2,y2=bounds(n)
    shell('input','tap',(x+x2)//2,(y+y2)//2)
def name(n):
    return ' '.join((n.get('text',''),n.get('content-desc',''))).casefold()
def setup_button(stage,label):
    return wait_for_node(stage,lambda n:label in name(n),scroll=True)
def active():
    return [l for l in shell('dumpsys','activity','activities').splitlines() if 'ResumedActivity' in l]
def go_home(stage):
    shell('input','keyevent','KEYCODE_HOME')
    wait_for_activity('MainActivity')
    return wait_for_node(stage,lambda n:'все приложения' in name(n))
def check_drawer(stage):
    search=wait_for_node(stage,lambda n:n.get('class')=='android.widget.EditText')
    hint=' '.join((name(search),search.get('hint','').casefold()))
    print('Drawer search field:',stage,search.get('bounds'),hint)
    # UIAutomator does not expose hintText on all Android versions.
    if search.get('hint'): assert 'поиск приложений' in hint,hint
    return search
# LauncherApps queries LAUNCHER then starts the component explicitly. An implicit
# 'am start -p' also requires CATEGORY_DEFAULT, which an icon should not require.
for _ in range(15):
    resolved=shell('cmd','package','query-activities','--brief','--components','--user','0','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',pkg)
    if pkg+'/'+java+'.SetupActivity' in resolved:break
    time.sleep(1)
print('Launcher entries:',resolved)
assert pkg+'/'+java+'.SetupActivity' in resolved
print(shell('am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-n',pkg+'/'+java+'.SetupActivity'))
wait_for_activity('SetupActivity')
preview=setup_button('setup','открыть лаунчер')
tap(preview)
wait_for_activity('MainActivity')
wait_for_node('preview',lambda n:'все приложения' in name(n))
shell('input','keyevent','KEYCODE_BACK')
time.sleep(0.8)
if not any('SetupActivity' in l for l in active()):
    print(shell('am','start','-W','-n',pkg+'/'+java+'.SetupActivity'))
wait_for_activity('SetupActivity')
print("Preview opened and exited")
activation=setup_button('setup-return','выбрать домашний экран')
tap(activation)
for _ in range(15):
    role=active()
    if any('permissioncontroller' in l.lower() or 'com.android.settings/' in l.lower()
           or 'requestrole' in l.lower() for l in role):break
    time.sleep(0.4)
else:
    raise AssertionError('No Android role chooser: '+str(role))
print('HOME chooser:',role)
time.sleep(0.5)
screenshot('chooser')
shell('input','keyevent','KEYCODE_BACK')
wait_for_activity('SetupActivity')
lock=setup_button('setup-lock','предпросмотр блокировки')
tap(lock)
wait_for_activity('LockActivity')
time.sleep(0.8)
screenshot('lock')
shell('input','swipe',350,1100,350,400,320)
wait_for_activity('SetupActivity')
print('Lock preview opened and exited by swipe')
print(shell('cmd','package','set-home-activity','--user','0',pkg+'/'+java+'.MainActivity'))
default=shell('cmd','package','resolve-activity','--brief','--user','0','-a','android.intent.action.MAIN','-c','android.intent.category.HOME')
print('Default HOME:',default)
if pkg+'/' not in default:
    time.sleep(1.0)
    default=shell('cmd','package','resolve-activity','--brief','--user','0','-a','android.intent.action.MAIN','-c','android.intent.category.HOME')
assert pkg+'/' in default and 'MainActivity' in default,default
button=go_home('home')
tap(button)
search=check_drawer('drawer')
# The Google APIs image above boots with the en-US locale.
tap(search)
time.sleep(0.65)
shell('input','text','sett')
result=wait_for_node('search',lambda n: n.get('class')!='android.widget.EditText' and
        (n.get('text','').strip().casefold()=='settings' or n.get('content-desc','').strip().casefold()=='settings'))
assert any(n.get('class')=='android.widget.EditText' and n.get('text','').lower()=='sett'
           for n in ET.parse(out/'search.xml').iter('node')), 'Search input missing'
tap(result)
for _ in range(20):
    state=shell('dumpsys','activity','activities')
    if any('ResumedActivity' in l and 'com.android.settings/' in l for l in state.splitlines()):
        break
    time.sleep(0.6)
else:
    raise AssertionError('Could not launch Android Settings from search')
print('Launched Android Settings via search')
screenshot('settings')
go_home('return-home')
shell('input','swipe',360,800,360,310,300)
check_drawer('swipe-up')
shell('input','keyevent','KEYCODE_BACK')
time.sleep(0.5)
go_home('after-drawer')
shell('input','swipe',360,690,360,1230,300)
wait_for_activity('ShadeActivity')
wait_for_node('swipe-down',lambda n:'управление' in name(n))
print('Control panel opened:',active())
go_home('after-panel')
shell('input','swipe',170,690,570,690,280)
wait_for_activity('WidgetsActivity')
time.sleep(0.7)
screenshot('widgets')
shell('input','keyevent','KEYCODE_BACK')
wait_for_activity('MainActivity')
print("Widgets opened from the desktop")
print(shell('am','start','-W','-n',pkg+'/'+java+'.SetupActivity'))
wait_for_activity('SetupActivity')
for label,screen,shot in [
        ('значки, сетка и стекло','CustomizeActivity','appearance'),
        ('фото и видеообои','WallpaperEditor','wallpapers'),
        ('стиль часов','ClockEditor','clockeditor'),
        ('свои иконки','IconEditor','customicons'),
        ('шторка и уведомления','ShadeActivity','shadeeditor'),
        ('жесты и свайпы','CustomizeActivity','gestures'),
        ('скрытые приложения','HiddenActivity','hidden')]:
    target=setup_button('target-'+shot,label)
    tap(target)
    wait_for_activity(screen)
    time.sleep(0.75)
    screenshot(shot)
    print("Editor opened:",shot)
    shell('input','keyevent','KEYCODE_BACK')
    wait_for_activity('SetupActivity')
assert pkg not in shell('logcat','-d','-b','crash'), 'App crashed'
print('PASS: Android 16 upgrade 1.2 to 2.0, LAUNCHER, chooser, lock preview, HOME, drawer, search, Settings, both swipes and return HOME')
PY
