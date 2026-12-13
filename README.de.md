# dddlens

**Die Architektur eines Java-Systems sichtbar machen, vom Prozess über den Code bis zum Pod.**

[English](README.md) · Deutsch

dddlens sammelt Architekturinformationen aus mehreren Quellen – Marker-Interfaces im Code, jMolecules-Annotationen
und eine YAML-Konfiguration – in einem Rollenmodell und zeichnet daraus Diagramme: Domänendiagramme je Aggregat,
Übersichten der eingehenden und ausgehenden Adapter, Sequenzdiagramme der Use Cases (die schreibenden von Haus aus,
die lesenden auf Wunsch) und einen Bericht, der für jeden Typ seine Rolle und deren Herkunft zeigt. Auch Angular-Frontends liest es: Jeden Aufruf verfolgt es über seine
OpenAPI-Operation bis zum Endpunkt der Java-Anwendung, die ihn bedient. BPMN-Prozesse bindet es an den Code, der
ihre Schritte ausführt, und die Auslieferungen liest es aus Argo CD und Helm mit ihren Werten je Umgebung, bis zu den
Ressourcen in Kubernetes. Ein Modell verbindet alles: vom Prozess über Use Case, Port und Tabelle bis zum
Pod. Alles das liest dddlens als Code aus Git: Java und TypeScript, BPMN-Modelle, OpenAPI- und AsyncAPI-Specs,
Liquibase-Changelogs, `application.yaml` und Properties, Argo-CD-Anwendungen, Helm-Charts mit ihren `values.yaml` und
einfaches Kubernetes-YAML.

Produktivcode und Build-Artefakte bleiben unverändert: Rollen aus der YAML-Konfiguration werden nur in *Kopien* der
Klassen eingewebt, die allein zum Zeichnen dienen.

> **Stand:** frühe Entwicklung (0.x). API und Konfigurationsformat können sich noch ändern.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview.de-dark.svg">
  <img src="docs/images/dddlens-overview.de.svg" alt="dddlens liest Code, Frontends, die darin deklarierten Rollen und die Konfiguration, BPMN-Prozesse und Auslieferungen, baut ein Rollen- und Architekturmodell und schreibt Diagramme, Berichte und einen Modell-Export; es läuft über Maven-Plugin, Kommandozeile oder Web-UI, auch in Kubernetes, und kommt von Maven Central">
</picture>

