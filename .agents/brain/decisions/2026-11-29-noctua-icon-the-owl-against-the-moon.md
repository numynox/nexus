# ADR: Noctua's icon, the owl against the moon

**Date:** 2026-11-29
**Status:** Accepted

## Context
Noctua had three different owls. The launcher showed a white Material Design
glyph on navy. The web icons and the in-app logo showed an illustrated owl in
a picture file. The end of the feed showed the scene's own owl. With the
owl's year (`2026-11-29-the-owls-year.md`), the scene's owl became the app's
character, and the wish was for the icon to match it. Proposals for a full
owl on its branch, and eight face crops, were reviewed. "Moon face" was
chosen, on one condition: the owl must be cut by the icon's edge, with no
strip of sky showing below it.

## Decision
- **One drawing everywhere:** the scene's owl, head and shoulders, with its
  paths unchanged. It sits in front of a full pale moon on the navy night sky
  (the launcher's old gradient), with two craters and three stars.
- **The owl's body runs past the icon's bottom edge.** It continues to the
  edge of the full 108 dp adaptive layer, so whichever mask the launcher
  applies cuts the owl.
- **The moon is centred on the icon**, so it is concentric with every round
  crop of it: the launcher's mask, the splash, the round logo and the
  favicon.
- **The face stays inside the adaptive icon's safe zone**, so round, squircle
  and square masks all keep the ear tufts.
- **Where each version is used:**
  - Android launcher: the sky and moon are the background layer, the owl is
    the foreground layer.
  - Themed (monochrome) icon: the owl's outline with its eyes cut out.
  - Splash screen and in-app logo (`ic_splash`, `noctua_logo`): the whole
    icon, round.
  - Web: `noctua.png` (sidebar, sign-in, landing page) is the round icon. The
    browser tab icon is `favicon.svg`, the round icon without stars or
    craters, with the PNG and ICO kept as fallbacks. The installed web app and
    Apple touch icons are the square, full-bleed icon.
- **The icon is static.** It does not follow the seasons, so a switching
  launcher icon can never misbehave.

## Consequences
- `app/noctua/public/favicon.svg` is the drawing's source on the web; the
  Android vectors hold the same paths. A change to the owl's shape in the
  scene does not reach the icon by itself; redraw both.
- The PNGs are renders of that SVG: re-render them after a change.
