# Zenta — a music player

A panorama music player in the Metro tradition: five pivots
(quickplay · discover · collection · channels · people), huge lowercase
type bleeding off the edge, hearts, Smart DJ, MixView, and an accent
that follows the artwork with signature magenta as identity.

## Status

0.1.0-alpha.5 is a fix build for the alpha.4 discover build. Zenta ships with no music of its
own: the alpha.3 seed tracks are gone, and every song, artist, album
and playlist comes from the user's own search. Discover searches
YouTube Music anonymously with debounced suggestions and grouped
results (songs, artists, albums, playlists); new releases come from
the real home browse shelf, charts from the real charts browse, and
mood chips open real mood and genre pages. Artist, album and playlist
pages show top songs, albums, related artists and full tracklists;
tapping a song plays it in its list's queue context, and playing an
album or playlist queues the whole thing. Pinning any song, artist,
album or playlist puts it on quickplay; adding it keeps it in
collection, stored locally on the device with hearts and real play
history. Quickplay, collection and people show only the user's own
pins, adds, plays, hearts and counts, with honest empty states until
there is something to show. Channels keeps its structure and says
plainly that Smart DJ, mixes and podcasts arrive in later builds;
pinned playlists already live there as channels.

Playback is unchanged from alpha.3: anonymous streaming through
InnerTubeX, a Media3 MediaSessionService with background playback,
media notification, lock-screen controls, audio focus, queue with
next/previous, shuffle and repeat, and seek. Recovery is bounded
(stream renewal on rejection with client-profile exclusion, network
backoff, capped auto-skip, terminal error with retry), the next track
is pre-resolved and pre-cached into a 256 MB playback cache, and a
diagnostics screen (people pivot → playback diagnostics) names the
engine, client profile and last failure class. Badges match the
current accent and only claim what is true: playing means playing,
new means a real new-release shelf.

Honest limits of this build:

- Anonymous only. There is no sign-in or account yet; pins,
  collection, hearts and history are local to the device. Library
  sync arrives with the account phase.
- Smart DJ, daily mixes, radio and podcasts are not built yet;
  channels says so instead of dressing sample content as real.
  Achievements are counting from real plays, hearts and pins, and
  the badges arrive in the people phase.
- Zenta is an unofficial client. It uses YouTube's undocumented
  InnerTube API through InnerTubeX (pinned v0.14.0, GPL-3.0); Google
  can change that API at any time and playback or browse may break
  until a fix build ships. Using unofficial clients may violate
  YouTube's Terms of Service.

- Package: `app.zenta`
- Minimum Android: 10 (API 29)
- Type: Selawik (SIL OFL 1.1, see `docs/SELAWIK-LICENSE.txt`), bundled unmodified
- Licence: GPL-3.0

Zenta is an independent project, not affiliated with or endorsed by
Microsoft or Google.
