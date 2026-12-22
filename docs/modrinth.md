![Action Scheduler — Scratch-style visual scripting for Minecraft](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/banner-en.png)

**Action Scheduler** turns Minecraft into a Scratch-like playground. Snap colourful blocks together — *when I press R → open the nearest chest → put the loot in → close it* — press **F7**, and your character does it. No code, no commands, no setup.

🇷🇺 *Описание на русском — в конце страницы.*

## ✨ What you can do

![A real script in the editor](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-script.png)

- 🧩 **A block editor on F6** — palette on the left, an endless canvas with zoom and pan, block settings on the right. Undo / redo, copy / paste, multi-select and Scratch-style snapping.
- 📚 **55 blocks in 11 folders** — events, time, keyboard, mouse, camera, movement, inventory, world and mobs, chat, control (if / else / repeat) and conditions.
- 🔷 **Real conditions** — hexagonal *and / or / not* blocks that fit into *if*, *repeat until* and *wait until*.
- 🎬 **Recording on F8** — just play: your keys, clicks and camera turns become blocks you can edit and replay. Checkpoints keep long replays from drifting.
- ⚡ **Triggers** — when started, when a key is pressed, when health drops, when a player comes near, when the inventory is full, when someone writes in chat (or in a private message).
- 📦 **Chests and items** — open the nearest chest, put items in, take items out by id or tag (`#minecraft:logs`), put a shield into the offhand.
- 🗡️ **Mobs** — look at the nearest mob, hit the nearest hostile mob — slowly and fairly, never players.
- 🧒 **Simple mode** — only the basic blocks, perfect for beginners and kids.
- 💾 **Script library** — name your scripts and keep as many as you like. Share them: drop a friend's `.json` file onto the game window.
- 🌍 **35 languages** — English, Russian, Ukrainian, Belarusian, French, German, Spanish, Portuguese (Brazil and Portugal), Italian, Dutch, Polish, Czech, Slovak, Hungarian, Romanian, Bulgarian, Greek, Croatian, Serbian, Slovenian, Lithuanian, Latvian, Estonian, Finnish, Swedish, Danish, Norwegian, Turkish, Japanese, Korean, Chinese (Simplified and Traditional), Indonesian and Vietnamese (all but English and Russian machine-translated — corrections are very welcome).

![All blocks and the Simple mode](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-palette-modes.png)

![Conditions with and / or](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-conditions.png)

### Pick items without typing ids

![Item picker with icons](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-picker.png) ![Search by tag](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-tags.png)

### Your scripts, always at hand

![Script library](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-library.png)

### Press F7 — and it plays

![A script running in the world](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-in-game.png)

## 🤝 Fair play by design

The mod only does what a player could do by hand, at a human pace:

- reactions to the world (health, a player nearby, a full inventory, chat) come after a random 0.3–0.6 s;
- **aim assist and combat work in single player; on a server only if the server allows them**;
- it hits only a visible **mob — never a player** — within 3 blocks, with a fully charged attack, turning at most 12° per tick;
- no path finding, no flying, no x-ray; chests only when they are close and visible;
- servers can switch any feature — or the whole mod — off.

Many servers forbid AFK farming whatever mods you use. Please follow your server's rules.

## ⌨️ Keys

| Key | What it does |
|---|---|
| **F6** | Open / close the editor |
| **F7** | Run / stop the script |
| **F8** | Start / stop recording |
| Ctrl+Z / Ctrl+Y | Undo / redo |
| Ctrl+C / Ctrl+V / Ctrl+D | Copy / paste / duplicate |
| Mouse wheel / right-drag | Zoom / pan |

You can change every key in *Options → Controls → Action Scheduler*.

## 📥 Installation

