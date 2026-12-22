# For server admins

Action Scheduler is a **client-side** mod. It only presses the player's own keys and moves the player's own
camera, at a human pace. It has no path finding, no flying, no x-ray and no instant reactions.

## What it can do

| Area | Limits |
|---|---|
| Combat (*Hit nearest mob*) | only a mob the player can see, within 3 blocks, crosshair on the mob, attack fully charged, camera turn ≤ 12°/tick, one hit per block |
| Aiming (*Look at nearest*) | visible targets only, same turn speed |
| Chests | only within 5 blocks and visible; one shift-click per 2 ticks |
| Movement (*Walk to point*) | straight line only, walking/sneaking/jumping like a player |
| Reactions | world triggers start after a random 0.3–0.6 s; health checks see the health of 0.3 s ago |
| Chat | at most one message per second |

## Opt-in features: aim assist and combat

Following Modrinth's content rules, **aim assist** (*Look at nearest*) and **automated combat** (*Hit nearest mob*)
are **opt-in**. They work in single player and on the player's own LAN world, but on any other server they are
skipped unless the server allows them. *Hit nearest mob* never targets players — there is no automated PvP.

## The policy message

Send a plugin message on the channel **`action_scheduler:policy`** after the player joins. The payload is plain
UTF-8 text with a comma separated list:

- `+combat`, `+aim` — **allow** an opt-in feature;
- a plain name — **turn a feature off**.

An empty message resets to the defaults (opt-in features off, everything else on). The policy is forgotten when the
player leaves.

| Feature | Default on servers | Blocks |
|---|---|---|
| `combat` | **off**, allow with `+combat` | Hit nearest mob |
| `aim` | **off**, allow with `+aim` | Look at nearest |
| `scripts` | on | everything – `scripts` stops running scripts at once |
| `containers` | on | Open / put / take / close chest, Take item to slot |
| `inventory` | on | Put item into offhand |
| `movement` | on | Walk to point |
| `chat` | on | Send to chat |

### Paper / Spigot example

```java
// onEnable
getServer().getMessenger().registerOutgoingPluginChannel(this, "action_scheduler:policy");

// PlayerJoinEvent: allow mob farming, but no chat messages from scripts
player.sendPluginMessage(this, "action_scheduler:policy", "+combat,+aim,chat".getBytes(StandardCharsets.UTF_8));
```

When a block is skipped the player sees a short notice, e.g. *"Hit nearest mob" only works on a server that allows it*.
