# Litephone

Turns an Android phone into one that does five things: Phone, Messages, Contacts, Signal and WhatsApp.
Everything else is gone until you type in a key that you are shown once and can give away.

![The home screen at dawn, in the middle of the day, at sunset and at night](docs/home.webp)

The home screen is a sunrise: the time stands in the sky, and each of the five apps is a ring of light around the
sun, with switches for torch, Wi-Fi and Bluetooth below. The colours are those of the hour outside, worked out from
the clock and the time zone. A dot next to a name means there is something new.

## Install

You need Android 11 or newer, a USB cable, and a computer with [Android Studio](https://developer.android.com/studio).

1. Install Signal and WhatsApp from the Play Store, if you want them. Apps from elsewhere get no updates later.
2. Turn off *OEM unlocking* and turn on *USB debugging* in the developer options.
3. Remove all accounts in *Settings > Passwords & accounts*. Android insists on it; you add them back in step 5.
4. Connect the phone and run `./install.sh`. It checks all of this and tells you what is missing.
5. Add your accounts again and go through the list below.
6. Open Litephone and choose *Lock this phone*. It takes you through the rest.

Nothing is locked until you have held *Hold to lock*. Before that, *Remove Litephone* takes everything back.

## Before you lock

Settings and the Play Store are out of reach afterwards, so do these first:

- Sign in to Signal and WhatsApp, open each once, allow what they ask for, and set up their backups.
- In the Play Store, turn on automatic updates. Signal stops working 90 days after its last update.
- Pair headphones, car and watch. Join Wi-Fi networks that need more than a password, such as those at work.
- Set the screen lock, fingerprints, language, text size, ringtones, location, mobile data and roaming as you want to keep them.
- Move anything you need elsewhere: banking, tickets, two-factor codes, and **your alarm clock**.

## Lock and unlock

Before the lock, Litephone shows you a key of 16 characters. Write it down, then hold *Hold to lock* until the sun
has set.
To unlock, hold the clock on the home screen and type in the key. The phone restarts and is an ordinary one again.
Do not force it off in the seconds before that. Android 14 to 16 may then not start again until you wipe the phone.

Your apps have kept their data, are still signed in, and alarms ring as before. They have only lost their place on
your old home screen.

How strong the lock is depends on where the key is. In a drawer it is a reminder, with a friend it is a lock,
and if you never write it down it is for good.

## What you give up

- No airplane mode, hotspot, do not disturb or battery saver switch. On a plane, switch the phone off.
- No Wi-Fi with a login page, as in hotels and trains. For ordinary networks there is a button on the home screen.
- Links do not open, and neither do files that the five apps cannot show themselves.
- Erasing the phone from afar with Google's Find Hub does not work.
- No Android Auto. A car connects over Bluetooth only.
- To switch off or restart, hold the power button together with volume up, or on a Samsung with volume down.
- WhatsApp keeps its Status, Channels and AI. Litephone allows apps, not parts of them.

## How tight it is

Android itself enforces the lock, with the means companies use for shop terminals: Litephone is the *owner* of the
device. Three layers hold independently. Only the five apps and the system screens they need can open. All other
apps are hidden, as if not installed. And the ways around the two are closed:

| Trying to | |
| --- | --- |
| uninstall, stop or replace Litephone | refused by Android |
| follow a link to the web, or open a page inside an app | blocked |
| install something from the Play Store website | hidden as soon as it arrives |
| install an APK file | refused by Android |
| start in safe mode, add a second user or a private space | refused by Android |
| undo it from a computer over USB | USB debugging is off |
| erase it in Settings or with Find Hub | refused by Android |
| guess the key | 80 random bits |

**One way remains: wiping the phone from recovery mode**, with its buttons. No app can prevent that. You lose
everything on the phone and get an ordinary, empty one. The next section makes that useless too.

### Wipe protection

Android can insist on one particular Google account after a wipe. Under *Wipe protection*, enter the account number
of someone you trust, and only they can set the phone up again. The number has 21 digits and is not the email
address. That person finds it like this:

1. Open [this page of the Google People API][account]. The form on it is already filled in.
2. Choose *Execute* and sign in with their own Google account.
3. The number is the 21 digits behind `id` in the answer.

Check it digit by digit. With a wrong number nobody can set the phone up after a wipe, including you. Not every
phone supports this; Litephone says so if yours does not. Unlocking the phone turns the protection off.

[account]: https://developers.google.com/people/api/rest/v1/people/get?apix=true&apix_params=%7B%22resourceName%22%3A%22people%2Fme%22%2C%22personFields%22%3A%22metadata%22%7D

## Development

```sh
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:installDebug        # a version that leaves USB debugging on while locked, for testing only
```

[`Lockdown.kt`](app/src/main/java/dev/bene/litephone/Lockdown.kt) is the lock,
[`SystemParts.kt`](app/src/main/java/dev/bene/litephone/SystemParts.kt) the list of what stays open and why, and
[`Guard.kt`](app/src/main/java/dev/bene/litephone/Guard.kt) puts everything back after restarts and new installs.
Try changes on an emulator with the debug version. A phone locked with the release version takes no updates until
it is unlocked, so a mistake there can only be undone with the key, or by wiping it. So far, Litephone has only been
tested on emulators, with Android 11, 14, 16 and 17.

The app is signed with the debug key of the computer that built it (`~/.android/debug.keystore`). Updates have to
come from the same computer.

The font is a version of Google Sans Flex, see [`third_party`](third_party/README.md).