1. Install [Fabric Loader](https://fabricmc.net/) for Minecraft 1.21.11 and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Put the mod into your `mods` folder.
3. Optional: [Mod Menu](https://modrinth.com/mod/modmenu) — its *Configure* button opens the editor.

## 🛠️ For server owners

Nothing to install on the server. Aim assist and combat stay off on your server until you allow them, and you can switch off any other feature with one plugin message on the `action_scheduler:policy` channel — see the [guide for server admins](https://github.com/IspepeLitel/action-scheduler/blob/main/docs/server-admins.md).

## ❓ Questions

**Is it a cheat?** No. It repeats what you could do by hand, at a human pace, and fights only mobs. Combat and aim assist work on a server only when the server allows them.

**Does it work on servers?** Yes, it is client-side only. Check the server's rules about macros first.

**Is it for kids?** That's the idea: colourful blocks, Simple mode, items picked from a list with icons.

**Where are my scripts?** In `config/action-scheduler/scripts` — or press *Scripts → Open folder* in the editor.

## 👤 About

Idea, design and testing by **Ispepelitel** ([TikTok](https://www.tiktok.com/@ispepelitel)). The code was written with the help of AI (Claude by Anthropic).
Source code and documentation: [GitHub](https://github.com/IspepeLitel/action-scheduler) · License: GPL-3.0.

---

## 🇷🇺 На русском

![Action Scheduler — программирование блоками прямо в Minecraft](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/banner-ru.png)

**Action Scheduler** превращает Minecraft в площадку в стиле Scratch. Соберите цветные блоки — *когда нажата R → открыть ближайший сундук → сложить добычу → закрыть* — нажмите **F7**, и персонаж всё сделает сам. Без кода, команд и настройки.

![Настоящий сценарий в редакторе](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-script.png)

- 🧩 **Редактор блоков на F6** — палитра слева, бесконечное поле с масштабом и прокруткой, настройки блока справа. Отмена и повтор, копирование, выделение нескольких блоков, прилипание как в Scratch.
- 📚 **55 блоков в 11 папках** — события, время, клавиатура, мышь, камера, движение, инвентарь, мир и мобы, общение, управление (если / иначе / повторять) и условия.
- 🔷 **Настоящие условия** — шестиугольные блоки *и / или / не*, которые вставляются в *если*, *повторять пока* и *ждать пока*.
- 🎬 **Запись на F8** — просто играйте: нажатия, клики и повороты камеры превращаются в блоки, которые можно поправить и повторить. Контрольные точки не дают длинным повторам «уплывать».
- ⚡ **Триггеры** — при запуске, по клавише, когда падает здоровье, когда рядом игрок, когда заполнен инвентарь, когда кто-то пишет в чат (или в личные сообщения).
- 📦 **Сундуки и предметы** — открыть ближайший сундук, положить предметы, взять по ID или тегу (`#minecraft:logs`), взять щит в левую руку.
- 🗡️ **Мобы** — посмотреть на ближайшего моба, ударить ближайшего враждебного — медленно и честно, никогда не по игрокам.
- 🧒 **Простой режим** — только базовые блоки, удобно новичкам и детям.
- 💾 **Библиотека сценариев** — давайте сценариям имена и храните сколько угодно. Делитесь: перетащите `.json` от друга в окно игры.
- 🌍 **35 языков** — английский, русский, украинский, белорусский, французский, немецкий, испанский, португальский (Бразилия и Португалия), итальянский, нидерландский, польский, чешский, словацкий, венгерский, румынский, болгарский, греческий, хорватский, сербский, словенский, литовский, латышский, эстонский, финский, шведский, датский, норвежский, турецкий, японский, корейский, китайский (упрощённый и традиционный), индонезийский и вьетнамский (кроме английского и русского — машинный перевод, поправки очень приветствуются).

![Все блоки и простой режим](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-palette-modes.png)

![Выбор предмета с иконками](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-picker.png) ![Поиск по тегу](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-tags.png)

![Сценарий работает прямо в мире](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-in-game.png)

### 🤝 Честная игра

Мод делает только то, что игрок мог бы сделать руками, и в человеческом темпе:

- реакция на мир (здоровье, игрок рядом, полный инвентарь, чат) — через случайные 0,3–0,6 с;
- **наведение и бой работают в одиночной игре, а на сервере — только если сервер их разрешил**;
- удар — только по видимому **мобу, никогда по игроку**, в пределах 3 блоков, с полностью заряженной атакой, поворот не быстрее 12° за тик;
- нет поиска пути, полёта и x-ray; сундуки — только рядом и в прямой видимости;
- сервер может отключить любую функцию или весь мод.

На многих серверах AFK-фарм запрещён с любыми модами — соблюдайте правила сервера.

### ⌨️ Клавиши

| Клавиша | Что делает |
|---|---|
| **F6** | Открыть / закрыть редактор |
| **F7** | Запустить / остановить сценарий |
| **F8** | Начать / остановить запись |
| Ctrl+Z / Ctrl+Y | Отменить / повторить |
| Ctrl+C / Ctrl+V / Ctrl+D | Копировать / вставить / дублировать |
| Колесо мыши / правая кнопка | Масштаб / прокрутка поля |

Клавиши меняются в *Настройки → Управление → Action Scheduler*.

### 📥 Установка

1. Установите Fabric Loader для Minecraft 1.21.11 и Fabric API.
2. Положите мод в папку `mods`.
3. По желанию: Mod Menu — кнопка *Настроить* открывает редактор.

### 👤 Об авторе

Идея, дизайн и тестирование — **Ispepelitel** ([TikTok](https://www.tiktok.com/@ispepelitel)). Код написан с помощью ИИ (Claude от Anthropic).
Исходный код и документация: [GitHub](https://github.com/IspepeLitel/action-scheduler) · лицензия GPL-3.0.
