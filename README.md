# TeamEnder
Production-ready shared Enderchest plugin for Paper 26.3–26.4.1
# TeamEnder

TeamEnder ist ein Shared-Enderchest-Plugin für Paper 26.3–26.4.1.

## Features

- Gemeinsame Team-Ender-Kisten mit Live-Synchronisation
- Team-Einladungen mit Ablaufzeit
- Tablist- und Nametag-Anzeige
- SQLite-Speicher mit vorbereitetem StorageProvider
- Admin-GUI und komplette Admin-Befehle
- Bidirektionales Crafting von Vanilla- zu Team-Enderkisten
- Dirty-Flag-Speicherung und Dupe-Schutz

## Build

```bash
./gradlew build
```

Das fertige Plugin liegt in `build/libs/TeamEnder-1.0.0.jar`.

## Installation

1. Das JAR in den `plugins`-Ordner eines kompatiblen Paper-Servers legen.
2. Den Server starten.
3. Die Konfigurationen unter `plugins/TeamEnder/config.yml` und `messages.yml` anpassen.
