# Sound Mimic (Minecraft 1.21.11, Fabric)

## Build
You need JDK 21 and an internet connection for the first build (Gradle, Minecraft, mappings, Fabric API).

macOS / Linux:

    cd soundmimic
    java -version            # must report 21
    chmod +x gradlew
    ./gradlew build

Windows (PowerShell):

    cd soundmimic
    .\gradlew.bat build

Output: `build/libs/soundmimic-1.21.11.jar`
(ignore any `-sources` or `dev` jars).

Try it in a development client with `./gradlew runClient`.

## Install
Put the jar and Fabric API in `mods/` with Fabric Loader 0.18.1 or newer.
For multiplayer, install on the server and on every client.

## Play
Look at a block or creature and press **M** (with nothing targeted, the held food or throwable is used).
Pick a file, Record, then Save (this file) or Save to all (every variant of that sound).

| Command | Effect |
|---|---|
| `/mimic reset` | Restore all block sounds in this world |
| `/mimic reset all` | Restore every sound |

Recordings are shared by everyone in the world. Blocks that use the same .ogg file share the recording.
Files are in `saves/<world>/soundmimic/`.

## Troubleshooting
- "Could not find fabric-api 0.141.7+1.21.11": set `fabric_version=0.141.6+1.21.11` in gradle.properties.
- Recording is always silent on macOS: allow microphone access for the app that launches Minecraft.

