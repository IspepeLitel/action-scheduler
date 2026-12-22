![Action Scheduler: Scratch-style visual scripting for Minecraft](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/banner-en.png)

**Action Scheduler** lets you program your Minecraft character with Scratch-style blocks. Put together *when I press R → open the nearest chest → put the loot in → close it*, press **F7**, and your character does it. You don't need to write code or use commands.

🇷🇺 *Описание на русском — в конце страницы.*

## What you can do

![A script in the editor](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-script.png)

- **Block editor (F6).** Palette on the left, canvas in the middle (zoom and pan), block settings on the right. Undo and redo, copy and paste, select several blocks at once; blocks snap together like in Scratch.
- **55 blocks in 11 folders:** events, time, keyboard, mouse, camera, movement, inventory, world and mobs, chat, control (if / else / repeat) and conditions.
- **Conditions.** Hexagonal *and*, *or* and *not* blocks go into *if*, *repeat until* and *wait until*.
- **Recording (F8).** Play as usual, and your keys, clicks and camera turns turn into blocks you can edit and replay. Checkpoints stop long replays from drifting.
- **Triggers:** when started, when a key is pressed, when health drops, when a player comes near, when the inventory is full, when someone writes in chat or sends you a private message.
- **Chests and items.** Open the nearest chest, put items in, take items out by id or tag (`#minecraft:logs`), put a shield into the offhand.
- **Mobs.** Look at the nearest mob or hit the nearest hostile one. The mod turns slowly and never attacks players.
- **Simple mode** shows only the basic blocks, for beginners and kids.
- **Script library.** Give scripts names and keep as many as you want. To use a friend's script, drop their `.json` file onto the game window.
- **35 languages:** English, Russian, Ukrainian, Belarusian, French, German, Spanish, Portuguese (Brazil and Portugal), Italian, Dutch, Polish, Czech, Slovak, Hungarian, Romanian, Bulgarian, Greek, Croatian, Serbian, Slovenian, Lithuanian, Latvian, Estonian, Finnish, Swedish, Danish, Norwegian, Turkish, Japanese, Korean, Chinese (Simplified and Traditional), Indonesian and Vietnamese.

![All blocks and the Simple mode](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-palette-modes.png)

![Conditions with and / or](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-conditions.png)

### Pick items from a list

![Item picker with icons](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-picker.png) ![Search by tag](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-tags.png)

### Script library

![Script library](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-library.png)

### Running in the world

![A script running in the world](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/en-in-game.png)

## Fair play

The mod does only what you could do by hand, at the speed a person would do it:

- it reacts to health, nearby players, a full inventory and chat after a random 0.3–0.6 s;
- **aim assist and combat work in single player, and on a server only if the server allows them**;
- it hits only a visible **mob, never a player**, within 3 blocks, with a fully charged attack, turning at most 12° per tick;
- no path finding, no flying, no x-ray; chests only when they are close and visible;
- a server can turn off any feature or the whole mod.

Many servers ban AFK farming no matter which mods you use, so check the rules first.

## Keys

| Key | What it does |
|---|---|
| **F6** | Open / close the editor |
| **F7** | Run / stop the script |
| **F8** | Start / stop recording |
| Ctrl+Z / Ctrl+Y | Undo / redo |
| Ctrl+C / Ctrl+V / Ctrl+D | Copy / paste / duplicate |
| Mouse wheel / right-drag | Zoom / pan |

