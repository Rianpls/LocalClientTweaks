# Local Client Tweaks

[Русская версия](README.ru.md)

A client-side Fabric mod for local nicknames, chat text replacement, formatted local messages and quick copying. All changes stay on your screen and are not sent to the server.

Supports Minecraft 1.21.5–1.21.8. Requires Fabric Loader 0.18.4+, Fabric API and Java 21.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Download `localclienttweaks-1.0.0.jar` from the [latest release](../../releases/latest).
3. Put the JAR in your Minecraft `mods` folder and launch the game.

## Commands

Everything lives under `/lct`. Bare `/lct` prints a short reference.

| Command | What it does |
| --- | --- |
| `/lct chat <text>` | Print a message locally with `&` formatting (`&a`, `&l`, `&#RRGGBB`, `&r`) |
| `/lct nick <target> <name>` | Local nickname for a player or entity: name tag, tab list and chat. Wrap the name in quotes to use it as the exact full name (server prefixes are replaced) |
| `/lct headnick <target> <name>` | Override only the name above the head |
| `/lct tabnick <target> <name>` | Override only the tab list entry |
| `/lct reset <target>` | Remove overrides for the target |
| `/lct resetall` | Remove all overrides and replacement rules |
| `/lct list` | Show all overrides and replacement rules |
| `/lct replace <word> <replacement>` | Replace a word in incoming chat. Matches whole words only, case-sensitive. Repeating the same word updates the rule |
| `/lct replace regex <pattern> <replacement>` | Regex rule (Java syntax). `$1`–`$9` insert capture groups, `$$` is a literal `$`. The pattern ends at the first space — write `\s` instead |
| `/lct replace list` | List rules with their numbers |
| `/lct replace remove <number\|word>` | Remove a rule by its number or by the replaced word |
| `/lct replace clear` | Remove all rules |
| `/lct notify [on\|off]` | Mod notifications (copy confirmations etc.). No argument toggles |
| `/lct entitycopy [on\|off]` | Shift+right-click name copying. No argument toggles |

`<target>` accepts a player name, an entity name, `@crosshair` (what you are looking at), an entity ID or a UUID. Quotes allow spaces: `"[VIP] Player"`. Cyrillic and other non-ASCII names work.

## Mouse shortcuts

- **Shift + left-click** on a chat line — copy it with `&` codes. **Ctrl+Shift** — copy plain text.
- **Shift + right-click** on a player or a named entity (empty hand only) — copy its name. **Ctrl** for plain text.

## Notes

- Config file: `config/localclienttweaks.json`, written atomically.
- Overrides are stored per UUID, so they survive server nickname changes.
- The chat input length limit is raised so long formatted messages fit into `/lct chat`.
- Unfinished `/lct` input is answered locally and never reaches the server.

## Building

```sh
./gradlew build
```

The release JAR is written to `build/libs/`.

License: MIT
