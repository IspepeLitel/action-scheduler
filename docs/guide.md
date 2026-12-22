# Writing scripts

## Your first script in a minute

1. Join a world and press **F6** to open the editor.
2. Drag **When started** from **Events** onto the canvas.
3. Drag **Hold key** from **Keyboard** below it. On the right pick the key `W` and 2 seconds.
4. Add **Show text** with the text `Arrived!`.
5. Press **F7**: the player walks forward for 2 s and shows the text. F7 again stops.

Save with **Ctrl+S** or the button in the top bar. Scripts live in `config/action-scheduler/scripts`.

## How a script works

- A script is made of **parts**; each part starts with a hat block (*When started*, *When key pressed*, *When inventory is full*…).
- All *When started* parts run **at the same time**.
- **Repeat** (script settings, shown when nothing is selected): `allparts` — when every part has finished the script
  starts again; the repeat count, 0 = forever.
- **If**, **Wait until** and **Repeat until** have a hexagonal slot for a **condition** from **Conditions**.
  Combine conditions with **and / or / not**.

## Recording your actions (F8)

1. Stand where you want to start and press **F8**. Recording starts after a countdown.
2. Do what you need: walk, place and break blocks, turn the camera.
3. Press **F8** again — the recording becomes blocks.

Tips:
- **Stop for half a second** between stretches of walking: checkpoints are stored there and playback walks back to
  them, so errors do not add up.
- Click blocks calmly: on playback the camera first aims exactly at the point you clicked.
- What is recorded (keys, mouse, camera, returning to the start spot) is set in the script settings.

## Items, blocks and mobs

| What | Example | Finds |
|---|---|---|
| Id | `minecraft:cobblestone` or `cobblestone` | exactly cobblestone |
| Part of an id | `pickaxe` | any pickaxe |
| Tag | `#minecraft:logs` | logs of any tree |

Ids and tags are the same in every game language. Don't remember the id? Use **Pick from list…** — icons and search by name.

Mobs: `hostile`, `animal`, `player`, `any`, or an id: `zombie`, `#minecraft:undead`.

## Examples

### Unload into a chest when the inventory is nearly full

```
When started
Repeat forever
    If <free slots < 2> then
        Open nearest chest
        Put [all] into chest        (the hotbar is kept)
        Close chest
    Wait 1 s
```

### A fair mob farm

```
When started
Repeat forever
    If <[hostile] within 3> then
        Hit nearest: hostile
    Wait 0.1 s
```

### Answer a chat message

```
When chat says "hello"
Wait random 1–2 s
Send to chat "Hi! I'm at the farm, back soon"
```

## Sharing

Send a file from `config/action-scheduler/scripts` to a friend; they drop the `.json` onto the game window.
