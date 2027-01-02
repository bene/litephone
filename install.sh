#!/usr/bin/env bash
# Puts ZenPhone on the phone that is connected over USB and makes it the owner of the device.
# Run it again to update the app while the phone is not locked. Nothing is locked by this script.
set -euo pipefail
cd "$(dirname "$0")"

APP=dev.bene.zenphone
APK=app/build/outputs/apk/release/app-release.apk

say() { printf '%s\n' "$@"; }
stop() { printf '\n%s\n' "$1" >&2; exit 1; }

# --- Tools: adb and Java, both come with Android Studio

if ! command -v adb >/dev/null; then
    for sdk in "${ANDROID_HOME:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        [ -x "$sdk/platform-tools/adb" ] && PATH="$sdk/platform-tools:$PATH" && break
    done
fi
command -v adb >/dev/null || stop "adb was not found. Install Android Studio and open it once, then run this again."

if [ ! -f local.properties ] && [ -z "${ANDROID_HOME:-}" ]; then
    for sdk in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        [ -d "$sdk/platforms" ] && export ANDROID_HOME="$sdk" && break
    done
fi
if [ -z "${JAVA_HOME:-}" ]; then
    for jbr in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "$HOME/android-studio/jbr" /opt/android-studio/jbr; do
        [ -d "$jbr" ] && export JAVA_HOME="$jbr" && break
    done
fi

# --- The phone

phones=$(adb devices | sed 1d | grep -c '[a-z]' || true)
if [ "$phones" -eq 0 ]; then
    stop "No phone found. On the phone, open Settings > About phone and tap the build number seven times. Then
turn on USB debugging in Settings > System > Developer options, connect the cable and run this again."
fi
if [ "$phones" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
    stop "More than one phone is connected. Unplug the others, or choose one:
$(adb devices | sed 1d | awk 'NF { print "  ANDROID_SERIAL=" $1 " ./install.sh" }')"
fi
state=$(adb get-state 2>&1 || true)
[ "$state" = device ] || stop "The phone does not answer yet. Unlock its screen, allow USB debugging there, and run this again."

phone() { adb shell "$@" </dev/null | tr -d '\r'; }

sdk_version=$(phone getprop ro.build.version.sdk)
[ "$sdk_version" -ge 30 ] || stop "This phone runs Android $(phone getprop ro.build.version.release). ZenPhone needs Android 11 or newer."

owner=$(phone dumpsys device_policy | sed -n '/Device Owner:/,/^ *$/p' | sed -n 's/.*admin=ComponentInfo{\([^/]*\).*/\1/p' | head -1)
[ -z "$owner" ] || [ "$owner" = $APP ] || stop "This phone is already managed by another app: $owner. Android allows only one."

if [ -z "$owner" ]; then
    # Android hands over the device only if nothing on it belongs to anyone yet.
    users=$(phone pm list users | sed -n 's/.*UserInfo{\([0-9]*\):\([^:]*\):.*/\1 \2/p' | sed '/^0 /d; s/^[0-9]* /  /')
    [ -z "$users" ] || stop "Android only allows this on a phone with a single user. Remove these in Settings, then run this again.
They can also be a work profile, a private space, a secure folder or doubled apps:
$users"

    accounts=$(phone dumpsys account | sed -n 's/^ *Account {name=\(.*\), type=\(.*\)}.*/  \1  (\2)/p' | sort -u)
    [ -z "$accounts" ] || stop "Android only allows this on a phone without accounts. Remove these in Settings > Passwords & accounts
and run this again. You can add them back right after that, before you lock the phone:
$accounts"
fi

# With one of these, a computer can put another system on the phone, and no app can prevent that.
warning=
if [ "$(phone getprop ro.boot.flash.locked)" = 0 ] || [ "$(phone getprop ro.boot.verifiedbootstate)" = orange ]; then
    warning="The bootloader of this phone is unlocked. Anyone with a cable can replace the whole system."
elif [ "$(phone getprop sys.oem_unlock_allowed)" = 1 ]; then
    warning="OEM unlocking is on. Turn it off in Settings > System > Developer options, it is out of reach once locked."
fi
if [ -n "$warning" ]; then
    say "" "$warning"
    printf 'Continue anyway? [y/N] '
    read -r answer || answer=n
    case "$answer" in y | Y | yes) ;; *) stop "Nothing was changed." ;; esac
fi

# --- Build and install

say "Building ZenPhone. The first time takes a few minutes."
./gradlew --quiet :app:assembleRelease

say "Installing. If the phone asks whether to install the app, allow it."
adb install -r -g "$APK" >/dev/null || stop "The app could not be installed, see above. If another copy of ZenPhone, built on a different
computer, is on the phone, open it and choose Remove ZenPhone first."

if [ -z "$owner" ]; then
    result=$(phone dpm set-device-owner "$APP/.Admin" 2>&1 || true)
    case "$result" in
        Success*) ;;
        *) stop "Android refused to make ZenPhone the owner of this device. It said:
$(printf '%s' "$result" | grep -v '^[[:space:]]*at ' | head -5)

On a Xiaomi, Redmi or Poco phone, also turn on \"USB debugging (Security settings)\" in the developer options." ;;
    esac
fi
phone cmd notification allow_listener "$APP/$APP.Unread" >/dev/null || true
phone pm grant $APP android.permission.WRITE_SECURE_SETTINGS >/dev/null || true
phone sync # A phone that loses power before the app is really on its disk would stay locked without it.
phone am start -n "$APP/.SetupActivity" >/dev/null 2>&1

if [ -z "$owner" ]; then
    say "" "Done. Nothing is locked yet. Add your accounts again, set everything up the way you want to keep it," \
        "and choose your apps in ZenPhone. Lock the phone there when you are ready. The README has a checklist."
else
    say "" "ZenPhone is up to date."
fi
