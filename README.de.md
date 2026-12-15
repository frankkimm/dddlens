# dddlens

**Microservices unter der DDD-Lupe: herauszoomen aufs Gesamtsystem, hineinzoomen bis zum Aggregat.**

Generierte Diagramme auf jeder Ebene: Fachlichkeit, Prozesse und Betrieb, gelesen aus Git.

[English](README.md) · Deutsch

**[Auf echten Projekten ansehen](https://frankkimm.github.io/dddlens-showcase/)**: öffentliche DDD- und hexagonale
Repositories, jeweils mit Dokumentation, Architektur, Bericht, Analyse, Export und Systemsicht.

dddlens generiert die Diagramme, die die domänengetriebene Architektur eines Java-Microservice-Systems sichtbar
machen, direkt aus dem Code. Domain-driven Design (DDD) baut Software um die Fachdomäne herum: eine gemeinsame Sprache
mit den Fachleuten, Bounded Contexts mit je einem eigenen Modell und Aggregate, die dessen Regeln schützen
([DDD nach Eric Evans](https://www.domainlanguage.com/ddd/)). Ihr Code muss kein DDD-Lehrbuch sein: dddlens liest
Anwendungen mit Schichten, hexagonaler Architektur oder Ports und Adaptern, mit oder ohne DDD-Annotationen, vom
schlichten Spring-Service bis zum modularen Monolithen. Die Rollen kommen aus Konventionen und Paketen;
Marker-Interfaces und Annotationen schärfen sie nur. Herausgezoomt zeigt es, wie alle Services zusammenspielen: Bounded Contexts und ihre
Beziehungen, die Schnittstellen und Events dazwischen. Hineingezoomt zeigt es jeden Service in DDD-Begriffen:
Aggregate, Use Cases, Ports und Adapter bis zur Codezeile. Auf jeder Ebene kommen zwei Sichten dazu: die Prozesssicht,
mit jedem BPMN-Schritt am Code, der ihn ausführt, und die Betriebssicht: wie jeder Service in jeder Umgebung läuft.
dddlens liest alles aus Git, braucht weder Build noch laufendes System und hält auch seinen eigenen Stand in Git. Die
Diagramme entstehen als SVG, PlantUML und nomnoml, deterministisch und versionierbar: Sie bleiben mit jedem Commit
aktuell, und niemand zeichnet sie von Hand.

dddlens zeichnet alle Diagramme aus seinem eigenen Diagrammmodell;
[DomainLifeCycles](https://www.domainlifecycles.io) liest die Aufrufreihenfolge der
Command-Verarbeitung für die Sequenzdiagramme ([Rendering](docs/rendering.md#one-model-two-text-forms)).
Produktivcode und Build-Artefakte bleiben unverändert: Rollen aus der YAML-Konfiguration werden nur in *Kopien* der
Klassen eingewebt, die allein zum Zeichnen dienen.

> **Stand:** frühe Entwicklung (0.x). API und Konfigurationsformat können sich noch ändern.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview-slim.de-dark.svg">
  <img src="docs/images/dddlens-overview-slim.de.svg" width="640" alt="dddlens liest Code, BPMN-Prozesse, Verträge, Betrieb und Konfiguration aus Git, baut ein Modell aus Rollen, Architektur und System und zeigt Diagramme, die Web-UI, einen Bericht mit Befunden, einen Diff und einen Export; sein Stand liegt in Git; es läuft als Maven-Plugin, auf der Kommandozeile, als Web-UI und im Container">
</picture>

## Start in einer Zeile

```bash
java -jar dddlens-<version>.jar ui
```

Ein kleines Jar (4,3 MB) von Maven Central; den Rest seiner Version lädt es bei Bedarf über
Maven, mit Spiegeln und Proxy aus der `settings.xml`. Für Netze ohne Maven-Zugang hat das GitHub-Release das
Offline-Archiv `dddlens-<version>-full.zip`. Einzelheiten im [Quickstart](README.md#quickstart) des englischen README.

Alle Fähigkeiten als Kacheln, mit dem Überblick auf Deutsch und Englisch: [frankkimm.github.io/dddlens](https://frankkimm.github.io/dddlens/); die Architektur von dddlens, von dddlens selbst gezeichnet: [frankkimm.github.io/dddlens/architecture](https://frankkimm.github.io/dddlens/architecture/).

<!-- overview:start, written by scripts/Overview.java from docs/site/overview.tsv -->
## Was dddlens bietet

| Bereich | Was dddlens tut |
|---|---|
| **Rollen aus mehreren Quellen** | DomainLifeCycles-Marker-Interfaces, jMolecules-Annotationen, Rollen je Klasse und Musterregeln in YAML, optional Heuristiken. Feste Rangfolge, Code gewinnt. Jede Rolle kennt ihre Quelle; Widersprüche werden gemeldet, `strict` macht sie zu Fehlern. |
| **Domänendiagramme** | Übersicht, ein Diagramm je Aggregat und je Thema, Bereiche mit dem Weg vom Kommando über Use Case, Service und Port bis zur Wurzel. |
| **Adapterdiagramme** | Eingehend mit API, Services, API-Modellen und Mappern; ausgehend mit Ports, Repositories, Entities, Tabellen und Fremdschlüsseln, auch aus Liquibase-Changelogs. |
| **Sequenzdiagramme** | Aufrufe eines Use Case bis zu den Adaptern, aus der Aufrufreihenfolge im Bytecode: die schreibenden Use Cases von Haus aus, mit `diagrams.allUseCases: true` auch die lesenden. |
| **Systemübersicht** | Komponentendiagramm und Kontextlandkarte mit der Art jeder Beziehung, über Anwendungen hinweg. Schnittstellen erkennt dddlens im Code: Spring MVC, Jakarta REST, Feign, `RestTemplate`, `WebClient`, JMS, Kafka, RabbitMQ, SmallRye Reactive Messaging, JPA, Spring Data, Panache, MyBatis, Spring JDBC, Javalin. OpenAPI-Beschreibungen werden Verträge des Systems: wer sie anbietet und wer sie nutzt, auch deklariert über `consumesApis`, mit Abdeckung und Abweichungen als Befunden. Systeme aus dem Katalog färben den Rahmen jedes Kastens, mit Legende. REST-Clients werden auch außerhalb ausgehender Adapter verbunden. |
| **Frontends** | Angular-Frontends in TypeScript, aus ihren Quellen gelesen: Routen, auch nachgeladene, Komponenten, Templates, Services, HTTP-Aufrufe, NgRx-Actions und -Effects. Jeder Aufruf wird über eine Operation einer OpenAPI-Beschreibung dem Endpunkt einer Java-Anwendung zugeordnet; ungenutzte Operationen, Aufrufe ohne Endpunkt und nicht auflösbare Aufrufe werden Befunde. Das Frontend erscheint in der Systemübersicht mit den Verbindungen, die sein Code belegt, mit Diagrammen je Frontend und Route. |
| **Betriebssicht** | Wie die Anwendungen ausgeliefert werden: Argo-CD-Definitionen und Helm-Charts mit ihren Values je Umgebung, aus Git gelesen und lokal gerendert, jede Ressource einer Anwendung zugeordnet. Ressourcenbaum mit Icons, Konfigurationswerte je Umgebung mit einem Link zu jeder Stelle, aus der ein Wert kommt, Secrets nur mit Name und Schlüssel, Erreichbarkeit von außen, Netz- und Mesh-Regeln an den Verbindungen, Umgebungsmatrix, Vergleich zweier Umgebungen, Backstage-Katalog. Funktioniert auch offline aus lokalen Kopien der Repositorys. Siehe [docs/operations.md](docs/operations.md). |
| **Events und AsyncAPI** | Nachrichtenkanäle mit ihrem Ziel, auch über einen Konfigurationsschlüssel mit seinen Werten je Profil benannt; Verteilungsart und Subscription am Broker; SmallRye Reactive Messaging. AsyncAPI-Beschreibungen sind der Vertrag: Kanäle des Codes werden Vertragskanälen zugeordnet, Anwendungen und externe Systeme darüber verbunden, Abweichungen werden zu Befunden. Übergaben über Tabellen (eine Outbox) führen vom Kanal zurück zum Anwendungsfall, der ihn auslöst. Siehe [docs/events.md](docs/events.md). |
| **BPMN-Prozesse** | Liest die BPMN-2.0-Modelle einer Anwendung und weiterer Repositorys, bindet jeden Schritt an den Code, der ihn ausführt (Camunda 8: Job-Worker per Annotation, Anmeldung oder Konfigurationsmuster), folgt der Kette in Anwendungsfälle, Ports und Adapter, verbindet Nachrichten mit Kanälen und zeichnet die Modelle wie modelliert sowie eine Prozesslandkarte über Anwendungen hinweg. In der Web-UI führt jeder Schritt zu seinem Worker, Use Case und Code. Siehe [docs/processes.md](docs/processes.md). |
| **Auslieferung** | Ein kleines Jar, `dddlens-<version>.jar`, mit den Unterbefehlen `ui`, `run`, `diff`, `analyze`, `config`, `install` und `clean`. Den Rest seiner Version lädt es bei Bedarf über Maven, mit Spiegeln, Proxy und Zugangsdaten aus `settings.xml`; ein Netz, das nur ein Maven-Repository erreicht, genügt. Für Netze ohne Maven-Zugang liegt im GitHub-Release das Offline-Archiv `dddlens-<version>-full.zip`; das Container-Image bringt auch die Kommandozeile mit. |
| **Container und Kubernetes** | Die Web-UI als Container-Image, das auch die Kommandozeile mitbringt (`dddlens` im Pfad), gebaut mit einem Maven-Profil, auch auf einem eigenen Basis-Image, und vollständig offline mit ihren Erweiterungen; ein Helm-Chart betreibt sie als einen Pod mit Volume und dem Workspace aus einer ConfigMap. Auf einem Rechner liegt alles in einem zentralen Ordner, `~/.dddlens` oder `DDDLENS_HOME`; `dddlens install` richtet die Startskripte ein. Siehe [docs/kubernetes.md](docs/kubernetes.md). |
| **Teile und Bounded Contexts** | Jeder Typ wird einem Teil zugeordnet, die Beziehungen zwischen den Teilen kommen aus dem Code, Shared Kernels und fremde Konzepte werden markiert, jeder Teil bekommt ein Domänendiagramm. |
| **Bericht und Befunde** | `report.md` / `report.html` mit Rolle und Quelle jedes Typs; Typen ohne Rolle und Widersprüche als Befunde; der Build kann bei Fehlern scheitern. |
| **Architektur-Diff** | Vergleicht zwei Stände (Modell-Exporte oder Git-Stände): Typen, Rollen, Beziehungen, Ports, Schnittstellen, Tabellen, Befunde. Markdown für den Pull Request und JSON; `--fail-on` für die CI. |
| **Konfigurationsvorschlag** | `analyze` schlägt eine erste `dddlens.yaml` aus den Klassen oder Quellen vor; eine vorhandene bleibt unverändert. Auch die Frontends eines Workspace schlägt es vor, aus `package.json`, der Proxy-Konfiguration und den Generator-Skripten. |
| **Konventionen statt Einträge** | Zehn Konventionen decken ab, was die meisten Anwendungen gemeinsam haben: Regeln des Architekturprofils, technische Pakete, geschachtelte Typen, ein Paket je Teil, Teile abgeleitet aus Nutzung und Hauptgegenstand, Datenzugriff von Ports und Lesemodellen, Adaptergruppen, Aggregat-Flüsse, Vorgaben der Diagramme, Übergaben über Tabellen. Jede lässt sich abschalten. `dddlens config --effective` und die Web-UI zeigen die wirksame Konfiguration mit der Herkunft jedes Eintrags; `analyze` und „Beheben“ schreiben nur Abweichungen. |
| **Ohne Build, von außen** | Liest Java-Quellen und kompiliert sie selbst, auch aus einem Git-Repository an einem festen Commit. Ein Workspace dokumentiert mehrere Anwendungen in einem Lauf, ohne sie anzufassen. Jakarta-REST-Klassen erkennt es auch außerhalb der Adapterpakete, auch wenn nur ein generiertes Interface den Pfad deklariert. |
| **Web-UI** | Vom System über Teil, Use Case und Typ bis zum Code. Befunde korrigieren, Regeln mit Vorschau pflegen, volle Läufe als Commit festhalten, Kennzahlen-Historie, zwei Stände vergleichen, Assistent für neue Workspaces. Sichten für Frontends, Routen und Operationen; ein Use Case mit Linien zwischen den Kästen und jedem Aufruf bis zu seiner Codezeile; Prozesse mit ihrem modellierten Diagramm; Auslieferungen mit ihrem Ressourcenbaum und der Umgebungsmatrix. Eine Suche über den ganzen Workspace. Siehe [docs/ui.md](docs/ui.md). |
| **Git als Gedächtnis** | Keine Datenbank: dddlens hält seinen Stand in Git. Die Web-UI hält volle Läufe als lokale Commits fest und pusht nie; aus den Commits kommen die Kennzahlen-Historie, die offenen Änderungen einer Konfiguration und der Vergleich zweier Git-Stände. `diff` vergleicht zwei Stände für den Pull Request, und ein Workspace kann jedes Projekt an einem Commit festhalten. Siehe [docs/ui.md](docs/ui.md#full-runs-and-recording). |
| **Formate und Export** | SVG-Bilder von Haus aus, daneben PlantUML, nomnoml und HTML, von dddlens selbst gerendert ohne Graphviz oder Node.js, deterministisch und gut versionierbar; BPMN-Modelle so gezeichnet, wie sie modelliert sind. Beschriftung Deutsch oder Englisch. `model.json` für eigene Werkzeuge. |
| **Erweiterungen** | Sprachen, Technologien und Ausgabeformate sind Erweiterungen hinter einer SPI: Spring, JAX-RS, MicroProfile, Feign, JMS, Kafka, RabbitMQ, JPA, Quarkus, MyBatis, MapStruct, Javalin, SmallRye Reactive Messaging und weitere für Java, TypeScript mit Angular und NgRx, OpenAPI und AsyncAPI, BPMN mit Camunda 8, Argo CD und Helm. Eine eigene Erweiterung ist ein Jar mit einem Eintrag in `META-INF/services`, geladen über den Workspace, die Kommandozeile oder das Maven-Plugin; eingebaute lassen sich abschalten. |

### Wofür es sich eignet

- **Einarbeitung in eine Codebasis:** Aggregate, Use Cases, Ports und Adapter auf einen Blick, bis in den Code statt Suche durch Pakete.
- **Lebende Architekturdokumentation:** Diagramme entstehen bei jedem Build aus dem Code und veralten nicht. Deterministische Bilder lassen sich einchecken und neben handgeschriebener Doku einbinden.
- **Review von Pull Requests:** Der Architektur-Diff zeigt, was sich an Rollen, Ports und Schnittstellen ändert; die CI kann zum Beispiel neue Typen ohne Rolle ablehnen.
- **Domain-Driven Design einführen oder nachschärfen:** Der Bericht zeigt, welche Typen noch keine Rolle haben und wo sich Code und Konfiguration widersprechen.
- **Landschaft mehrerer Services:** Wer ruft wen über welche Schnittstelle, welche Kanäle und Datenbanken teilen sie, wie stehen die Bounded Contexts zueinander.
- **Vom Prozess bis zum Pod:** Welcher Schritt eines Prozesses läuft in welchem Code, in welcher Anwendung und in welcher Umgebung, mit den Konfigurationswerten, die dort gelten.
- **Bestandsaufnahme fremder Projekte:** Ein öffentliches oder übernommenes Repository ohne eigenen Build dokumentieren, mit vorgeschlagener Konfiguration als Startpunkt.

### Umfang und Grenzen

- **Sprache und Build:** Java mit Maven, Frontends in TypeScript mit Angular, Prozesse in BPMN 2.0 für Camunda 8, Auslieferungen mit Argo CD und Helm. dddlens läuft auf JDK 25, die untersuchten Klassen dürfen für ältere Java-Versionen gebaut sein.
- **Statische Analyse:** Klassen, Quellen, Konfiguration, BPMN-Modelle und Auslieferungsdefinitionen, kein Laufzeitverhalten; Helm-Charts werden lokal gerendert, kein Cluster wird gefragt. Aus Quellen ohne Build sieht dddlens weniger als aus gebauten Klassen.
- **Nichtinvasiv:** Rollen aus der Konfiguration werden nur in Kopien der Klassen eingewebt, Anwendung und Artefakte bleiben unverändert.
- **Reifegrad:** Version 0.x, Konfigurationsformat und API können sich noch ändern. Lizenz Apache 2.0.
<!-- overview:end -->

## Das Gesamtbild

Alles, was dddlens liest, aufbaut, schreibt und zeigt, mit den Wegen, es zu starten und zu beziehen:

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview.de-dark.svg">
  <img src="docs/images/dddlens-overview.de.svg" alt="dddlens liest Code, Frontends, die darin deklarierten Rollen und die Konfiguration, Verträge und den Katalog, BPMN-Prozesse und Auslieferungen, baut ein Rollen- und Architekturmodell mit Systemen und Verträgen, hält seinen Stand in Git und schreibt Diagramme, Berichte und einen Modell-Export; ein kleines Jar startet Web-UI und Kommandozeile, auch als Container in Kubernetes, daneben das Maven-Plugin">
</picture>

## Weiter

Schnellstart, Konfiguration, Web-UI, Workspaces, Ausgaben und Module beschreibt das englische [README](README.md);
die ausführliche Dokumentation liegt unter [docs/](docs/) und ist englisch.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).

## Danksagung

Die Idee zu dddlens stammt von [DomainLifeCycles](https://www.domainlifecycles.io): Diagramme
direkt aus dem Code einer domänengetriebenen Anwendung zu erzeugen. dddlens liest damit bis heute die
Aufrufreihenfolge der Command-Verarbeitung. dddlens baut auf [SootUp](https://soot-oss.github.io/SootUp/)
(Bytecode-Analyse), [PlantUML](https://plantuml.com) und [nomnoml](https://nomnoml.com) (Textdiagramme),
[bpmn-js](https://bpmn.io/toolkit/bpmn-js/) (BPMN), [jMolecules](https://github.com/xmolecules/jmolecules)
(DDD-Annotationen), [helm-java](https://github.com/manusa/helm-java) (Helm), [MIMA](https://github.com/maveniverse/mima)
(Maven-Auflösung) und [Angular](https://angular.dev) (Web-UI) auf. Ihre Lizenzen stehen in [NOTICE](NOTICE).
