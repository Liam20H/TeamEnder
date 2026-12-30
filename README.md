# TeamEnder
Production-ready shared Enderchest plugin for Paper 26.3–26.4.1
# TeamEnder

TeamEnder ist ein Shared-Enderchest-Plugin für Paper 26.3–26.4.1.

## Features

- Gemeinsame Team-Ender-Kisten mit Live-Synchronisation
- Team-Einladungen mit Ablaufzeit
- Team-Chat, konfigurierbares Mitgliederlimit und Owner-Übergabe
- Tablist- und Nametag-Anzeige
- SQLite- oder MySQL/MariaDB-Speicher, einstellbar über `database.yml`
- Admin-GUI mit Seiten und Filter sowie Team-Kisten-Backups/Wiederherstellung
- Bidirektionales Crafting von Vanilla- zu Team-Enderkisten
- Dirty-Flag-Speicherung und Dupe-Schutz

## Datenbank

Beim ersten Start wird `plugins/TeamEnder/database.yml` angelegt. Standardmäßig wird
SQLite unter `plugins/TeamEnder/data.db` verwendet. Für MySQL oder MariaDB `storage.type`
auf `mysql` beziehungsweise `mariadb` setzen und Host, Port, Datenbank, Benutzer und Passwort
in derselben Datei eintragen. Das Plugin erstellt die Tabellen beim Start automatisch.
Die Datenbankauswahl und Verbindungsdaten werden erst nach einem Serverneustart übernommen.
Beim Wechsel des Datenbanktyps werden vorhandene Daten nicht automatisch migriert; vor einem
Wechsel zuerst ein Backup der alten Datenbank anlegen und die Daten separat migrieren.

Für Netzwerkbetrieb den MariaDB/MySQL-Server so konfigurieren, dass der Minecraft-Server
darauf zugreifen kann, und für entfernte Verbindungen TLS aktivieren (`mysql.use-ssl: true`).
Das Passwort nicht in Git einchecken.

## Team-Befehle

- `/tc chat <Nachricht>` sendet eine Nachricht an Teammitglieder.
- `/tc setowner <Mitglied>` überträgt als aktueller Owner die Teamleitung.
- Das Mitgliederlimit wird mit `team.max-members` in `config.yml` festgelegt.

## Admin-Backups

- `/tc admin gui [Filter]` zeigt Teams seitenweise an und kann nach Teamnamen filtern.
- `/tc admin backup <Team>` erstellt ein Inventar-Backup.
- `/tc admin backups <Team>` listet vorhandene Team-Backups.
- `/tc admin restore <Team> <Datei.yml> confirm` stellt ein passendes Backup wieder her.

Backups liegen unter `plugins/TeamEnder/backups/`. Stelle sicher, dass dieses Verzeichnis
regelmäßig mitgesichert wird.

## Build

```bash
./gradlew build
```

Das fertige Plugin liegt in `build/libs/TeamEnder-1.1.0.jar`.

## Installation

1. Das JAR in den `plugins`-Ordner eines kompatiblen Paper-Servers legen.
2. Den Server starten.
3. Die Konfigurationen unter `plugins/TeamEnder/config.yml` und `messages.yml` anpassen.
