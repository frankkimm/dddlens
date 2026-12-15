package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Texts and short names for the outputs of the system overview, in English or German.
 */
final class SystemTexts {

    private static final Map<String, String> GERMAN = Map.ofEntries(
        Map.entry("components", "System – Komponenten"),
        Map.entry("contextMap", "System – Context Map"),
        Map.entry("contractChannel", "Vertragskanal"),
        Map.entry("processMap", "System – Prozesslandkarte"),
        Map.entry("processPerforms", "führt aus"),
        Map.entry("processCalls", "ruft auf"),
        Map.entry("processStarts", "startet"),
        Map.entry("processNotDeployed", "nicht bereitgestellt"),
        Map.entry("processApplication", "Anwendung"),
        Map.entry("processExternal", "externes System"),
        Map.entry("report", "System – Bericht"),
        Map.entry("suggested", "Vorschlag"),
        Map.entry("back", "Zurück zum Bericht"),
        Map.entry("loading", "Diagramm wird gezeichnet …"),
        Map.entry("failed", "Das Diagramm konnte nicht gezeichnet werden:"),
        Map.entry("summary", "Zusammenfassung"),
        Map.entry("diagrams", "Diagramme"),
        Map.entry("rendering", "Darstellung"),
        Map.entry("interactive", "interaktiv (nomnoml)"),
        Map.entry("missing", "Das Bild konnte nicht erzeugt werden (siehe Befunde)."),
        Map.entry("participants", "Teilnehmer"),
        Map.entry("connections", "Verbindungen"),
        Map.entry("relationships", "Beziehungen der Context Map"),
        Map.entry("findings", "Befunde"),
        Map.entry("deployment", "Betrieb"),
        Map.entry("mesh", "Netz und Mesh: Regeln an den Verbindungen"),
        Map.entry("catalog", "Katalog"),
        Map.entry("catalogEntry", "Eintrag"),
        Map.entry("catalogSystem", "Produktsystem"),
        Map.entry("catalogOwner", "Verantwortlich"),
        Map.entry("catalogLifecycle", "Lebenszyklus"),
        Map.entry("catalogApis", "Schnittstellen (bietet an ← nutzt)"),
        Map.entry("catalogFile", "Datei"),
        Map.entry("catalogLinks", "Links"),
        Map.entry("meshEnvironment", "Umgebung"),
        Map.entry("meshKind", "Art"),
        Map.entry("meshRule", "Regel"),
        Map.entry("meshResource", "Ressource"),
        Map.entry("mesh.permission", "Aufrufberechtigung"),
        Map.entry("mesh.external", "Ziel außerhalb"),
        Map.entry("mesh.connection", "Verbindungsregel"),
        Map.entry("mesh.network", "Netzregel"),
        Map.entry("notRendered", "nicht gerendert"),
        Map.entry("frontends", "Frontends"),
        Map.entry("frontendSummary", "{0} Routen, {1} Aufrufe von Schnittstellen, {2} davon einer Operation "
            + "zugeordnet"),
        Map.entry("frontendSpecs", "Beschreibungen der Schnittstellen"),
        Map.entry("diagram", "Diagramm"),
        Map.entry("frontendOverview", "Übersicht des Frontends"),
        Map.entry("frontendProblems", "Nicht gelesen"),
        Map.entry("missingPackages", "Verwendete Pakete, deren Code fehlt"),
        Map.entry("route", "Route"),
        Map.entry("component", "Komponente"),
        Map.entry("calls", "Aufrufe"),
        Map.entry("element", "Stelle"),
        Map.entry("reason", "Grund"),
        Map.entry("unassigned", "keiner Anwendung zugeordnet"),
        Map.entry("name", "Name"),
        Map.entry("kind", "Art"),
        Map.entry("status", "Status"),
        Map.entry("offers", "bietet an"),
        Map.entry("uses", "nutzt"),
        Map.entry("from", "von"),
        Map.entry("to", "nach"),
        Map.entry("source", "Quelle"),
        Map.entry("origin", "Herkunft"),
        Map.entry("evidence", "Anzeichen"),
        Map.entry("overridden", "überstimmt"),
        Map.entry("severity", "Stufe"),
        Map.entry("category", "Kategorie"),
        Map.entry("subject", "Gegenstand"),
        Map.entry("message", "Meldung"),
        Map.entry("application", "Anwendung"),
        Map.entry("analysed", "analysiert"),
        Map.entry("notAnalysed", "nicht analysiert"),
        Map.entry("derived", "abgeleitet"),
        Map.entry("declared", "deklariert"),
        Map.entry("none", "keine"),
        Map.entry("noFindings", "Keine Befunde."),
        Map.entry("legend", "Legende"),
        Map.entry("legend.application", "analysierte Anwendung"),
        Map.entry("legend.notanalysed", "nicht analysierte Anwendung"),
        Map.entry("legend.frontend", "Frontend"),
        Map.entry("legend.partner", "Partnersystem"),
        Map.entry("legend.upstream", "U — Upstream (wird genutzt)"),
        Map.entry("legend.downstream", "D — Downstream (nutzt)"),
        Map.entry("legend.suggested", "? — von dddlens vorgeschlagen, nicht deklariert"),
        Map.entry("legend.derived", "-> aus dem Code abgeleitet"),
        Map.entry("legend.declared", "- - -> in der Workspace-Datei deklariert"),
        Map.entry("legend.open",
            "X? — Client ohne passende Schnittstelle; X ist das Partnersystem aus der Konfiguration, sonst der Client"),
        Map.entry("legend.context", "Bounded Context (Anwendung)"),
        Map.entry("legend.frame", "Rahmen — Anwendung mit mehreren Bounded Contexts"),
        Map.entry("legend.shared", "Shared Kernel (gelb) — gemeinsamer Teil der Bounded Contexts"),
        Map.entry("legend.conceptual", "verwendet Begriffe --> fachliche Abhängigkeit ohne Aufruf"),
        Map.entry("concepts", "verwendet Begriffe"),
        Map.entry("conceptual", "Fachliche Abhängigkeiten"),
        Map.entry("innerRelations", "Beziehungen der Bounded Contexts"),
        Map.entry("concept", "Begriffe"),
        Map.entry("usedBy", "verwendet von"),
        Map.entry("legend.planned", "geplantes System, noch nicht angeschlossen"),
        Map.entry("legend.noSystem", "ohne Systemangabe"),
        Map.entry("legend.systems", "Jeder Kasten ist ein eigener Bounded Context; die Farbe der Kontur zeigt das"
            + " System, zu dem er gehört"),
        Map.entry("legend.classification", "Einstufung"),
        Map.entry("legend.database", "Datenbank (aus dem Code erkannt: Art des Zugriffs an der Verbindung)"),
        Map.entry("legend.channel", "Nachrichtenkanal: Sender -> Kanal -> Empfänger"),
        Map.entry("legend.web", "(web) — Web-Oberfläche, liefert HTML-Seiten"),
        Map.entry("interfaces", "Angebotene HTTP-Schnittstellen"),
        Map.entry("channels", "Nachrichtenkanäle"),
        Map.entry("databases", "Datenbanken"),
        Map.entry("open", "Offen"),
        Map.entry("adapter", "Adapter"),
        Map.entry("endpoints", "Endpunkte"),
        Map.entry("technology", "Technik"),
        Map.entry("direction", "Richtung"),
        Map.entry("direction.in", "empfängt"),
        Map.entry("direction.out", "sendet"),
        Map.entry("access", "Zugriff"),
        Map.entry("location", "Fundstelle"),
        Map.entry("unnamed", "(ohne Namen)"),
        Map.entry("key", "Schlüssel"),
        Map.entry("values", "Werte je Profil"),
        Map.entry("profile.default", "ohne Profil"),
        Map.entry("environment", "Umgebungsvariable {0}"),
        Map.entry("source.code", "Code"),
        Map.entry("source.configuration", "Konfiguration"),
        Map.entry("source.workspace", "Workspace"),
        Map.entry("basis", "Grundlage"),
        Map.entry("contracts", "Verträge"),
        Map.entry("contract", "Vertragskanal"),
        Map.entry("specification", "Beschreibung"),
        Map.entry("address", "Adresse"),
        Map.entry("messages", "Nachrichten"),
        Map.entry("operations", "Operationen"),
        Map.entry("assigned", "Kanäle im Code"),
        Map.entry("assignment.workspace", "Workspace"),
        Map.entry("assignment.message-type", "Nachrichtentyp"),
        Map.entry("assignment.address", "Adresse"),
        Map.entry("operation.send", "sendet"),
        Map.entry("operation.receive", "empfängt"),
        Map.entry("classification.core", "«core» — Kerndomäne (kräftigere Farbe)"),
        Map.entry("classification.supporting", "«supporting» — unterstützende Subdomäne"),
        Map.entry("classification.generic", "«generic» — generische Subdomäne"),
        Map.entry("boundedContexts", "Bounded Contexts"),
        Map.entry("classification", "Einstufung"),
        Map.entry("planned", "geplant"),
        Map.entry("counts", "{0} Anwendung(en), {1} externe(s) System(e), {2} Verbindung(en), {3} Beziehung(en), "
            + "{4} Fehler, {5} Warnung(en), {6} Hinweis(e)"));

