# Zenta — a music player

A panorama music player in the Metro tradition: five pivots
(quickplay · discover · collection · channels · people), huge lowercase
type bleeding off the edge, hearts, Smart DJ, MixView, and an accent
that follows the artwork with signature magenta as identity.

## Status

0.1.0-alpha.8 is a library-sync fix build on the account and
collection build. Google sign-in
lives in the people pivot: a WebView on the real
accounts.google.com page, where the user types their own
credentials into Google's page — Zenta never sees them. The
session cookie bundle is encrypted at rest with AES-GCM under an
Android Keystore key, attached to YouTube requests by InnerTubeX,
never logged or shown in diagnostics, and wiped on sign-out along
with the synced library snapshot. Anonymous mode remains
first-class: the app is fully usable signed out. If Google
refuses the WebView, an advanced fallback in the people pivot
accepts a pasted YouTube Music session cookie (validated for
SAPISID auth, masked on entry, stored through the same
encrypted path, never shown again). The top bar sits clear of
the camera cutout, and accent choice lives in the people pivot.

Library sync is read-only in this build. Liked songs, library
artists, liked albums, liked playlists and uploaded songs sync
into collection (artists · albums · songs · playlists · hearts ·
genres) and are cached in Room for offline browsing, with the
exported schema committed under app/schemas. Only a fetch that
paginates to the end may replace a saved section, so a dropped
connection cannot shrink the library; the collection header says
when the library last synced, or that sync failed. Local pins,
adds and hearts merge with the synced library without duplicates
or loss and survive sign-out. Hearts made here queue as pending
votes in Room, ready for writeback — but nothing is written back
to the account yet. Hearts writeback and playlist editing are
the next build.

The shell is full-screen immersive: status and navigation bars
hidden, swipe from the edge summons them transiently, and an
in-app clock and battery indicator sit in the top bar. Signature
magenta is the accent default for new installs (an existing
choice is respected), the wordmark dot follows the adaptive
accent, tapping a song pops the mini-player rather than the full
now-playing card (pinned quickplay tiles open full), and the
mini-player sits lower now the navigation bar is hidden. Timed
lyrics come from YouTube Music with an LRCLIB synced fallback,
the lit line follows real timestamps, and plain lyrics are
labelled not timed. Charts show real chart songs: signed in from
the charts page itself, signed out through the chart playlist it
carries, labelled with its title.

Zenta still ships with no music of its own. Discover searches
YouTube Music with debounced suggestions and grouped results;
new releases, charts and moods are real browse data; artist,
album and playlist pages show top songs, albums, related artists
and full tracklists. Playback is unchanged: streaming through
InnerTubeX, a Media3 MediaSessionService with background
playback, media notification, lock-screen controls, queue with
next/previous, shuffle and repeat, bounded recovery, next-track
pre-cache, and a diagnostics screen (people pivot) that names
the engine, client profile and last failure class — never
credentials. Badges match the current accent and only claim
what is true.

Honest limits of this build:

- Sync is read-only. Hearts, library adds and playlist edits do
  not write back to YouTube Music yet; heart votes queue locally
  for the writeback build.
- Smart DJ, daily mixes, radio and podcasts are not built yet;
  channels says so instead of dressing sample content as real.
  Achievements are counting from real plays, hearts and pins.
- Zenta is an unofficial client. It uses YouTube's undocumented
  InnerTube API through InnerTubeX (pinned v0.14.0, GPL-3.0);
  Google can change that API at any time and playback or browse
  may break until a fix build ships. Using unofficial clients
  may violate YouTube's Terms of Service, and the account risk
  of signing in is the user's to accept knowingly.

- Package: `app.zenta`
- Minimum Android: 10 (API 29)
- Type: Selawik (SIL OFL 1.1, see `docs/SELAWIK-LICENSE.txt`), bundled unmodified
- Licence: GPL-3.0

Zenta is an independent project, not affiliated with or endorsed by
Microsoft or Google.
