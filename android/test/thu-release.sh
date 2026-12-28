#!/bin/bash
# Bản release (đã rút gọn mã) ký tạm bằng khoá dùng một lần: cài, mở, chụp màn hình, rồi gỡ.
set -e
mkdir -p out
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
keytool -genkeypair -keystore /tmp/tam.jks -alias a -keyalg RSA -validity 9 -storepass tamtam -keypass tamtam -dname CN=tam 2>/dev/null
"$BT/apksigner" sign --ks /tmp/tam.jks --ks-pass pass:tamtam --out /tmp/r.apk "$(find apk -name '*release-unsigned.apk')"
adb install /tmp/r.apk
adb shell am start -W -n vn.jlife.app/.MainActivity
sleep 15
adb exec-out screencap -p > "out/$1-release.png"
echo "release => $(adb shell pidof vn.jlife.app) $(adb shell dumpsys activity activities | grep -m1 -i ResumedActivity)"
adb uninstall vn.jlife.app