All keys can be changed in *Options → Controls → Action Scheduler*.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/) for Minecraft 1.21.11 and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Put the mod into your `mods` folder.
3. Optional: with [Mod Menu](https://modrinth.com/mod/modmenu), its *Configure* button opens the editor.

## For server owners

You don't need to install anything on the server. Aim assist and combat stay off until you allow them. Any other feature can be turned off with one plugin message on the `action_scheduler:policy` channel. Details are in the [guide for server admins](https://github.com/IspepeLitel/action-scheduler/blob/main/docs/server-admins.md).

## Questions

**Is it a cheat?** No. It does what you could do by hand, at the same speed, and it fights only mobs.

**Does it work on servers?** Yes, it's client-side only. Check whether the server allows macros.

**Is it for kids?** Yes, that's who I had in mind: there is a Simple mode, and items are picked from a list with icons.

**Where are my scripts?** In `config/action-scheduler/scripts`. You can also open the folder from the editor: *Scripts → Open folder*.

## About

Idea, design and testing: **Ispepelitel** ([TikTok](https://www.tiktok.com/@ispepelitel)). The code was written with the help of AI (Claude by Anthropic).
Source code and documentation: [GitHub](https://github.com/IspepeLitel/action-scheduler) · License: GPL-3.0.

---

## 🇷🇺 На русском

![Action Scheduler: программирование блоками в Minecraft](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/banner-ru.png)

**Action Scheduler** позволяет программировать своего персонажа блоками, как в Scratch. Соберите *когда нажата R → открыть ближайший сундук → сложить добычу → закрыть*, нажмите **F7**, и персонаж сделает это сам. Писать код и вводить команды не нужно.

![Сценарий в редакторе](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-script.png)

- **Редактор блоков (F6).** Слева палитра, в центре поле (можно приближать и двигать), справа настройки блока. Есть отмена и повтор, копирование, выделение нескольких блоков; блоки прилипают друг к другу, как в Scratch.
- **55 блоков в 11 папках:** события, время, клавиатура, мышь, камера, движение, инвентарь, мир и мобы, общение, управление (если / иначе / повторять) и условия.
- **Условия.** Шестиугольные блоки *и*, *или*, *не* вставляются в *если*, *повторять пока* и *ждать пока*.
- **Запись (F8).** Играйте как обычно, а нажатия, клики и повороты камеры превратятся в блоки, которые можно поправить и запустить снова. Контрольные точки не дают длинному повтору сбиться.
- **Триггеры:** при запуске, по клавише, когда падает здоровье, когда рядом игрок, когда заполнен инвентарь, когда кто-то пишет в чат или в личку.
- **Сундуки и предметы.** Открыть ближайший сундук, положить предметы, взять по ID или тегу (`#minecraft:logs`), взять щит в левую руку.
- **Мобы.** Посмотреть на ближайшего моба или ударить ближайшего враждебного. Камера поворачивается медленно, по игрокам мод не бьёт.
- **Простой режим** оставляет только базовые блоки, для новичков и детей.
- **Библиотека сценариев.** Давайте сценариям имена и храните сколько угодно. Чтобы взять сценарий у друга, перетащите его `.json` в окно игры.
- **35 языков:** английский, русский, украинский, белорусский, французский, немецкий, испанский, португальский (Бразилия и Португалия), итальянский, нидерландский, польский, чешский, словацкий, венгерский, румынский, болгарский, греческий, хорватский, сербский, словенский, литовский, латышский, эстонский, финский, шведский, датский, норвежский, турецкий, японский, корейский, китайский (упрощённый и традиционный), индонезийский и вьетнамский.

![Все блоки и простой режим](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-palette-modes.png)

![Выбор предмета с иконками](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-picker.png) ![Поиск по тегу](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-tags.png)

![Сценарий работает в мире](https://raw.githubusercontent.com/IspepeLitel/action-scheduler/main/docs/images/ru-in-game.png)

### Честная игра

Мод делает только то, что игрок мог бы сделать руками, и с той же скоростью:

- на здоровье, игрока рядом, полный инвентарь и чат он реагирует через случайные 0,3–0,6 с;
- **наведение и бой работают в одиночной игре, а на сервере только если сервер их разрешил**;
- бьёт только видимого **моба, никогда игрока**, в пределах 3 блоков, полностью заряженной атакой, поворачиваясь не быстрее 12° за тик;
- нет поиска пути, полёта и x-ray; сундуки только рядом и в прямой видимости;
- сервер может отключить любую функцию или весь мод.

На многих серверах AFK-фарм запрещён с любыми модами, так что сначала проверьте правила.

### Клавиши

| Клавиша | Что делает |
|---|---|
| **F6** | Открыть / закрыть редактор |
| **F7** | Запустить / остановить сценарий |
| **F8** | Начать / остановить запись |
| Ctrl+Z / Ctrl+Y | Отменить / повторить |
| Ctrl+C / Ctrl+V / Ctrl+D | Копировать / вставить / дублировать |
| Колесо мыши / правая кнопка | Масштаб / прокрутка поля |

Все клавиши можно поменять в *Настройки → Управление → Action Scheduler*.

### Установка

1. Установите Fabric Loader для Minecraft 1.21.11 и Fabric API.
2. Положите мод в папку `mods`.
3. По желанию: Mod Menu, его кнопка *Настроить* открывает редактор.

### Об авторе

Идея, дизайн и тестирование: **Ispepelitel** ([TikTok](https://www.tiktok.com/@ispepelitel)). Код написан с помощью ИИ (Claude от Anthropic).
Исходный код и документация: [GitHub](https://github.com/IspepeLitel/action-scheduler) · лицензия GPL-3.0.
