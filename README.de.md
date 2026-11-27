# dddlens

**Das Domain-Driven Design einer Java-Anwendung sichtbar machen.**

[English](README.md) · Deutsch

dddlens sammelt Architekturinformationen aus mehreren Quellen – Marker-Interfaces im Code, jMolecules-Annotationen
und eine YAML-Konfiguration – in einem Rollenmodell und zeichnet daraus Diagramme: Domänendiagramme je Aggregat,
Übersichten der eingehenden und ausgehenden Adapter, Sequenzdiagramme der Use Cases (die schreibenden von Haus aus,
die lesenden auf Wunsch) und einen Bericht, der für jeden Typ seine Rolle und deren Herkunft zeigt.

Produktivcode und Build-Artefakte bleiben unverändert: Rollen aus der YAML-Konfiguration werden nur in *Kopien* der
Klassen eingewebt, die allein zum Zeichnen dienen.

> **Stand:** frühe Entwicklung (0.x). API und Konfigurationsformat können sich noch ändern.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview.de-dark.svg">
  <img src="docs/images/dddlens-overview.de.svg" alt="dddlens liest Code, die darin deklarierten Rollen und die Konfiguration, baut ein Rollen- und Architekturmodell und schreibt Diagramme, Berichte und einen Modell-Export; es läuft über Maven-Plugin, Kommandozeile oder Web-UI und kommt von Maven Central">
</picture>

Alle Fähigkeiten als Kacheln, mit dem Überblick auf Deutsch und Englisch: [frankkimm.github.io/dddlens](https://frankkimm.github.io/dddlens/); die Architektur von dddlens, von dddlens selbst gezeichnet: [frankkimm.github.io/dddlens/architecture](https://frankkimm.github.io/dddlens/architecture/).

<!-- overview:start, written by scripts/Overview.java from docs/site/overview.tsv -->
## Was dddlens bietet

| Bereich | Was dddlens tut |
|---|---|
| **Rollen aus mehreren Quellen** | DomainLifeCycles-Marker-Interfaces, jMolecules-Annotationen, Einzelzuordnungen und Musterregeln in YAML, optional Heuristiken. Feste Rangfolge, Code gewinnt. Jede Rolle kennt ihre Quelle; Widersprüche werden gemeldet, `strict` macht sie zu Fehlern. |
| **Domänendiagramme** | Übersicht, ein Diagramm je Aggregat und je Thema, Bereiche mit dem Weg vom Kommando über Use Case, Service und Port bis zur Wurzel. |
| **Adapterdiagramme** | Eingehend mit API, Services, API-Modellen und Mappern; ausgehend mit Ports, Repositories, Entities, Tabellen und Fremdschlüsseln, auch aus Liquibase-Changelogs. |
| **Sequenzdiagramme** | Aufrufe eines Use Case bis zu den Adaptern, aus der Aufrufreihenfolge im Bytecode: die schreibenden Use Cases von Haus aus, mit `diagrams.allUseCases: true` auch die lesenden. |
| **Systemübersicht** | Komponentendiagramm und Kontextlandkarte mit der Art jeder Beziehung, über Anwendungen hinweg. Schnittstellen erkennt dddlens im Code: Spring MVC, Jakarta REST, Feign, `RestTemplate`, `WebClient`, JMS, Kafka, RabbitMQ, JPA, Spring Data, Panache, MyBatis. |
| **Teile und Bounded Contexts** | Jeder Typ wird einem Teil zugeordnet, die Beziehungen zwischen den Teilen kommen aus dem Code, Shared Kernels und fremde Konzepte werden markiert, jeder Teil bekommt ein Domänendiagramm. |
| **Bericht und Befunde** | `report.md` / `report.html` mit Rolle und Quelle jedes Typs; Typen ohne Rolle und Widersprüche als Befunde; der Build kann bei Fehlern scheitern. |
| **Architektur-Diff** | Vergleicht zwei Stände (Modell-Exporte oder Git-Stände): Typen, Rollen, Beziehungen, Ports, Schnittstellen, Tabellen, Befunde. Markdown für den Pull Request und JSON; `--fail-on` für die CI. |
| **Konfigurationsvorschlag** | `analyze` schlägt eine erste `dddlens.yaml` aus den Klassen oder Quellen vor; eine vorhandene bleibt unverändert. |
| **Ohne Build, von außen** | Liest Java-Quellen und kompiliert sie selbst, auch aus einem Git-Repository an einem festen Commit. Ein Workspace dokumentiert mehrere Anwendungen in einem Lauf, ohne sie anzufassen. |
| **Web-UI** | Vom System über Teil, Use Case und Typ bis zum Code. Befunde korrigieren, Regeln mit Vorschau pflegen, volle Läufe als Commit festhalten, Kennzahlen-Historie, zwei Stände vergleichen, Assistent für neue Workspaces. |
| **Formate und Export** | PlantUML, nomnoml, HTML und SVG, von dddlens selbst gerendert ohne Graphviz oder Node.js, deterministisch und gut versionierbar. Beschriftung Deutsch oder Englisch. `model.json` für eigene Werkzeuge. |

### Wofür es sich eignet

- **Einarbeitung in eine Codebasis:** Aggregate, Use Cases, Ports und Adapter auf einen Blick, bis in den Code statt Suche durch Pakete.
- **Lebende Architekturdokumentation:** Diagramme entstehen bei jedem Build aus dem Code und veralten nicht. Deterministische Bilder lassen sich einchecken und neben handgeschriebener Doku einbinden.
- **Review von Pull Requests:** Der Architektur-Diff zeigt, was sich an Rollen, Ports und Schnittstellen ändert; die CI kann zum Beispiel neue Typen ohne Rolle ablehnen.
- **Domain-Driven Design einführen oder nachschärfen:** Der Bericht zeigt, welche Typen noch keine Rolle haben und wo sich Code und Konfiguration widersprechen.
- **Landschaft mehrerer Services:** Wer ruft wen über welche Schnittstelle, welche Kanäle und Datenbanken teilen sie, wie stehen die Bounded Contexts zueinander.
- **Bestandsaufnahme fremder Projekte:** Ein öffentliches oder übernommenes Repository ohne eigenen Build dokumentieren, mit vorgeschlagener Konfiguration als Startpunkt.

### Umfang und Grenzen

- **Sprache und Build:** Java mit Maven. dddlens läuft auf JDK 25, die untersuchten Klassen dürfen für ältere Java-Versionen gebaut sein.
- **Statische Analyse:** Klassen, Quellen und Konfiguration, kein Laufzeitverhalten. Aus Quellen ohne Build sieht dddlens weniger als aus gebauten Klassen.
- **Nichtinvasiv:** Rollen aus der Konfiguration werden nur in Kopien der Klassen eingewebt, Anwendung und Artefakte bleiben unverändert.
- **Reifegrad:** Version 0.x, Konfigurationsformat und API können sich noch ändern. Lizenz Apache 2.0.
<!-- overview:end -->

## Weiter

Schnellstart, Konfiguration, Web-UI, Workspaces, Ausgaben und Module beschreibt das englische [README](README.md);
die ausführliche Dokumentation liegt unter [docs/](docs/) und ist englisch.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).
