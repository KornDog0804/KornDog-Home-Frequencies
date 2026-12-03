# KornDog Home Frequencies (Android phone + Android/Google TV)

Package `com.korndog.homefrequencies`. A full-screen shell around the website radio at
`https://korndogrecords.com/rac-radio.html?app=1`, so the playback engine, stations, shuffle, no-repeat queue and the 157
sayings are exactly the ones on the site. Changing the site changes the app. The work radio is a separate page and is untouched.

## What the app adds
- TV launcher icon + banner, D-pad friendly, remote media keys.
- Immersive full screen. Screen stays on only while music is playing.
- Rotation never restarts the app or the music.
- Back: leaves the player, then the app. After YouTube sign-in, Back returns to the radio.
- Remembers the last station (and a TV resumes it on launch).

## Signing (no secrets to set up)
The signing key lives in `signing/homefreq.keystore` in this repo and the workflow uses it on every build, so every
build has the same identity and installs over the last one. Trade-off: the repo is public, so the key is too. That is
fine for a personal sideloaded app, but only install this app from your own Downloader link.

## Downloader link (never changes)
`https://github.com/<owner>/<repo>/releases/download/latest/KornDogHomeFrequencies.apk`
Make an AFTVnews Downloader short code for that link once; later builds replace the file behind it.

## Build rules
- `versionCode` = the GitHub run number, so each build installs over the last one.
- Same keystore every build, so Android accepts updates.