Alle Fähigkeiten als Kacheln, mit dem Überblick auf Deutsch und Englisch: [frankkimm.github.io/dddlens](https://frankkimm.github.io/dddlens/); die Architektur von dddlens, von dddlens selbst gezeichnet: [frankkimm.github.io/dddlens/architecture](https://frankkimm.github.io/dddlens/architecture/).

<!-- overview:start, written by scripts/Overview.java from docs/site/overview.tsv -->
## Was dddlens bietet

| Bereich | Was dddlens tut |
|---|---|
| **Rollen aus mehreren Quellen** | DomainLifeCycles-Marker-Interfaces, jMolecules-Annotationen, Rollen je Klasse und Musterregeln in YAML, optional Heuristiken. Feste Rangfolge, Code gewinnt. Jede Rolle kennt ihre Quelle; Widersprüche werden gemeldet, `strict` macht sie zu Fehlern. |
| **Domänendiagramme** | Übersicht, ein Diagramm je Aggregat und je Thema, Bereiche mit dem Weg vom Kommando über Use Case, Service und Port bis zur Wurzel. |
| **Adapterdiagramme** | Eingehend mit API, Services, API-Modellen und Mappern; ausgehend mit Ports, Repositories, Entities, Tabellen und Fremdschlüsseln, auch aus Liquibase-Changelogs. |
| **Sequenzdiagramme** | Aufrufe eines Use Case bis zu den Adaptern, aus der Aufrufreihenfolge im Bytecode: die schreibenden Use Cases von Haus aus, mit `diagrams.allUseCases: true` auch die lesenden. |
| **Systemübersicht** | Komponentendiagramm und Kontextlandkarte mit der Art jeder Beziehung, über Anwendungen hinweg. Schnittstellen erkennt dddlens im Code: Spring MVC, Jakarta REST, Feign, `RestTemplate`, `WebClient`, JMS, Kafka, RabbitMQ, SmallRye Reactive Messaging, JPA, Spring Data, Panache, MyBatis, Spring JDBC, Javalin. |
| **Frontends** | Angular-Frontends in TypeScript, aus ihren Quellen gelesen: Routen, auch nachgeladene, Komponenten, Templates, Services, HTTP-Aufrufe, NgRx-Actions und -Effects. Jeder Aufruf wird über eine Operation einer OpenAPI-Beschreibung dem Endpunkt einer Java-Anwendung zugeordnet; ungenutzte Operationen, Aufrufe ohne Endpunkt und nicht auflösbare Aufrufe werden Befunde. Das Frontend erscheint in der Systemübersicht mit den Verbindungen, die sein Code belegt, mit Diagrammen je Frontend und Route. |
| **Betriebssicht** | Wie die Anwendungen ausgeliefert werden: Argo-CD-Definitionen und Helm-Charts mit ihren Values je Umgebung, aus Git gelesen und lokal gerendert, jede Ressource einer Anwendung zugeordnet. Ressourcenbaum mit Icons, Konfigurationswerte je Umgebung mit einem Link zu jeder Stelle, aus der ein Wert kommt, Secrets nur mit Name und Schlüssel, Erreichbarkeit von außen, Netz- und Mesh-Regeln an den Verbindungen, Umgebungsmatrix, Vergleich zweier Umgebungen, Backstage-Katalog. Funktioniert auch offline aus lokalen Kopien der Repositorys. Siehe [docs/operations.md](docs/operations.md). |
| **Events und AsyncAPI** | Nachrichtenkanäle mit ihrem Ziel, auch über einen Konfigurationsschlüssel mit seinen Werten je Profil benannt; Verteilungsart und Subscription am Broker; SmallRye Reactive Messaging. AsyncAPI-Beschreibungen sind der Vertrag: Kanäle des Codes werden Vertragskanälen zugeordnet, Anwendungen und externe Systeme darüber verbunden, Abweichungen werden zu Befunden. Übergaben über Tabellen (eine Outbox) führen vom Kanal zurück zum Anwendungsfall, der ihn auslöst. Siehe [docs/events.md](docs/events.md). |
| **BPMN-Prozesse** | Liest die BPMN-2.0-Modelle einer Anwendung und weiterer Repositorys, bindet jeden Schritt an den Code, der ihn ausführt (Camunda 8: Job-Worker per Annotation, Anmeldung oder Konfigurationsmuster), folgt der Kette in Anwendungsfälle, Ports und Adapter, verbindet Nachrichten mit Kanälen und zeichnet die Modelle wie modelliert sowie eine Prozesslandkarte über Anwendungen hinweg. In der Web-UI führt jeder Schritt zu seinem Worker, Use Case und Code. Siehe [docs/processes.md](docs/processes.md). |
| **Container und Kubernetes** | Die Web-UI als Container-Image, gebaut mit einem Maven-Profil, auch auf einem eigenen Basis-Image, und vollständig offline mit ihren Erweiterungen; ein Helm-Chart betreibt sie als einen Pod mit Volume und dem Workspace aus einer ConfigMap. Auf einem Rechner liegt alles in einem zentralen Ordner, `~/.dddlens` oder `DDDLENS_HOME`; `dddlens install` richtet die Startskripte ein. Siehe [docs/kubernetes.md](docs/kubernetes.md). |
| **Teile und Bounded Contexts** | Jeder Typ wird einem Teil zugeordnet, die Beziehungen zwischen den Teilen kommen aus dem Code, Shared Kernels und fremde Konzepte werden markiert, jeder Teil bekommt ein Domänendiagramm. |
| **Bericht und Befunde** | `report.md` / `report.html` mit Rolle und Quelle jedes Typs; Typen ohne Rolle und Widersprüche als Befunde; der Build kann bei Fehlern scheitern. |
| **Architektur-Diff** | Vergleicht zwei Stände (Modell-Exporte oder Git-Stände): Typen, Rollen, Beziehungen, Ports, Schnittstellen, Tabellen, Befunde. Markdown für den Pull Request und JSON; `--fail-on` für die CI. |
| **Konfigurationsvorschlag** | `analyze` schlägt eine erste `dddlens.yaml` aus den Klassen oder Quellen vor; eine vorhandene bleibt unverändert. Auch die Frontends eines Workspace schlägt es vor, aus `package.json`, der Proxy-Konfiguration und den Generator-Skripten. |
| **Konventionen statt Einträge** | Zehn Konventionen decken ab, was die meisten Anwendungen gemeinsam haben: Regeln des Architekturprofils, technische Pakete, geschachtelte Typen, ein Paket je Teil, Teile abgeleitet aus Nutzung und Hauptgegenstand, Datenzugriff von Ports und Lesemodellen, Adaptergruppen, Aggregat-Flüsse, Vorgaben der Diagramme, Übergaben über Tabellen. Jede lässt sich abschalten. `dddlens config --effective` und die Web-UI zeigen die wirksame Konfiguration mit der Herkunft jedes Eintrags; `analyze` und „Beheben“ schreiben nur Abweichungen. |
| **Ohne Build, von außen** | Liest Java-Quellen und kompiliert sie selbst, auch aus einem Git-Repository an einem festen Commit. Ein Workspace dokumentiert mehrere Anwendungen in einem Lauf, ohne sie anzufassen. |
| **Web-UI** | Vom System über Teil, Use Case und Typ bis zum Code. Befunde korrigieren, Regeln mit Vorschau pflegen, volle Läufe als Commit festhalten, Kennzahlen-Historie, zwei Stände vergleichen, Assistent für neue Workspaces. Sichten für Frontends, Routen und Operationen; ein Use Case mit Linien zwischen den Kästen und jedem Aufruf bis zu seiner Codezeile; Prozesse mit ihrem modellierten Diagramm; Auslieferungen mit ihrem Ressourcenbaum und der Umgebungsmatrix. Eine Suche über den ganzen Workspace. |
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

## Weiter

Schnellstart, Konfiguration, Web-UI, Workspaces, Ausgaben und Module beschreibt das englische [README](README.md);
die ausführliche Dokumentation liegt unter [docs/](docs/) und ist englisch.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).
