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
if [[ -f legacy/DymokLauncher.apk ]]; then
    echo "ca84412f1136ba06306a8663b3f61058828763796267cf0998ecea311850eba7  legacy/DymokLauncher.apk" | sha256sum -c -
    adb install legacy/DymokLauncher.apk | tee "$out/legacy-install.txt"
    grep -q Success "$out/legacy-install.txt"
fi
adb install "$apk" | tee "$out/install.txt"
grep -q Success "$out/install.txt"
adb install -r "$apk" | tee "$out/reinstall.txt"
grep -q Success "$out/reinstall.txt"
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
def wait_for_node(stage,test):
    for _ in range(7):
        try:
            shell('rm','-f','/sdcard/ci.xml')
            shell('uiautomator','dump','/sdcard/ci.xml')
            data=adb('exec-out','cat','/sdcard/ci.xml')
            (out/(stage+'.xml')).write_bytes(data)
            root=ET.fromstring(data)
            for n in root.iter('node'):
                if n.get('package')==pkg and test(n):
                    screenshot(stage)
                    return n
        except (ET.ParseError,subprocess.SubprocessError) as exc:
            print('UI retry',exc)
        time.sleep(1)
    raise AssertionError('Expected control missing in '+stage)
def tap(n):
    x,y,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
    shell('input','tap',(x+x2)//2,(y+y2)//2)
def name(n):
    return ' '.join((n.get('text',''),n.get('content-desc',''))).casefold()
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
preview=wait_for_node('setup',lambda n: 'открыть лаунчер' in name(n))
tap(preview)
wait_for_activity('MainActivity')
wait_for_node('preview',lambda n:'все приложения' in name(n))
shell('input','keyevent','KEYCODE_BACK')
time.sleep(1)
if 'SetupActivity' not in ' '.join(l for l in shell('dumpsys','activity','activities').splitlines() if 'ResumedActivity' in l):
    print('Preview returned to system launcher; reopening setup')
    print(shell('am','start','-W','-n',pkg+'/'+java+'.SetupActivity'))
wait_for_activity('SetupActivity')
print("Preview opened and exited")
activation=wait_for_node('setup-return',lambda n:'выбрать домашний экран' in name(n))
tap(activation)
time.sleep(1.3)
screen=shell('dumpsys','activity','activities')
role=[l for l in screen.splitlines() if 'ResumedActivity' in l]
print('HOME chooser:',role)
screenshot('chooser')
if any('permissioncontroller' in l.lower() or 'com.android.settings/' in l.lower() or 'requestrole' in l.lower() for l in role):
    shell('input','keyevent','KEYCODE_BACK')
    time.sleep(0.5)
print(shell('cmd','package','set-home-activity','--user','0',pkg+'/'+java+'.MainActivity'))
default=shell('cmd','package','resolve-activity','--brief','--user','0','-a','android.intent.action.MAIN','-c','android.intent.category.HOME')
print('Default HOME:',default)
if pkg+'/' not in default:
    time.sleep(1.0)
    default=shell('cmd','package','resolve-activity','--brief','--user','0','-a','android.intent.action.MAIN','-c','android.intent.category.HOME')
assert pkg+'/' in default and 'MainActivity' in default,default
shell('input','keyevent','KEYCODE_HOME')
wait_for_activity('MainActivity')
button=wait_for_node('home',lambda n:'все приложения' in name(n))
tap(button)
search=wait_for_node('drawer',lambda n:n.get('class')=='android.widget.EditText')
print('Drawer search field:',search.get('bounds'))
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
shell('input','keyevent','KEYCODE_HOME')
wait_for_activity('MainActivity')
wait_for_node('return-home',lambda n:'все приложения' in name(n))
assert pkg not in shell('logcat','-d','-b','crash'), 'App crashed'
configure=wait_for_node('home-again',lambda n:'настроить' in name(n))
tap(configure)
palette=wait_for_node('customize',lambda n:'океан' in name(n))
tap(palette)
wait_for_node('ocean',lambda n:'все приложения' in name(n))
print('PASS: Android 16 install, LAUNCHER, HOME, app drawer, search, launch Settings, return HOME')
PY
