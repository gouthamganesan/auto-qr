<div align="center">
  <img src="docs/banner.png" alt="Auto QR: your payment QR, one tap away. Built with Android and Kotlin" width="100%">
  <br><br>

[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](android/app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](android/build.gradle.kts)
[![Internet permission: none](https://img.shields.io/badge/Internet_permission-none-0B6B48?style=flat-square)](android/app/src/main/AndroidManifest.xml)

**Auto drivers get paid by UPI many times a day, then hunt for their QR every time. This puts it one tap away.**
</div>

<table>
  <tr>
    <td width="20%"><img src="docs/screens/language.webp" alt="First screen: twelve languages, each in its own script"></td>
    <td width="20%"><img src="docs/screens/problem.webp" alt="A driver in an auto scratching his head over a phone full of apps, asking where the QR is"></td>
    <td width="20%"><img src="docs/screens/ready.webp" alt="A lock screen preview you swipe to change its look, with two buttons below it"></td>
    <td width="20%"><img src="docs/screens/lock.webp" alt="A lock screen with the QR on a card and a small auto parked on top"></td>
    <td width="20%"><img src="docs/screens/floating.webp" alt="The floating button open over the home screen, showing the QR"></td>
  </tr>
  <tr>
    <td align="center"><b>Your language</b><br>Eleven Indian languages and English</td>
    <td align="center"><b>Two slides</b><br>The problem, then the fix</td>
    <td align="center"><b>Swipe for a look</b><br>Marigold, Peacock or Rani pink</td>
    <td align="center"><b>Lock screen</b><br>Ready before you unlock</td>
    <td align="center"><b>Floating button</b><br>Over the ride app</td>
  </tr>
</table>

<p align="center"><sub>Screenshots use a made-up driver. "Auto QR" is a working name.</sub></p>

## Why

Most auto drivers I ride with don't carry a printed QR. It lives inside their UPI app, a few taps deep, and every app hides it somewhere different. A few have made it their wallpaper. This is that trick, done properly, for everyone else.

**No driver has used it yet.** The test that counts is whether it's still on their phone a week later.

## What it does

- **Reads the QR from a screenshot** of any UPI app, or from a picture shared straight to it.
- **Asks "Is this you?"** with the name and UPI ID before making anything.
- **Sets the lock screen,** and adds a notification that opens the QR without unlocking the phone.
- **Floats over other apps** using Android bubbles.
- **Saves, shares or prints** the same picture.
- **Speaks twelve languages,** picked on the first screen and changeable later.

There's also a [web page](web/index.html) that makes the picture with nothing to install.

## Can a driver trust it?

Swapping someone's QR is a known scam, so this app has to earn it.

- **The code is never edited.** Its text is copied character for character, then the finished picture is read back and compared. If they differ, nothing is made.
- **It can't phone home.** The app has no internet permission, and the web page blocks its own network access.
- **Odd codes are stopped.** A QR with two receivers is refused, and one with a fixed amount gets a warning.

It can't tell whether the QR you gave it is yours. That's what "Is this you?" is for, along with a ₹1 test payment.

## What the lock screen taught me

- **Notifications cover the QR,** so the card sits as low as it can.
- **An empty lock screen is worse.** Stock Android then draws a giant clock right over the code, and it stops scanning. The app's own notification keeps the clock small.
- **Bubbles need one manual step.** Android only floats them after the driver picks "All conversations can bubble".
- **A bubble can be thrown away,** so floating is a button to tap again. A switch would soon be showing the wrong thing.

## Run it

You need Android Studio, and a phone on Android 10 or later. The floating button needs Android 11.

```sh
cd android
export JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For the web page, open `web/index.html`. After changing anything in `web/src`, run `node web/build.mjs`.

## Limits

- Tested on a Pixel emulator. Vivo, Oppo, Xiaomi and Samsung lock screens are not tested, and some of them replace the wallpaper with their own.
- Two or more notifications from other apps can still cover the QR. Tapping "Tap to show your QR" opens it in full.
- The translations were written by AI, and no native speaker has checked them yet.
- Android turns bubbles off on phones with very little memory.

<details>
<summary><b>Finding your way around the code</b></summary>
<br>

The app is in [`android/app/src/main/java/dev/goutham/autoqr`](android/app/src/main/java/dev/goutham/autoqr).

| File | Job |
| --- | --- |
| [`UpiQr`](android/app/src/main/java/dev/goutham/autoqr/UpiQr.kt) | Reads the name, ID and amount, and refuses anything that isn't a UPI payment |
| [`QrCodec`](android/app/src/main/java/dev/goutham/autoqr/QrCodec.kt) | Finds a QR in a messy screenshot, and encodes the same text again |
| [`Artwork`](android/app/src/main/java/dev/goutham/autoqr/Artwork.kt) | Draws the wallpaper and the print version |
| [`WelcomeScreens`](android/app/src/main/java/dev/goutham/autoqr/WelcomeScreens.kt) | Language, the two slides, and "Is this you?" |
| [`ReadyScreen`](android/app/src/main/java/dev/goutham/autoqr/ReadyScreen.kt) | The preview you swipe, the two buttons and the menu |
| [`Languages`](android/app/src/main/java/dev/goutham/autoqr/Languages.kt) | The twelve languages, by number of speakers in India |
| [`QrBubble`](android/app/src/main/java/dev/goutham/autoqr/QrBubble.kt) | The floating button |
| [`LockScreenNote`](android/app/src/main/java/dev/goutham/autoqr/LockScreenNote.kt) | The lock screen notification, and putting things back after a restart |
| [`web/src`](web/src) | The web page, built into one file |

</details>

## Credits

[ZXing](https://github.com/zxing/zxing) reads and writes codes in the app, [jsQR](https://github.com/cozmo/jsQR) and [qrcode-generator](https://github.com/kazuhikoarase/qrcode-generator) do it on the web. The typeface is [Anek Latin](https://github.com/EkType/Anek) ([OFL](android/app/src/main/assets/AnekLatin-OFL.txt)). The drawings were made with Antigravity, and the icon with Gemini. [`art/icon/build.py`](art/icon/build.py) rebuilds every size of it.

Android and Kotlin marks belong to their owners. This project isn't affiliated with NPCI or any UPI app.
