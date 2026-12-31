# Zenta — a music player

A panorama music player in the Metro tradition: five pivots
(quickplay · collection · discover · channels · people), huge lowercase
type bleeding off the edge, hearts, Smart DJ, MixView, and an accent
that follows the artwork with signature magenta as identity.

## Status

0.1.0-alpha.3 is the first real-playback build. The six seed tracks
(Days N Daze, The Taxpayers, Mischief Brew and Apes of the State) are
resolved anonymously at runtime through InnerTubeX search, so tapping
any track, tile or row plays the real song with real YouTube Music
artwork, a real adaptive accent, real position and duration, and real
plain lyrics when they exist. Playback runs in a Media3
MediaSessionService: background playback, media notification,
lock-screen controls, audio focus, queue with next/previous, shuffle
and repeat, and seek. Recovery is bounded (stream renewal on
rejection with client-profile exclusion, network backoff, capped
auto-skip, terminal error with retry), the next track is pre-resolved
and pre-cached into a 256 MB playback cache, and a diagnostics screen
(people pivot → playback diagnostics) names the engine, client
profile and last failure class.

Honest limits of this build:

- Anonymous only. There is no sign-in, no account and no library yet;
  hearts are stored locally on the device.
- The shelves are still sample dressing. Discover search, channels,
  collection artists/albums/genres, quickplay pins/history and the
  people music card show sample content until their builds land;
  everything tappable plays one of the six real seed songs.
- Zenta is an unofficial client. It uses YouTube's undocumented
  InnerTube API through InnerTubeX (pinned v0.14.0, GPL-3.0); Google
  can change that API at any time and playback may break until a fix
  build ships. Using unofficial clients may violate YouTube's Terms
  of Service.

- Package: `app.zenta`
- Minimum Android: 10 (API 29)
- Type: Selawik (SIL OFL 1.1, see `docs/SELAWIK-LICENSE.txt`), bundled unmodified
- Licence: GPL-3.0

Zenta is an independent project, not affiliated with or endorsed by
Microsoft or Google.
