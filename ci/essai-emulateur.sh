set -eu
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules >/dev/null
sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
if [ -f Blagnion-non-signe.apk ]; then
  keytool -genkeypair -keystore essai.jks -storepass essaiessai -keypass essaiessai -alias essai -keyalg RSA -keysize 2048 -validity 2 -dname CN=essai >/dev/null 2>&1
  "$BT/zipalign" -p -f 4 Blagnion-non-signe.apk aligne.apk
  "$BT/apksigner" sign --ks essai.jks --ks-pass pass:essaiessai --out essai.apk aligne.apk
else
  cp Blagnion-essai.apk essai.apk
fi
P=$("$BT/aapt2" dump badging essai.apk | grep -o "package: name='[^']*'" | cut -d"'" -f2)
B=$ANDROID_HOME/cmdline-tools/latest/bin; IMG="system-images;android-37;google_apis;x86_64"
yes | $B/sdkmanager --licenses >/dev/null 2>&1 || true
$B/sdkmanager --list 2>/dev/null | grep -o "system-images;android-3[6-9][^ ]*" | sort -u | sed 's/^/@@img /'
IMG=$($B/sdkmanager --list 2>/dev/null | grep -o "system-images;android-37[^ ]*;google_apis[^ ;]*;x86_64" | sort -u | head -1)
[ -n "$IMG" ] || IMG="system-images;android-36;google_apis;x86_64"
echo "@@choisi $IMG"
$B/sdkmanager "$IMG" emulator platform-tools >/dev/null
echo no | $B/avdmanager create avd -n t -k "$IMG" -d pixel_5 >/dev/null 2>&1
export PATH=$ANDROID_HOME/platform-tools:$PATH ANDROID_AVD_HOME=${ANDROID_AVD_HOME:-$HOME/.config/.android/avd}
[ -d "$ANDROID_AVD_HOME/t.avd" ] || export ANDROID_AVD_HOME=$HOME/.android/avd
$ANDROID_HOME/emulator/emulator -avd t -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot > emu.log 2>&1 &
timeout 400 adb wait-for-device
for i in $(seq 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
sleep 10
adb shell settings put global window_animation_scale 0
adb install essai.apk
adb logcat -c
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() {
  for i in $(seq 15); do
    XY=$(ui | python3 -c "
import sys,re
m=re.search(r'text=\"('+re.escape(sys.argv[1])+r')\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.stdin.read())
print((int(m[2])+int(m[4]))//2,(int(m[3])+int(m[5]))//2) if m else print('')" "$1")
    if [ -n "$XY" ]; then adb shell input tap $XY; return 0; fi
    sleep 2
  done
  echo "Absent à l'écran : $1"; return 1
}
alive() {
  if [ -z "$(adb shell pidof "$P" | tr -d '\r')" ]; then
    echo "::error::L'appli s'est arrêtée ($1)"
    adb logcat -d | grep -A30 "FATAL EXCEPTION" | head -60
    exit 1
  fi
}
adb shell monkey -p "$P" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 12; alive "au lancement"
tap "Problème ? Se connecter via le site"; sleep 10; alive "page de connexion web"
adb shell input keyevent BACK; sleep 3; alive "retour"
adb shell am force-stop "$P"
adb shell monkey -p "$P" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 8; alive "second lancement"
if adb logcat -d | grep -A2 "FATAL EXCEPTION" | grep -q "Process: $P"; then
  adb logcat -d | grep -A30 "FATAL EXCEPTION" | head -60
  echo "::error::Plantage relevé dans le journal"; exit 1
fi
echo "Lancement sans plantage : $P"
