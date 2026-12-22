# Action Scheduler

![Action Scheduler — Scratch-style visual scripting for Minecraft](docs/images/banner-en.png)

**Scratch-style visual programming inside Minecraft.** Build scripts from blocks, record your own actions as blocks
and play them back. A client-side mod for **Fabric, Minecraft 1.21.11**.

[Русский](README.ru.md) · [Block reference](docs/blocks.md) · [Writing scripts](docs/guide.md) · [For server admins](docs/server-admins.md) · [Building](docs/building.md) · [Changelog](CHANGELOG.md)

![The editor](docs/images/en-script.png)

## Features

- **Editor on F6** — block palette on the left, an infinite canvas with zoom and pan, block settings on the right.
  Dark theme, undo/redo, copy/paste, multi-select, Scratch-style snapping.
- **55 blocks in folders**: events, time, keyboard, mouse, camera, movement, inventory, world and mobs, chat,
  control (if / else / repeat), hexagonal conditions with and / or / not.
  **Simple** mode hides the advanced blocks — handy for beginners and kids.
- **Recording (F8)** — your keys, clicks and camera turns become blocks. On playback the player walks back to
  checkpoints and aims exactly at the clicked blocks, so small errors do not add up over repeats.
- **Triggers**: start, key press, player near, health, inventory full, chat message (or private message only), broadcasts between parts.
- **Items by id and tag** (`cobblestone`, `#minecraft:logs`) — independent of the game language, plus a picker with icons and search.
- **Chests**: open nearest, put items, take items, close. **Mobs**: look at nearest, hit nearest.
- **Scripts** live in `config/action-scheduler/scripts`. Name them and share them: drop a friend's `.json` onto the game window.
- Mod Menu's **Configure** button opens the editor.

## Languages

35 languages: English, Russian, Ukrainian, Belarusian, French, German, Spanish, Portuguese (Brazil and Portugal), Italian, Dutch, Polish, Czech, Slovak, Hungarian, Romanian, Bulgarian, Greek, Croatian, Serbian, Slovenian, Lithuanian, Latvian, Estonian, Finnish, Swedish, Danish, Norwegian, Turkish, Japanese, Korean, Chinese (Simplified and Traditional), Indonesian and Vietnamese. All but English and Russian are machine-translated — corrections are very welcome
(`src/main/resources/assets/action_scheduler/lang`).

## Fair play

The mod only does what a player could do by hand, at a human pace:

- hits only a visible **mob — never a player** — within 3 blocks, with a fully charged attack, turning at most 12° per tick;
- **aim assist and combat are opt-in**: in single player they just work, on any other server only when the server allows them;
- reactions to the world (health, player near, inventory, chat) come after a random 0.3–0.6 s;
- no path finding, no flying, no x-ray; chests only when close and visible;
- **servers can allow the opt-in features and turn any other feature, or the whole mod, off** — see [For server admins](docs/server-admins.md).

Many servers forbid AFK farming whatever mods you use — respect the server's rules.

## Keys

| Key | Action |
|---|---|
| F6 | Open / close the editor |
| F7 | Run / stop the script |
| F8 | Start / stop recording |
| Ctrl+Z / Ctrl+Y | Undo / redo |
| Ctrl+C / Ctrl+V / Ctrl+D | Copy / paste / duplicate |
| Delete | Delete the selection |
| Mouse wheel / right-drag | Zoom / pan |

Rebind them in Options → Controls → Action Scheduler.

## Install

1. Install [Fabric Loader](https://fabricmc.net/) for 1.21.11 and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Put `action-scheduler-x.y.z.jar` into `mods`.
3. Optional: [Mod Menu](https://modrinth.com/mod/modmenu).

## About development

Idea, design, requirements and testing by **Ispepelitel** ([TikTok](https://www.tiktok.com/@ispepelitel)).
The code was written with the help of AI (Claude, by Anthropic).

## License

[GPL-3.0](LICENSE). You may change and share it; changed versions must stay open under GPL-3.0 too.
