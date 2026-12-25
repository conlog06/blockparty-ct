# BlockParty (CrafterTeam)

BlockParty für Paper 26.3: Alle tanzen auf einer bunten Fläche, dann wird eine Farbe angesagt – wer nicht rechtzeitig
darauf steht, fällt. Der Letzte gewinnt. Neuaufbau des alten BlockParty-Plugins (v2.6) mit aktuellem Code.

## Einrichten

1. `BlockParty-<Version>.jar` aus den [Releases](../../releases) in `plugins/` legen und den Server starten.
2. Fertig. Beim ersten Start baut das Plugin eine Disco mit 32x32-Tanzfläche in der Welt `blockparty_arena` und übernimmt den
   MySQL-Zugang aus dem LobbySystem (falls dort MySQL aktiv ist). Spieler kommen beim Betreten automatisch ins Spiel.

`/bp setup` zeigt, ob noch etwas fehlt, und erkennt den Lobby-Server für `/lobby` und `/hub`.

## Was neu ist gegenüber v2.6

- **Paper 26.3**, Adventure-Texte, keine veralteten Aufrufe mehr.
- **18 Bodenmuster** (statt 15), mit jeder Runde mehr Farben und fiesere Muster.
- **Sonderrunden** ab Runde 3: Dunkelheit, Turbo, Mondsprung, Schubsen, Blitzrunde.
- **Power-ups** aus dem Leuchtfeuer: Tempo, Sprungkraft, Zweite Chance, Farb-Radar, Frost.
- **Eigene Böden:** Boden aus farbigem Beton bauen, `/bp floor save <Name>` – er taucht dann zufällig im Spiel auf.
- **Musik:** eigene Notenblock-Beats, die aus Tonart und Rhythmus erzeugt werden (Namen in der `config.yml`
  ergänzen = neues Stück). Die nachgespielten Lieder aus v2.6 sind nicht mehr enthalten.
- **Zuschauer:** Wer rausfliegt oder zu spät kommt, schaut zu und ist beim nächsten Spiel dabei.
- **Statistik:** Siege, Spiele, überlebte Runden, beste Runde, Siegesserie – `/stats`, `/bp top`, Hologramm.
- **Netzwerk:** Status, Stats und Coins ans LobbySystem, Ergebnis ans Turnier-System (`TurnierHook`),
  `/lobby` und `/hub` über BungeeCord.
- **Automatisches Setup** statt Positionen von Hand.

## Gemeinsamer Server mit dem Turnier-Plugin

Läuft auf demselben Server das Turnier-Plugin als Host mit `shared-server: true`, schaltet BlockParty von selbst um:
kein automatisches Beitreten, `/lobby` und das Spielende führen in die Turnier-Lobby. Auf einem eigenen
BlockParty-Server ändert sich nichts.

## Befehle

| Befehl | Recht |
|---|---|
| `/bp join` · `/bp leave` · `/stats [Spieler]` · `/bp top` · `/lobby` · `/hub` | alle |
| `/bp setup` · `/bp start` · `/bp stop` · `/bp reload` · `/bp hologram [remove]` | `blockparty.admin` |
| `/bp arena generate <Name> [Größe]` · `/bp arena disco <Name>` · `/bp arena create\|pos1\|pos2\|spawn\|spectator\|delete <Name>` · `/bp arena list` | `blockparty.admin` |
| `/bp floor save\|delete <Name>` · `/bp floor list` | `blockparty.admin` |
| `/bptroll <Spieler> <Effekt\|random>` | `blockparty.troll` |

Eigene Arena: `/bp arena create <Name>`, dann auf zwei gegenüberliegenden Ecken der Tanzfläche stehend `pos1` und
`pos2` setzen (gleiche Höhe, 8x8 bis 80x80). Die Fläche wird vom Plugin mit Beton bemalt.

## Disco-Arena

Automatisch gebaute Arenen sind eine komplette Halle: LED-Wand, DJ-Pult, Boxentürme, Tribünen, Bar, Discokugel und
Neonröhren. Die Lichtshow läuft mit dem Spiel mit: Equalizer beim Tanzen, die angesagte Farbe beim Suchen, Rot beim
Abräumen, Gold für den Sieger.

Ältere Arenen in der Welt `blockparty_arena` werden beim Start nachgerüstet, wenn drumherum nichts gebaut wurde. Sonst
geht es mit `/bp arena disco <Name>` (ersetzt alles im Bereich der Halle). Eigene Maps werden nie umgebaut.
`setup.arena-style: schlicht` baut nur die Tanzfläche, `show.enabled` und `show.beams` schalten die Lichtshow.

## Einstellungen

Zeiten (`dance-*`, `find-*`), Spielerzahl, Sonderrunden- und Power-up-Wahrscheinlichkeit, Coins und Musik stehen in der
`config.yml`. `after-game: lobby` schickt nach dem Spiel alle zurück auf den Lobby-Server.

## Bauen

`mvn package` (Java 25, Paper-API 26.3). GitHub Actions baut bei jedem Push; auf `main` landet die JAR im Release `latest`.
