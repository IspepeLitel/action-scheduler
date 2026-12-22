# Changelog

## 0.5.3
- The editor now fits any window and GUI scale: with a big GUI scale (for example *Auto* on 1920×1080) or a
  small window it is drawn smaller instead of squeezing the canvas to nothing. The font stays sharp.
- Fixed "Format error" instead of text on the *chance N%* block and the probability field (all languages).
- 8 new languages: Ukrainian, French, Italian, Dutch, Czech, Slovak, Romanian, Hungarian
  (machine-translated — corrections are welcome).
- Client game tests run in a real game again (drag and drop, Ctrl shortcuts) and can make the documentation screenshots.

## 0.5.2
- Modrinth rules: **aim assist and combat are opt-in** on servers (always on in single player / your own LAN world);
  servers allow them with `+aim`, `+combat` on the `action_scheduler:policy` channel.
- *Hit nearest mob* never targets players (no automated PvP).

## 0.5.1
- New: **Put item into offhand** (shield by default) with a random human reaction time (0.3–0.7 s, never under 0.2 s).
- New condition: **offhand holds …**.
- Fair play: world triggers (health, player near, inventory full, chat) start after a random 0.3–0.6 s;
  health conditions see the health of 0.3 s ago. No instant reactions such as an auto totem.
- "Say" is now **Show text** – only you see it; "Send to chat" writes to everyone.

## 0.5.0
- Recording drift fix: checkpoints after every stop, exact aim at clicked blocks before every click.
- Inventory: *When inventory is full*, *inventory full*, *free slots below N*.
- Chests: open nearest, put items (keep the hotbar), take items (limit by stacks), close.
- World: look at nearest mob / player / chest (and follow it), hit nearest mob (fair-play limits).
- Items, blocks and mobs by id or tag (`#minecraft:logs`), *Pick from list…* window with icons and search.
- Palette folders with an *Advanced* sub-folder and a *Simple* mode.
- Servers can turn features off via the `action_scheduler:policy` channel.

## 0.4.x
- Conditions as Scratch hexagon blocks with and / or / not, plugged into If / Wait until / Repeat until.
- *When chat says* (public or private only), *Send to chat* (commands with `/`), *Walk to point*.
- Recordings start by walking back to the start spot.
- Mod Menu *Configure* button.

## 0.3.0
- If / If-else / Repeat until / Wait until, event hats (key, player near, health, broadcast).
- Look at point, inventory blocks, Show text, Broadcast, Wait random.
- Script names, rename, open folder, drag-and-drop import.

## 0.2.0
- Recording of keys, mouse and camera into blocks; undo/redo; copy/paste; scripts panel.

## 0.1.0
- First version: visual editor (F6), blocks, run (F7).
