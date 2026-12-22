# Block reference


## Events

| Block | Id | What it does |
|---|---|---|
| **When started** | `EVENT_START` | Starts a part. Every part that begins with this block runs when you press Run. |
| **When key pressed** | `WHEN_KEY` | Runs this part every time you press the key (while the script runs). |
| **When a player is near** *(advanced)* | `WHEN_PLAYER_NEAR` | Runs this part when another player comes closer than the distance. |
| **When health drops below** *(advanced)* | `WHEN_HEALTH_BELOW` | Runs this part when health falls below the threshold (20 = 10 hearts). |
| **Broadcast** *(advanced)* | `BROADCAST` | Starts every "When I receive" part with the same message. |
| **When I receive** *(advanced)* | `WHEN_RECEIVE` | Runs this part when a Broadcast block sends this message (as in Scratch). |
| **When inventory is full** | `WHEN_INVENTORY_FULL` | Runs this part as soon as the inventory has no free slot. E.g. go to a chest and unload. |

## Time

| Block | Id | What it does |
|---|---|---|
| **Wait** | `WAIT` | Pauses this part for the given time. |
| **Wait until** *(advanced)* | `WAIT_UNTIL` | Pauses this part until the condition in the slot is true. |
| **Wait random** *(advanced)* | `WAIT_RANDOM` | Waits a random time in the range so actions look more natural. |

## Keyboard

| Block | Id | What it does |
|---|---|---|
| **Tap key** | `KEY_TAP` | Presses and releases a key (one tick). |
| **Hold key** | `KEY_HOLD` | Holds a key down for the given time, then releases it. |
| **Press key** *(advanced)* | `KEY_PRESS` | Puts a key down and keeps going. Release it later with "Release key". |
| **Release key** *(advanced)* | `KEY_RELEASE` | Lets go of a key pressed with "Press key". |

## Mouse

| Block | Id | What it does |
|---|---|---|
| **Mouse click** | `MOUSE_CLICK` | Clicks a mouse button once. |

## Camera

| Block | Id | What it does |
|---|---|---|
| **Turn camera** *(advanced)* | `CAMERA_TURN` | Turns the view by the given angles. Positive yaw turns right, positive pitch looks down. |
| **Look at** | `CAMERA_LOOK` | Sets the view to an exact direction (as shown on the F3 screen). |
| **Look at point** *(advanced)* | `CAMERA_LOOK_AT` | Smoothly aims at world coordinates. The button below takes the block you are looking at. |

## Movement

| Block | Id | What it does |
|---|---|---|
| **Walk to point** | `GO_TO` | Walks to the point by itself: turns, walks, sneaks near the end for precision, jumps over obstacles. Gives up after the timeout and goes on. |

## Inventory

| Block | Id | What it does |
|---|---|---|
| **Select slot** | `SELECT_SLOT` | Selects hotbar slot 1–9. |
| **Take item to slot** | `TAKE_ITEM` | Moves an item from the inventory into a hotbar slot and selects it. Part of the name works: "pickaxe", "diamond_sword". |
| **Open nearest chest** | `OPEN_CONTAINER` | Turns to the nearest chest, barrel or shulker box in reach and opens it like a right click. |
| **Put into chest** | `DEPOSIT_ITEMS` | Moves items from the inventory into the open chest (like shift-click). Empty = everything. The hotbar can be kept. |
| **Take from chest** *(advanced)* | `WITHDRAW_ITEMS` | Takes items from the open chest. Empty = everything; the number of stacks can be limited. |
| **Close chest** | `CLOSE_CONTAINER` | Closes the open chest. |
| **Put into offhand** | `EQUIP_OFFHAND` | Moves an item (a shield by default) from the inventory into the offhand, like the F key in the inventory. Not instant: it waits a random human reaction time first. Does nothing if the item is already there. |

## World and mobs

| Block | Id | What it does |
|---|---|---|
| **Look at nearest** | `LOOK_AT_NEAREST` | Smoothly, like a person, aims at the nearest visible mob, player or chest. With "follow" it keeps looking for that long. On other servers aiming at mobs and players only works if the server allows it (always in single player). |
| **Hit nearest** | `ATTACK_NEAREST` | One fair hit: only a visible mob (never a player) in normal reach (up to 3 blocks), human turning speed, fully charged attack. On other servers only if the server allows it (always in single player). |

## Chat

| Block | Id | What it does |
|---|---|---|
| **Show text** | `SAY` | Shows text above the hotbar. Only you see it - other players do not. To write to everyone use "Send to chat". |
| **When chat says** | `WHEN_CHAT` | Runs this part when a chat or private message contains this text. Empty = any message. Your own messages do not count. |
| **Send to chat** *(advanced)* | `SEND_CHAT` | Sends a chat message as you. Text starting with "/" runs as a command (e.g. /msg Name hi). |

## Control

| Block | Id | What it does |
|---|---|---|
| **Repeat** | `REPEAT` | Runs the blocks inside the given number of times. |
| **Stop script** *(advanced)* | `STOP` | Stops the whole script and releases all keys. |
| **If** | `IF` | Runs the blocks inside only if the condition is true. Drag a condition from Conditions into the slot. |
| **If … else** *(advanced)* | `IF_ELSE` | Top blocks run if the condition in the slot is true, bottom ones (after "else") if not. |
| **Repeat until** *(advanced)* | `REPEAT_UNTIL` | Repeats the blocks inside until the condition in the slot is true. |

## Conditions

| Block | Id | What it does |
|---|---|---|
| **on ground** | `COND_ON_GROUND` | True while standing on the ground. |
| **in water** | `COND_IN_WATER` | True while in water. |
| **sneaking** | `COND_SNEAKING` | True while sneaking. |
| **health below** | `COND_HEALTH_BELOW` | True when health is below the threshold (20 = 10 hearts). |
| **food below** | `COND_FOOD_BELOW` | True when food is below the threshold (20 = full). |
| **holding** | `COND_HOLDING` | True when the main hand holds this item. Part of the name works: "pickaxe". |
| **has item** | `COND_HAS_ITEM` | True when the item is anywhere in the inventory. |
| **looking at block** | `COND_LOOKING_AT` | True when the crosshair is on this block. Part of the name works: "log". |
| **player near** *(advanced)* | `COND_PLAYER_NEAR` | True when another player is closer than this many blocks. |
| **key down** *(advanced)* | `COND_KEY_DOWN` | True while you hold this key. |
| **chance** *(advanced)* | `COND_CHANCE` | Randomly true with this probability, for natural behaviour. |
| **and** *(advanced)* | `AND` | True when both conditions are true. |
| **or** *(advanced)* | `OR` | True when at least one condition is true. |
| **not** *(advanced)* | `NOT` | True when the condition in the slot is false. |
| **inventory full** | `COND_INVENTORY_FULL` | True when no inventory slot is free. |
| **free slots below** *(advanced)* | `COND_FREE_SLOTS_BELOW` | True when fewer slots than this are empty, to unload early. |
| **chest open** *(advanced)* | `COND_CONTAINER_OPEN` | True while a chest, barrel or shulker box is open. |
| **mob near** | `COND_MOB_NEAR` | True when a visible mob of this kind is near. |
| **offhand holds** *(advanced)* | `COND_OFFHAND` | True when the offhand holds this item. |
