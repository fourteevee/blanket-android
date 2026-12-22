<img src="upstream/logo.svg" alt="Blanket" width="128" height="128" align="left"/>

# Blanket for Android

**Listen to different sounds, now on your phone.**

An unofficial Android port of [Blanket](https://github.com/rafaelmardojai/blanket) by Rafael Mardojai CM. Mix ambient sounds like rain, waves, wind and coffee shop chatter to help you focus, or to fall asleep in a noisy place.

<br clear="left"/>

> This is an independent port. It is not affiliated with or endorsed by the Blanket project. Please report Android problems here, not upstream.

## Download

Get the latest APK from the [Releases page](https://github.com/fourteevee/blanket-android/releases/latest). You need Android 8.0 (API 26) or newer. Your phone may ask you to allow installs from your browser or file manager first.

## Features

Everything you know from Blanket:

- **14 sounds:** rain, storm, wind, waves, stream, birds, summer night, train, boat, city, coffee shop, fireplace, pink noise and white noise
- **Mixing:** set each sound's volume separately, plus a master volume
- **Presets:** save different mixes and switch between them
- **Custom sounds:** add any audio file from your phone as a new sound

New in the Android version:

- **Several loops for each sound.** Tap the loop name under any sound to choose a different one:

  | Sound | Loops |
  |---|---|
  | Rain | Original, On the roof, Heavy, Distant |
  | Storm | Original, Indoors, Distant |
  | Wind | Original, Indoors, Gusty |
  | Waves | Original, Distant, Rough sea |
  | Stream | Original, Distant |
  | Birds | Original, Distant |
  | Summer Night | Original, Behind a window |
  | Train | Original, Inside the carriage |
  | Boat | Original, Below deck |
  | City | Original, Behind a window, Distant |
  | Coffee Shop | Original, Behind a window, Busy |
  | Fireplace | Original, Soft, Roaring |
  | Pink Noise | Original, Brown noise, Deep brown noise, Grey noise |
  | White Noise | Original, Seamless white, Blue noise, Violet noise |

  You can also add **your own loops** to any sound, built-in or custom. Each preset remembers which loop each sound uses.

- **Background playback.** Sounds keep playing with the screen off or the app closed. You can control playback from the notification, the lock screen, a Bluetooth device or headphone buttons.
- **Power saving mode.** Playback can stop on its own when the battery drops to a level you choose (5–50%) and the phone isn't charging. You get a notification when it does. If you start playing again while the battery is still low, it keeps playing until the phone has been charged above your chosen level. You can also make it stop when Android's own Battery Saver turns on.
- **Sleep timer.** The sound fades out gently and stops after 15 minutes to 3 hours.
- **Plays well with other audio.** By default it pauses for calls and other apps, and lowers its volume for navigation prompts. You can switch on *Play alongside other apps* to keep it running under music or podcasts. Playback pauses when you unplug your headphones, and you can turn that off too.
- **Foldables and tablets.** The layout adapts to the screen: one column on the cover screen of a Pixel Fold (tested on a Pixel 10 Pro Fold emulator profile), two on the inner screen, and three on wide landscape screens. On short landscape screens the player controls move into the top bar. Folding or unfolding doesn't interrupt playback or reset the screen.
- Material You design that follows your wallpaper colours and dark mode.

## Building from source

You need JDK 17 or newer (21 recommended) and the Android SDK with platform 37.2.

```bash
git clone https://github.com/fourteevee/blanket-android.git
cd blanket-android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # path to your Android SDK
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`.

For a signed release build, create a `keystore.properties` file in the project root. Don't commit it: it is already gitignored.

```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then run `./gradlew assembleRelease`.

### Regenerating the sound assets

The built-in loops in `app/src/main/assets/sounds/` are generated from Blanket's original recordings in `upstream/sounds/`:

```bash
python3 tools/make_assets.py   # needs ffmpeg (with libvorbis), rsvg-convert and numpy
```

The script keeps every loop seamless:

- **Filtered loops** ("Distant", "Behind a window" and so on) are rendered over two copies of the recording back to back, and only the second copy is kept. This carries the filter and echo state across the loop point, so there is no click.
- **"Heavy", "Busy" and similar loops** layer the recording with a copy of itself shifted by half its length.
- **Generated noises** are made in the frequency domain, so they repeat exactly.

## How it works

- Each active sound is a looping [Media3 ExoPlayer](https://developer.android.com/media/media3/exoplayer). Players exist only while sound is playing, so a paused Blanket holds no audio resources or wake locks.
- A `MediaSessionService` shows the whole mix to Android as a single playing item. That is what provides the media notification, lock screen controls and background playback.
- Power saving mode listens for battery changes only while something is playing.

## License

Blanket for Android is free software under the **GNU General Public License v3.0 or later**, the same license as the original Blanket. See [COPYING](COPYING).

Based on [Blanket](https://github.com/rafaelmardojai/blanket) © 2020 Rafael Mardojai CM and contributors. The sound icons and app logo come from the Blanket project.

### Sounds

The original recordings and their licenses are listed in [SOUNDS_LICENSING.md](SOUNDS_LICENSING.md). They are CC0, CC BY, CC BY-SA or public domain.

- **Derived loops** such as "Distant", "Behind a window", "Heavy" and "Inside the carriage" are edits of those recordings. Each one keeps the license of the recording it came from, and the same attribution applies.
- **Generated noises** (Seamless white, Blue, Violet, Brown, Deep brown, Grey) were synthesised by `tools/make_assets.py` and are dedicated to the public domain under CC0.

Credits are also shown in the app under *Settings → Sound credits*.