    private static final Map<String, String> ENGLISH = Map.ofEntries(
        Map.entry("components", "System – components"),
        Map.entry("contextMap", "System – context map"),
        Map.entry("contractChannel", "Contract channel"),
        Map.entry("processMap", "System – process map"),
        Map.entry("processPerforms", "performs"),
        Map.entry("processCalls", "calls"),
        Map.entry("processStarts", "starts"),
        Map.entry("processNotDeployed", "not deployed"),
        Map.entry("processApplication", "application"),
        Map.entry("processExternal", "external system"),
        Map.entry("report", "System – report"),
        Map.entry("suggested", "suggested"),
        Map.entry("back", "Back to the report"),
        Map.entry("loading", "Drawing the diagram …"),
        Map.entry("failed", "The diagram could not be drawn:"),
        Map.entry("summary", "Summary"),
        Map.entry("diagrams", "Diagrams"),
        Map.entry("rendering", "Rendering"),
        Map.entry("interactive", "interactive (nomnoml)"),
        Map.entry("missing", "The image could not be rendered (see the findings)."),
        Map.entry("participants", "Participants"),
        Map.entry("connections", "Connections"),
        Map.entry("relationships", "Relationships of the context map"),
        Map.entry("findings", "Findings"),
        Map.entry("deployment", "Operations"),
        Map.entry("mesh", "Network and mesh: rules at the connections"),
        Map.entry("catalog", "Catalogue"),
        Map.entry("catalogEntry", "Entry"),
        Map.entry("catalogSystem", "Product system"),
        Map.entry("catalogOwner", "Owner"),
        Map.entry("catalogLifecycle", "Lifecycle"),
        Map.entry("catalogApis", "Interfaces (provides ← consumes)"),
        Map.entry("catalogFile", "File"),
        Map.entry("catalogLinks", "Links"),
        Map.entry("meshEnvironment", "Environment"),
        Map.entry("meshKind", "Kind"),
        Map.entry("meshRule", "Rule"),
        Map.entry("meshResource", "Resource"),
        Map.entry("mesh.permission", "permission to call"),
        Map.entry("mesh.external", "host outside"),
        Map.entry("mesh.connection", "connection rule"),
        Map.entry("mesh.network", "network rule"),
        Map.entry("notRendered", "not rendered"),
        Map.entry("frontends", "Frontends"),
        Map.entry("frontendSummary", "{0} routes, {1} calls of interfaces, {2} of them matched with an operation"),
        Map.entry("frontendSpecs", "Descriptions of interfaces"),
        Map.entry("diagram", "Diagram"),
        Map.entry("frontendOverview", "Overview of the frontend"),
        Map.entry("frontendProblems", "Not read"),
        Map.entry("missingPackages", "Packages used whose code is missing"),
        Map.entry("route", "Route"),
        Map.entry("component", "Component"),
        Map.entry("calls", "Calls"),
        Map.entry("element", "Location"),
        Map.entry("reason", "Reason"),
        Map.entry("unassigned", "assigned to no application"),
        Map.entry("name", "Name"),
        Map.entry("kind", "Kind"),
        Map.entry("status", "Status"),
        Map.entry("offers", "offers"),
        Map.entry("uses", "uses"),
        Map.entry("from", "from"),
        Map.entry("to", "to"),
        Map.entry("source", "Source"),
        Map.entry("origin", "Origin"),
        Map.entry("evidence", "Evidence"),
        Map.entry("overridden", "overridden"),
        Map.entry("severity", "Severity"),
        Map.entry("category", "Category"),
        Map.entry("subject", "Subject"),
        Map.entry("message", "Message"),
        Map.entry("application", "application"),
        Map.entry("analysed", "analysed"),
        Map.entry("notAnalysed", "not analysed"),
        Map.entry("derived", "derived"),
        Map.entry("declared", "declared"),
        Map.entry("none", "none"),
        Map.entry("noFindings", "No findings."),
        Map.entry("legend", "Legend"),
        Map.entry("legend.application", "analysed application"),
        Map.entry("legend.notanalysed", "application not analysed"),
        Map.entry("legend.frontend", "front end"),
        Map.entry("legend.partner", "partner system"),
        Map.entry("legend.upstream", "U — upstream (is used)"),
        Map.entry("legend.downstream", "D — downstream (uses)"),
        Map.entry("legend.suggested", "? — suggested by dddlens, not declared"),
        Map.entry("legend.derived", "-> derived from the code"),
        Map.entry("legend.declared", "- - -> declared in the workspace file"),
        Map.entry("legend.open",
            "X? — client without matching interface; X is the partner system of its configuration, else the client"),
        Map.entry("legend.context", "Bounded context (application)"),
        Map.entry("legend.frame", "frame — application with several bounded contexts"),
        Map.entry("legend.shared", "shared kernel (yellow) — common part of the bounded contexts"),
        Map.entry("legend.conceptual", "uses concepts --> conceptual dependency without call"),
        Map.entry("concepts", "uses concepts"),
        Map.entry("conceptual", "Conceptual dependencies"),
        Map.entry("innerRelations", "Relationships of the bounded contexts"),
        Map.entry("concept", "Concepts"),
        Map.entry("usedBy", "used by"),
        Map.entry("legend.planned", "planned system, not connected yet"),
        Map.entry("legend.noSystem", "without system"),
        Map.entry("legend.systems", "Each box is a bounded context of its own; the color of its outline shows the"
            + " system it belongs to"),
        Map.entry("legend.classification", "Classification"),
        Map.entry("legend.database", "database (found in the code: kind of access on the connection)"),
        Map.entry("legend.channel", "message channel: sender -> channel -> receiver"),
        Map.entry("legend.web", "(web) — web user interface, delivers HTML pages"),
        Map.entry("interfaces", "Offered HTTP interfaces"),
        Map.entry("channels", "Message channels"),
        Map.entry("databases", "Databases"),
        Map.entry("open", "Open"),
        Map.entry("adapter", "Adapter"),
        Map.entry("endpoints", "Endpoints"),
        Map.entry("technology", "Technology"),
        Map.entry("direction", "Direction"),
        Map.entry("direction.in", "receives"),
        Map.entry("direction.out", "sends"),
        Map.entry("access", "Access"),
        Map.entry("location", "Location"),
        Map.entry("unnamed", "(no name)"),
        Map.entry("key", "Key"),
        Map.entry("values", "Values per profile"),
        Map.entry("profile.default", "without profile"),
        Map.entry("environment", "environment variable {0}"),
        Map.entry("source.code", "code"),
        Map.entry("source.configuration", "configuration"),
        Map.entry("source.workspace", "workspace"),
        Map.entry("basis", "Basis"),
        Map.entry("contracts", "Contracts"),
        Map.entry("contract", "Contract channel"),
        Map.entry("specification", "Description"),
        Map.entry("address", "Address"),
        Map.entry("messages", "Messages"),
        Map.entry("operations", "Operations"),
        Map.entry("assigned", "Channels in the code"),
        Map.entry("assignment.workspace", "workspace"),
        Map.entry("assignment.message-type", "message type"),
        Map.entry("assignment.address", "address"),
        Map.entry("operation.send", "sends"),
        Map.entry("operation.receive", "receives"),
        Map.entry("classification.core", "«core» — core domain (stronger colour)"),
        Map.entry("classification.supporting", "«supporting» — supporting subdomain"),
        Map.entry("classification.generic", "«generic» — generic subdomain"),
        Map.entry("boundedContexts", "Bounded contexts"),
        Map.entry("classification", "Classification"),
        Map.entry("planned", "planned"),
        Map.entry("counts", "{0} application(s), {1} external system(s), {2} connection(s), {3} relationship(s), "
            + "{4} error(s), {5} warning(s), {6} note(s)"));

