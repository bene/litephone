# ZenPhone

Turns an Android phone into one that does a few things and nothing else: Phone, Messages, Contacts, Signal and
WhatsApp, or up to 16 apps of your own choice. All others are gone until you type in a key that you are shown once and
can give away.

![The home screen at dawn, in the middle of the day, at sunset and at night](docs/home.webp)

The home screen is a valley. Each app is a hill, the time stands in the sky above, and the switches for torch, Wi-Fi
and Bluetooth are on the ground in front. Sun, moon and colours are those of the hour outside, worked out from the
clock and the time zone. A dot next to a name means there is something new. The button with the moon starts a
[focus](#focus), when even these few apps are too many.

## Install

You need Android 11 or newer, a USB cable, and a computer with [Android Studio](https://developer.android.com/studio).

1. Install the apps you want to keep from the Play Store. Apps from elsewhere get no updates later.
2. Turn off *OEM unlocking* and turn on *USB debugging* in the developer options.
3. Remove all accounts in *Settings > Passwords & accounts*. Android insists on it; you add them back in step 5.
4. Connect the phone and run `./install.sh`. It checks all of this and tells you what is missing.
5. Add your accounts again, open ZenPhone and tap *Choose apps*.
6. Go through the list below, then tap *Lock this phone*. It takes you through the rest.

Nothing is locked until you have held *Hold to lock*. Before that, *Remove ZenPhone* takes everything back.

## Choose your apps

Five are chosen to begin with: Phone, Messages, Contacts, Signal and WhatsApp. You can take any of them away and add
others, up to 16 in all. The home screen shows them all at once, in the order in which you tap them, and the fewer
there are, the larger their names. To change your choice later, unlock the phone. ZenPhone remembers it for the next
time.

- Calls and text messages come in even without Phone and Messages. You can answer calls, and read texts in the
  notifications. There is just nothing on the home screen to call or write with.
- Only what you choose can open. If your bank sends its codes to an app of its own, choose both.
- In the first five, web pages are blocked. In apps you add they are not, as tickets, banks and mail often need them.
  So an app that has a browser inside brings the web back.
- You can even choose a browser, the Play Store or Settings. Links then open in the browser, and Settings brings back
  hotspot, airplane mode and the like. The lock itself holds all the same.

## Before you lock

Unless you choose them, Settings and the Play Store are out of reach afterwards, so do these first:

- Sign in to your apps, open each once and allow what it asks for. Set up the backups of Signal and WhatsApp.
- In the Play Store, turn on automatic updates. Signal stops working 90 days after its last update.
- Pair headphones, car and watch. Join Wi-Fi networks that need more than a password, such as those at work.
- Set the screen lock, fingerprints, language, text size, ringtones, location, mobile data and roaming as you want to keep them.
- Think of banking, tickets, two-factor codes and **your alarm clock**. Choose the apps for them, or find another way.

## Lock and unlock

Before the lock, ZenPhone shows you a key of 16 characters. Write it down, then hold *Hold to lock* until the sun
has set.
To unlock, hold the clock on the home screen and type in the key. The phone restarts and is an ordinary one again.
Do not force it off in the seconds before that. Android 14 to 16 may then not start again until you wipe the phone.

Your apps have kept their data, are still signed in, and alarms ring as before. They have only lost their place on
your old home screen.

How strong the lock is depends on where the key is. In a drawer it is a reminder, with a friend it is a lock,
and if you never write it down it is for good.

## Focus

For a while, the phone shows nothing but the time: no apps, no notifications, no calls, no alarms. Tap the moon on the
home screen, turn the sun to set anything from five minutes to twelve hours, and hold it until it has set.

![The sun as a dial, and the clock right after the start, shortly before the end and in the last minute](docs/focus.webp)

Nothing ends a focus early, neither a restart nor your key. The night gets lighter as it goes on, and when the sun is up,
the phone is as it was before. Whatever arrived in the meantime is there then.

- Emergency calls are always possible. Touch the clock, and the button for them appears. After one, calls come through
  until the focus is over, so that help can call back.
- If an alarm is set for that time, ZenPhone warns you before you start.
- There is only a focus on a locked phone. On an ordinary one, it would be easy to get around.

## What you give up

- No airplane mode, hotspot, do not disturb or battery saver switch. On a plane, switch the phone off.
- No Wi-Fi with a login page, as in hotels and trains. For ordinary networks there is a button on the home screen.
- Links do not open, and neither do files that your apps cannot show themselves.
- Erasing the phone from afar with Google's Find Hub does not work.
- No Android Auto. A car connects over Bluetooth only.
- To switch off or restart, hold the power button together with volume up, or on a Samsung with volume down.
- WhatsApp keeps its Status, Channels and AI. ZenPhone allows apps, not parts of them.

## How tight it is

Android itself enforces the lock, with the means companies use for shop terminals: ZenPhone is the *owner* of the
device. Three layers hold independently. Only your apps and the system screens they need can open. All other apps
are hidden, as if not installed. And the ways around the two are closed:

| Trying to | |
| --- | --- |
| uninstall, stop or replace ZenPhone | refused by Android |
| follow a link to the web | blocked, unless you chose a browser |
| open a web page inside one of the first five | blocked |
| install something from the Play Store website | hidden as soon as it arrives |
| install an APK file | refused by Android |
| start in safe mode, add a second user or a private space | refused by Android |
| undo it from a computer over USB | USB debugging is off |
| erase it in Settings or with Find Hub | refused by Android |
| guess the key | 80 random bits |
| end a focus early | not even the key does |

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
phone supports this; ZenPhone says so if yours does not. Unlocking the phone turns the protection off.

[account]: https://developers.google.com/people/api/rest/v1/people/get?apix=true&apix_params=%7B%22resourceName%22%3A%22people%2Fme%22%2C%22personFields%22%3A%22metadata%22%7D

## Development

```sh
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:installDebug        # a version that leaves USB debugging on while locked, for testing only
```

[`Lockdown.kt`](app/src/main/java/dev/bene/zenphone/Lockdown.kt) is the lock,
[`SystemParts.kt`](app/src/main/java/dev/bene/zenphone/SystemParts.kt) the list of what stays open and why,
[`Focus.kt`](app/src/main/java/dev/bene/zenphone/Focus.kt) counts the time of a focus, and
[`Guard.kt`](app/src/main/java/dev/bene/zenphone/Guard.kt) puts everything back after restarts and new installs.
Try changes on an emulator with the debug version. A phone locked with the release version takes no updates until
it is unlocked, so a mistake there can only be undone with the key, or by wiping it. So far, ZenPhone has only been
tested on emulators, with Android 11 to 17.

The app is signed with the debug key of the computer that built it (`~/.android/debug.keystore`). Updates have to
come from the same computer.

The font is a version of Google Sans Flex, see [`third_party`](third_party/README.md).
