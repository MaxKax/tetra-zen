# Credits

Tetra Zen is released under [GPL-3.0](LICENSE). The lesson texts and pictures are original.

- Rules: the common modern standard, see [Hard Drop](https://harddrop.com/wiki/SRS)
- Openers: setups checked against [four.lol](https://four.lol) and [Hard Drop](https://harddrop.com/wiki/Opener)
- Font: [Exo 2](https://github.com/googlefonts/Exo-2.0) by The Exo 2 Project Authors ([SIL Open Font License 1.1](app/assets/fonts/exo2-OFL.txt))
- Idea for the TETR.IO import: [tetracer](https://github.com/lincot/tetracer)

## Triangle.js

The TETR.IO import (`TetrioGame.java`) is based on [Triangle.js](https://github.com/halp1/triangle) by halp:

> Copyright (c) 2026 halp
>
> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:
>
> The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
>
> THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Music

All tracks are [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (public domain), as stated on the linked pages when they were downloaded on 2026-12-29.

| Track | By | File in `app/res/raw` |
|---|---|---|
| [First Light Particles](https://opengameart.org/content/first-light-particles-%E2%80%93-cc0-atmospheric-pianoambient-track) | Yoiyami | `music_first_light_particles.ogg` |
| [Starfield Romance](https://opengameart.org/content/starfield-romance-%E2%80%93-cc0-ambient-emotional-space-theme-yoiyami-blue-series-%E2%80%93-no3) | Yoiyami | `music_starfield_romance.ogg` |
| [The Budding of Consciousness](https://opengameart.org/content/the-budding-of-consciousness-%E2%80%93-cc0-ambient-minimalist-theme-yoiyami-blue-series-%E2%80%93-no4) | Yoiyami | `music_budding_of_consciousness.ogg` |
| [Yoiyami Core Theme](https://opengameart.org/content/yoiyami-core-theme-%E2%80%93-deep-blue-ambient-piano) | Yoiyami | `music_yoiyami_core_theme.ogg` |
| [Sunset Plains](https://opengameart.org/content/sunset-plains) | Yoiyami | `music_sunset_plains.ogg` |
| [Blue Moon Beach (alternate version)](https://opengameart.org/content/blue-moon-beach) | Tsorthan Grove | `music_blue_moon_beach.ogg` |
| [Beginning 4](https://opengameart.org/content/title-screens-beginnings-collection) | Holizna | `music_beginning_4.ogg` |
| [Beginning 5](https://opengameart.org/content/title-screens-beginnings-collection) | Holizna | `music_beginning_5.ogg` |
| [Beginning 7](https://opengameart.org/content/title-screens-beginnings-collection) | Holizna | `music_beginning_7.ogg` |
| [Harmony in the Mists](https://opengameart.org/content/harmony-in-the-mists) | Tsorthan Grove | `music_harmony_in_the_mists.ogg` |
| [Daydream (version without rain)](https://opengameart.org/content/daydream-0) | Tsorthan Grove | `music_daydream.ogg` |
| [Vaporware](https://opengameart.org/content/calm-piano-1-vaporware) | cynicmusic | `music_vaporware.ogg` |
| [Lifewave 2k](https://opengameart.org/content/calm-ambient-3-lifewave-2k) | cynicmusic | `music_lifewave.ogg` |
| [Another August](https://opengameart.org/content/another-august) | cynicmusic | `music_another_august.ogg` |
| [Bluebonnet](https://opengameart.org/content/bluebonnet) | Kistol | `music_bluebonnet.ogg` |
| [Catmint](https://opengameart.org/content/catmint) | Kistol | `music_catmint.ogg` |
| [Forget-me-not](https://opengameart.org/content/forget-me-not) | Kistol | `music_forget_me_not.ogg` |
| [Beginning 3](https://opengameart.org/content/title-screens-beginnings-collection) | Holizna | `music_beginning_3.ogg` |
| [Beginning 6](https://opengameart.org/content/title-screens-beginnings-collection) | Holizna | `music_beginning_6.ogg` |

Only the silence at both ends was trimmed and the loudness matched (`scripts/convert_music.sh`).

## Sounds

The click and the glass tone are `click_003` and `glass_001` from [Interface Sounds](https://opengameart.org/content/interface-sounds) by [Kenney](https://kenney.nl), also CC0. `scripts/make_sounds.py` turns them into the sounds of the app.
