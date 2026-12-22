# Building

Requirements: **JDK 21**. Gradle comes with the wrapper (Gradle 9.2.1; Fabric Loom 1.14 needs Gradle 9.2+).

```bash
./gradlew build          # Windows: gradlew.bat build
```

The jar is in `build/libs/action-scheduler-<version>.jar`. `build` also runs the unit tests (`src/test`).

Client game tests (start a real Minecraft client): `./gradlew runClientGameTest`.

| | |
|---|---|
| Minecraft | 1.21.11 |
| Fabric Loader | 0.18.1 |
| Fabric API | 0.141.1+1.21.11 |
| Mappings | official Mojang |
| Java | 21 |

`libs/modmenu-17.1.0-beta.2.jar` (MIT, [Mod Menu](https://github.com/TerraformersMC/ModMenu)) is used only at compile time
for the *Configure* button; Mod Menu is optional at runtime.

## Project layout

| Package | What is there |
|---|---|
| `model` | blocks, stacks, scripts, settings (pure Java, unit-tested) |
| `runtime` | the script runner, conditions, recording compressor (pure Java, unit-tested) |
| `editor` | the editor screen, block layout, item picker |
| `client` | Minecraft glue: keys, camera, world checks, chests, recorder, HUD, server policy |
| `storage` | saving / loading scripts as JSON |
