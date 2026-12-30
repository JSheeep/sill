![Sill](banner.png)

# Sill

A quiet launcher for Google TV. Press Home and a slim bar slides up over whatever you're watching, instead of taking you away from it.

- Switch apps, and see what each one is playing
- Playback controls, sleep timer and spare remote buttons
- A home page with full-screen pictures from your apps, and the weather
- No ads, no accounts

Made for the onn 4K Pro on Android 14. Other Google TV boxes haven't been tried.

## Install

The first install needs a Windows PC and wireless debugging turned on in the TV's developer options.

1. Download the newest file from [`releases`](releases) and rename it `clean-launcher.apk`.
2. Put it in one folder with the two files from [`setup`](setup).
3. Run `clean-launcher.bat` and press **1**.

After that it updates from the TV: Settings > **Update Sill**.

## What it can see

It uses Android's accessibility access to catch the Home button and to know which app is open, and notification access to read what is playing. It doesn't read what is on screen. It goes online for artwork, for updates from this page when you ask, and for the weather from [Open-Meteo](https://open-meteo.com) if you enter a zip code.

## Build

`./build.sh` on Ubuntu with the packages named at the top of that file. The first build makes its own signing key, so your copy can't update one installed from here.

The font is Hanken Grotesk, under the license in `assets`.