    private final Map<String, String> texts;
    private final String language;

    private SystemTexts(final String language) {
        this.language = "de".equals(language) ? "de" : "en";
        this.texts = "de".equals(this.language) ? GERMAN : ENGLISH;
    }

    /**
     * Texts for the language of the settings.
     *
     * @param settings settings of the system
     * @return the texts; English unless German is set
     */
    static SystemTexts of(final SystemSettings settings) {
        return new SystemTexts(settings.language());
    }

    String language() {
        return language;
    }

    String get(final String key) {
        return texts.getOrDefault(key, key);
    }

    /**
     * Label of the kind of a relationship, with a mark for a suggestion.
     *
     * @param relation the relationship
     * @return the label; empty without kind
     */
    String kind(final ContextRelation relation) {
        if (relation.kind() == null) {
            return "";
        }
        return relation.origin() == Origin.SUGGESTED
            ? relation.kind().label() + " (" + get("suggested") + ")" : relation.kind().label();
    }

    /**
     * Short label of the kind of a relationship in the context map, e.g. {@code ACL}, with {@code ?} for a
     * suggestion; the legend explains it.
     *
     * @param relation the relationship
     * @return the short label; empty without kind
     */
    String shortKind(final ContextRelation relation) {
        if (relation.kind() == null) {
            return "";
        }
        return abbreviation(relation.kind()) + (relation.origin() == Origin.SUGGESTED ? "?" : "");
    }

    /**
     * Abbreviation of a kind of relationship as usual in context maps.
     *
     * @param kind the kind
     * @return e.g. {@code ACL} for the Anticorruption Layer
     */
    static String abbreviation(final RelationKind kind) {
        return switch (kind) {
            case PARTNERSHIP -> "P";
            case SHARED_KERNEL -> "SK";
            case CUSTOMER_SUPPLIER -> "C/S";
            case CONFORMIST -> "CF";
            case ANTICORRUPTION_LAYER -> "ACL";
            case OPEN_HOST_SERVICE -> "OHS";
            case PUBLISHED_LANGUAGE -> "PL";
        };
    }

    /**
     * Short names that are unique among the given types: the simple name, or as many package segments in front as
     * needed.
     *
     * @param types the types
     * @return type to short name
     */
    static Map<TypeRef, String> shortNames(final Collection<TypeRef> types) {
        final List<TypeRef> distinct = new ArrayList<>(new TreeSet<>(types));
        final Map<TypeRef, String> result = new HashMap<>();
        for (final TypeRef type : distinct) {
            final String[] parts = type.qualifiedName().split("\\.");
            for (int count = 1; count <= parts.length; count++) {
                final String candidate = String.join(".", List.of(parts).subList(parts.length - count, parts.length));
                final long clashes = distinct.stream().filter(other -> !other.equals(type))
                    .filter(other -> other.qualifiedName().equals(candidate)
                        || other.qualifiedName().endsWith("." + candidate))
                    .count();
                if (clashes == 0 || count == parts.length) {
                    result.put(type, candidate);
                    break;
                }
            }
        }
        return result;
    }
}
