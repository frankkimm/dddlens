package de.kimmlingen.dddlens.adapter.out.output.page;

import de.kimmlingen.dddlens.domain.documentation.Text;
import de.kimmlingen.dddlens.domain.documentation.TextKey;
import java.util.EnumMap;
import java.util.Map;

/**
 * The fixed texts of the pages in English and German.
 */
public final class PageTexts {

    private static final Map<TextKey, String> EN = new EnumMap<>(TextKey.class);

    private static final Map<TextKey, String> DE = new EnumMap<>(TextKey.class);

    static {
        both(TextKey.PAGE_APPLICATION, "{0} – architecture", "{0} – Architektur");
        both(TextKey.PAGE_SYSTEM, "{0} – system", "{0} – System");
        both(TextKey.SECTION_OVERVIEW, "Overview", "Überblick");
        both(TextKey.SECTION_PARTS, "Parts", "Teile");
        both(TextKey.SECTION_MODULES, "Modules", "Module");
        both(TextKey.SECTION_DOMAIN, "Domain", "Domäne");
        both(TextKey.SECTION_USE_CASES, "Use cases", "Anwendungsfälle");
        both(TextKey.SECTION_PORTS_AND_ADAPTERS, "Ports and adapters", "Ports und Adapter");
        both(TextKey.SECTION_INTERFACES, "Interfaces", "Schnittstellen");
        both(TextKey.SECTION_PERSISTENCE, "Persistence", "Persistenz");
        both(TextKey.SECTION_FINDINGS, "Findings", "Befunde");
        both(TextKey.SECTION_CONTEXT, "Context", "Kontext");
        both(TextKey.SECTION_SYSTEMS, "Systems", "Systeme");
        both(TextKey.SECTION_RELATIONS, "Relations", "Beziehungen");
        both(TextKey.SECTION_APPLICATIONS, "Applications", "Anwendungen");
        both(TextKey.SECTION_UNUSED_INTERFACES, "Interfaces without a known consumer",
            "Schnittstellen ohne bekannten Nutzer");
        both(TextKey.SECTION_SYSTEM_FINDINGS, "Findings", "Befunde");
        both(TextKey.SUB_PART, "{0}", "{0}");
        both(TextKey.SUB_AGGREGATE, "Aggregate {0}", "Aggregat {0}");
        both(TextKey.SUB_ADAPTER, "Adapter {0}", "Adapter {0}");
        both(TextKey.SUB_USE_CASE, "{0}", "{0}");
        both(TextKey.SUB_INBOUND, "Inbound", "Eingehend");
        both(TextKey.SUB_OUTBOUND, "Outbound", "Ausgehend");
        both(TextKey.SUB_OFFERED, "Offered: {0}", "Angeboten: {0}");
        both(TextKey.SUB_ENDPOINTS, "Endpoints", "Endpunkte");
        both(TextKey.SUB_USED, "Used", "Genutzt");
        both(TextKey.SUB_CHANNELS, "Message channels", "Nachrichtenkanäle");
        both(TextKey.SUB_HANDOVERS, "Handover paths", "Übergabewege");
        both(TextKey.HANDOVERS_INTRO, "Over tables up to the channel: who starts the path and who hands over what.",
            "Über Tabellen bis zum Kanal: wer den Weg anstößt und wer was übergibt.");
        both(TextKey.HANDOVER_PATH, "Path to {0}", "Weg zu {0}");
        both(TextKey.HANDOVER_TRIGGERS, "Triggers: ", "Auslöser: ");
        both(TextKey.HANDOVER_WITHOUT_TRIGGER, "only in a circle, without a trigger", "nur im Kreis, ohne Auslöser");
        both(TextKey.HANDOVER_SERIALIZED, " (serialised: {0})", " (serialisiert: {0})");
        both(TextKey.SUB_WITHOUT_CONSUMER, "Without a known consumer", "Ohne bekannten Nutzer");
        both(TextKey.SUB_DOMAIN_SERVICES, "Domain services", "Domänendienste");
        both(TextKey.SUB_EVENTS, "Events", "Ereignisse");
        both(TextKey.SUB_APPLICATION_MODELS, "Application models", "Anwendungsmodelle");
        both(TextKey.SUB_FOREIGN_KEYS, "Foreign keys:", "Fremdschlüssel:");
        both(TextKey.COL_METRIC, "Metric", "Kennzahl");
        both(TextKey.COL_VALUE, "Value", "Wert");
        both(TextKey.COL_AGGREGATE, "Aggregate", "Aggregat");
        both(TextKey.COL_IDENTITY, "Identity", "Identität");
        both(TextKey.COL_ENTITIES, "Entities", "Entitäten");
        both(TextKey.COL_VALUES, "Values", "Werte");
        both(TextKey.COL_REPOSITORY, "Repository", "Repository");
        both(TextKey.COL_TYPE, "Type", "Typ");
        both(TextKey.COL_KIND, "Kind", "Art");
        both(TextKey.COL_PART, "Part", "Teil");
        both(TextKey.COL_USE_CASE, "Use case", "Anwendungsfall");
        both(TextKey.COL_INPUT, "Input", "Eingabe");
        both(TextKey.COL_IMPLEMENTED_BY, "Implemented by", "Umgesetzt von");
        both(TextKey.COL_OUTBOUND_PORTS, "Outbound ports", "Ausgehende Ports");
        both(TextKey.COL_ENDPOINTS, "Endpoints", "Endpunkte");
        both(TextKey.COL_PORT, "Port", "Port");
        both(TextKey.COL_ADAPTER, "Adapter", "Adapter");
        both(TextKey.COL_INTERFACE, "Interface", "Schnittstelle");
        both(TextKey.COL_ROLE, "Role", "Rolle");
        both(TextKey.COL_TARGET, "Target", "Ziel");
        both(TextKey.COL_OPERATION, "Operation", "Operation");
        both(TextKey.COL_METHOD, "Method", "Methode");
        both(TextKey.COL_PATH, "Path", "Pfad");
        both(TextKey.COL_CLIENT, "Client", "Client");
        both(TextKey.COL_COUNTERPART, "Counterpart", "Gegenstelle");
        both(TextKey.COL_CHANNEL, "Channel", "Kanal");
        both(TextKey.COL_TECHNOLOGY, "Technology", "Technik");
        both(TextKey.COL_DIRECTION, "Direction", "Richtung");
        both(TextKey.COL_TABLE, "Table", "Tabelle");
        both(TextKey.COL_PERSISTENCE_TYPE, "Persistence type", "Persistenz-Typ");
        both(TextKey.COL_FROM, "From", "Von");
        both(TextKey.COL_TO, "To", "Nach");
        both(TextKey.COL_SEVERITY, "Severity", "Stufe");
        both(TextKey.COL_CODE, "Code", "Code");
        both(TextKey.COL_MESSAGE, "Message", "Meldung");
        both(TextKey.COL_SYSTEM, "System", "System");
        both(TextKey.COL_DESCRIPTION, "Description", "Beschreibung");
        both(TextKey.COL_STATE, "State", "Zustand");
        both(TextKey.COL_ORIGIN, "Origin", "Herkunft");
        both(TextKey.COL_APPLICATION, "Application", "Anwendung");
        both(TextKey.COL_VERSION, "Version", "Version");
        both(TextKey.COL_REVISION, "Revision", "Stand");
        both(TextKey.COL_TYPES, "Types", "Typen");
        both(TextKey.COL_FINDINGS, "Findings", "Befunde");
        both(TextKey.COL_CLASSIFICATION, "Classification", "Einstufung");
        both(TextKey.METRIC_AGGREGATES, "Aggregates", "Aggregate");
        both(TextKey.METRIC_USE_CASES, "Use cases", "Anwendungsfälle");
        both(TextKey.METRIC_PORTS, "Inbound / outbound ports", "Eingehende / ausgehende Ports");
        both(TextKey.METRIC_ADAPTERS, "Inbound / outbound adapters", "Eingehende / ausgehende Adapter");
        both(TextKey.METRIC_TYPES, "Types / with role", "Typen / mit Rolle");
        both(TextKey.METRIC_FINDINGS, "Findings (error / warning / info)", "Befunde (Fehler / Warnung / Hinweis)");
        both(TextKey.METRIC_FILES, "Source files", "Quelldateien");
        both(TextKey.METRIC_LINES, "Lines of code (without blank lines)", "Codezeilen (ohne Leerzeilen)");
        both(TextKey.METRIC_LARGEST, "Largest classes (lines)", "Größte Klassen (Zeilen)");
        both(TextKey.METRIC_SYSTEM, "System", "System");
        both(TextKey.SYSTEM_OVERVIEW_LINK, "system overview", "Systemübersicht");
        both(TextKey.GENERATED_FROM, "{0} · dddlens {1}", "{0} · dddlens {1}");
        both(TextKey.KIND_READING, "reading", "lesend");
        both(TextKey.KIND_WRITING, "writing", "schreibend");
        both(TextKey.NO_ADAPTER_FOUND, "no adapter found", "kein Adapter gefunden");
        both(TextKey.UNKNOWN, "unknown", "unbekannt");
        both(TextKey.TABLES, "tables {0}", "Tabellen {0}");
        both(TextKey.DATABASE_TABLES_UNKNOWN, "Database access ({0}); the tables are unknown.",
            "Datenbankzugriff ({0}); die Tabellen sind unbekannt.");
        both(TextKey.EXTERNAL_SYSTEM, "{0} ({1})", "{0} ({1})");
        both(TextKey.CHANNEL, "channel {0}", "Kanal {0}");
        both(TextKey.SENT, "sent", "gesendet");
        both(TextKey.RECEIVED, "received", "empfangen");
        both(TextKey.CONSUMERS_NOT_DETERMINABLE, "The consumers of the interfaces cannot be determined.",
            "Die Nutzer der Schnittstellen lassen sich nicht bestimmen.");
        both(TextKey.CONSUMER_UNDETERMINED, "consumer undetermined", "Nutzer unbestimmt");
        both(TextKey.ALSO_IN_PARTS, "also in {0}", "auch in {0}");
        both(TextKey.LINK_SEQUENCE, "Sequence", "Sequenz");
        both(TextKey.LINK_VIEW, "view", "Sicht");
        both(TextKey.LINK_PAGE, "page", "Seite");
        both(TextKey.STATE_DOCUMENTED, "documented", "dokumentiert");
        both(TextKey.STATE_FAILED, "failed: {0} (page stale)", "gescheitert: {0} (Seite veraltet)");
        both(TextKey.STATE_PLANNED, "planned", "geplant");
        both(TextKey.STATE_EXISTING, "in use", "in Betrieb");
        both(TextKey.ORIGIN_DERIVED, "derived", "abgeleitet");
        both(TextKey.ORIGIN_DECLARED, "declared", "deklariert");
        both(TextKey.ORIGIN_CONFIGURATION, "configuration", "Konfiguration");
        both(TextKey.ORIGIN_CONTRACT, "contract", "Vertrag");
        both(TextKey.ORIGIN_WORKSPACE, "workspace", "Workspace");
        both(TextKey.CAPTION_CONTEXT_MAP, "Context map", "Context Map");
        both(TextKey.CAPTION_COMPONENTS, "Components", "Komponenten");
        both(TextKey.CAPTION_CONTRACT_CHANNEL, "Contract channel {0}", "Vertragskanal {0}");
        both(TextKey.CAPTION_DOMAIN_OVERVIEW, "Domain overview", "Domänenüberblick");
        both(TextKey.CAPTION_AGGREGATE, "Aggregate {0}", "Aggregat {0}");
        both(TextKey.CAPTION_USE_CASE, "Use case {0}", "Anwendungsfall {0}");
        both(TextKey.CAPTION_ADAPTERS, "{0}", "{0}");
        both(TextKey.CAPTION_ADAPTER, "Adapter {0}", "Adapter {0}");
        both(TextKey.CAPTION_PARTS, "Parts of the application", "Teile der Anwendung");
        both(TextKey.CAPTION_MODULES, "Maven modules of the application", "Maven-Module der Anwendung");
        both(TextKey.COL_MODULE, "Module", "Modul");
        both(TextKey.COL_LAYER, "Layer", "Schicht");
        both(TextKey.COL_DEPENDS_ON, "Depends on", "Hängt ab von");
        both(TextKey.LAYER_FROM_ROLES, "roles", "Rollen");
        both(TextKey.LAYER_CONFIGURED, "configuration", "Konfiguration");
        both(TextKey.MODULE_NOT_ANALYSED, "not analysed", "nicht analysiert");
        both(TextKey.MODULE_LAYER_INBOUND_ADAPTER, "Inbound adapters", "Eingehende Adapter");
        both(TextKey.MODULE_LAYER_APPLICATION, "Application", "Application");
        both(TextKey.MODULE_LAYER_DOMAIN, "Domain", "Domäne");
        both(TextKey.MODULE_LAYER_OUTBOUND_ADAPTER, "Outbound adapters", "Ausgehende Adapter");
        both(TextKey.MODULE_LAYER_CONFIGURATION, "Configuration", "Konfiguration");
        both(TextKey.MODULE_LAYER_MIXED, "Mixed", "Gemischt");
        both(TextKey.MODULE_LAYER_UNDETERMINED, "Undetermined", "Unbestimmt");
        both(TextKey.SEVERITY_ERROR, "error", "Fehler");
        both(TextKey.SEVERITY_WARNING, "warning", "Warnung");
        both(TextKey.SEVERITY_INFO, "info", "Hinweis");
        both(TextKey.SECTION_PROCESSES, "Processes", "Prozesse");
        both(TextKey.SUB_PROCESS, "{0} ({1})", "{0} ({1})");
        both(TextKey.PROCESSES_INTRO, "BPMN processes of the application: their versions, where they are deployed, and "
            + "for each element the work type it hands to code and the code that performs it.",
            "BPMN-Prozesse der Anwendung: ihre Fassungen, wo sie bereitgestellt werden, und je Element der "
                + "Auftragstyp, den es an Code übergibt, und der Code, der ihn ausführt.");
        both(TextKey.PROCESS_LEADING_DEPLOYED, "Leading version: {0}, deployed",
            "Führende Fassung: {0}, bereitgestellt");
        both(TextKey.PROCESS_LEADING, "Leading version: {0}, not deployed",
            "Führende Fassung: {0}, nicht bereitgestellt");
        both(TextKey.PROCESS_VERSION_DEPLOYED, "Version: {0}, deployed", "Fassung: {0}, bereitgestellt");
        both(TextKey.PROCESS_VERSION, "Version: {0}, not deployed", "Fassung: {0}, nicht bereitgestellt");
        both(TextKey.PROCESS_DEPLOYED_BY, "Deployed by: {0}", "Bereitgestellt von: {0}");
        both(TextKey.PROCESS_DELIVERED, "Delivered:", "Ausgeliefert:");
        both(TextKey.COL_DELIVERY, "Delivery", "Auslieferung");
        both(TextKey.COL_RELEASE, "Release", "Release");
        both(TextKey.PROCESS_STEP_CALLS, "Calls of other systems:", "Aufrufe anderer Systeme:");
        both(TextKey.COL_CALLS, "Calls", "Ruft auf");
        both(TextKey.COL_INTERFACE_OR_CHANNEL, "Interface or channel", "Schnittstelle oder Kanal");
        both(TextKey.CAPTION_PROCESS, "Drawing of {0}", "Zeichnung von {0}");
        both(TextKey.PROCESS_DIFFERENCE, "Only in some versions: {0}", "Nur in einigen Fassungen: {0}");
        both(TextKey.COL_ELEMENT, "Element", "Element");
        both(TextKey.COL_WORK_TYPE, "Work type", "Auftragstyp");
        both(TextKey.COL_PERFORMER, "Performer", "Ausführer");
        both(TextKey.COL_DETAILS, "Details", "Details");
        both(TextKey.COL_SENDERS, "Sent by", "Gesendet von");
        both(TextKey.COL_ERROR, "Error", "Fehler");
        both(TextKey.COL_THROWERS, "Thrown by", "Geworfen von");
        both(TextKey.COL_VARIABLE, "Variable", "Variable");
        both(TextKey.COL_READERS, "Read by", "Gelesen von");
        both(TextKey.COL_WRITERS, "Written by", "Geschrieben von");
        both(TextKey.SECTION_PROCESS_MAP, "Process map", "Prozesslandkarte");
        both(TextKey.CAPTION_PROCESS_MAP, "Processes of the applications", "Prozesse der Anwendungen");
        both(TextKey.COL_PROCESS, "Process", "Prozess");
        both(TextKey.COL_PERFORMED_BY, "Performed by", "Ausgeführt von");
        both(TextKey.COL_REACHES, "Calls", "Ruft auf");
        both(TextKey.COL_STARTS, "Starts", "Startet");
        both(TextKey.COL_MESSAGES, "Messages to", "Nachrichten an");
        both(TextKey.SECTION_DEPLOYMENT, "Operations", "Betrieb");
        both(TextKey.SECTION_ENVIRONMENT_PROPERTIES, "Properties per environment", "Eigenschaften je Umgebung");
        both(TextKey.SECTION_SYSTEM_DEPLOYMENT, "Operations", "Betrieb");
        both(TextKey.SECTION_CATALOG, "Catalogue", "Katalog");
        both(TextKey.COL_ENVIRONMENT, "Environment", "Umgebung");
        both(TextKey.COL_CHART, "Chart", "Chart");
        both(TextKey.COL_IMAGES, "Images", "Images");
        both(TextKey.COL_NAMESPACE, "Namespace", "Namespace");
        both(TextKey.COL_RESOURCES, "Resources", "Ressourcen");
        both(TextKey.DEPLOYMENT_NOT_RENDERED, "not rendered", "nicht gerendert");
        both(TextKey.CAPTION_RESOURCE_TREE, "Resources of {0} in {1}", "Ressourcen von {0} in {1}");
        both(TextKey.COL_ENTRY, "Entry", "Eintrag");
        both(TextKey.COL_OWNER, "Owner", "Verantwortlich");
        both(TextKey.COL_FILE, "File", "Datei");
        both(TextKey.COL_LINKS, "Links", "Links");
        both(TextKey.COL_WORKLOAD, "Workload", "Workload");
        both(TextKey.COL_REPLICAS, "Replicas", "Replikas");
        both(TextKey.COL_LIMITS, "Limits", "Limits");
        both(TextKey.COL_PROBES, "Probes", "Probes");
        both(TextKey.COL_ACCESS, "Access", "Zugang");
        both(TextKey.COL_HOSTS, "Hosts", "Hosts");
        both(TextKey.COL_OPERATIONS, "Operations", "Operationen");
        both(TextKey.COL_MANAGEMENT, "Management endpoints", "Verwaltungsendpunkte");
        both(TextKey.REACH_NO_OPERATION, "no known operation", "keine bekannte Operation");
        both(TextKey.REACH_MANAGEMENT, "reachable from outside", "von außen erreichbar");
        both(TextKey.MESH_INTRO, "Network and mesh: rules at the connections of the system",
            "Netz und Mesh: Regeln an den Verbindungen des Systems");
        both(TextKey.PROCESS_ENVIRONMENTS_INTRO, "Processes in the environments: the version of the application that"
            + " delivers each process; a version that differs from the environment before is marked",
            "Prozesse in den Umgebungen: die Version der Anwendung, die den Prozess ausliefert; eine Version, die von"
                + " der Umgebung davor abweicht, ist markiert");
        both(TextKey.VERSION_DIFFERS, "{0} (differs)", "{0} (abweichend)");
        both(TextKey.ENVIRONMENT_GROUP, "{0} – {1} environments", "{0} – {1} Umgebungen");
        both(TextKey.ENVIRONMENT_GROUP_CLUSTER, "Cluster {0} – {1} environments", "Cluster {0} – {1} Umgebungen");
        both(TextKey.ENVIRONMENT_GROUP_FOLDER, "Folder {0} – {1} environments", "Ordner {0} – {1} Umgebungen");
        both(TextKey.ENVIRONMENT_GROUP_WITHOUT_CLUSTER, "Without cluster – {0} environments",
            "Ohne Cluster – {0} Umgebungen");
        both(TextKey.ENVIRONMENT_GROUP_FURTHER, "Further environments – {0}", "Weitere Umgebungen – {0}");
        both(TextKey.COL_RULE, "Rule", "Regel");
        both(TextKey.COL_RULE_RESOURCE, "Resource", "Ressource");
        both(TextKey.MESH_PERMISSION, "permission to call", "Aufrufberechtigung");
        both(TextKey.MESH_EXTERNAL, "host outside", "Ziel außerhalb");
        both(TextKey.MESH_CONNECTION, "connection rule", "Verbindungsregel");
        both(TextKey.MESH_NETWORK, "network rule", "Netzregel");
        both(TextKey.SECTION_API_CONTRACTS, "Interface specifications", "Schnittstellenverträge");
        both(TextKey.COL_SPECIFICATION, "Specification", "Spezifikation");
        both(TextKey.COL_PROVIDERS, "Provided by", "Angeboten von");
        both(TextKey.COL_USERS, "Used by", "Genutzt von");
        both(TextKey.COL_DEVIATIONS, "Deviations", "Abweichungen");
        both(TextKey.USER_DECLARED, "{0} (declared)", "{0} (deklariert)");
        both(TextKey.USER_DECLARED_WITHOUT_CLIENT, "{0} (declared, no client in the code)",
            "{0} (deklariert, kein Client im Code)");
        both(TextKey.DEVIATION_OPERATIONS_WITHOUT_ENDPOINT, "{0}: {1} operations without endpoint",
            "{0}: {1} Operationen ohne Endpunkt");
        both(TextKey.DEVIATION_ENDPOINTS_WITHOUT_CONTRACT, "{0}: {1} endpoints without specification",
            "{0}: {1} Endpunkte ohne Spezifikation");
        both(TextKey.DEVIATION_UNUSED, "not used", "nicht genutzt");
        both(TextKey.DEVIATION_CONSUMED_WITHOUT_CLIENT, "{0}: declared as user, no client",
            "{0}: als Nutzer deklariert, kein Client");
        both(TextKey.COL_PRODUCT_SYSTEM, "System", "System");
        both(TextKey.COL_COLOR, "Colour", "Farbe");
        both(TextKey.SYSTEM_NONE, "without system", "ohne Systemangabe");
        both(TextKey.SYSTEM_LEGEND_NOTE, "Each box is a bounded context of its own; the colour of its outline shows"
            + " the system it belongs to", "Jeder Kasten ist ein eigener Bounded Context; die Farbe der Kontur zeigt"
            + " das System, zu dem er gehört");
        both(TextKey.ORIGIN_CATALOG, "catalogue", "Katalog");
        both(TextKey.COL_PROPERTY, "Property", "Eigenschaft");
        both(TextKey.PROPERTY_FROM_FILE, "configuration file {1}, profile {0}",
            "Konfigurationsdatei {1}, Profil {0}");
        both(TextKey.PROPERTY_FROM_PROFILE, "configuration, profile {0}", "Konfiguration, Profil {0}");
        both(TextKey.PROPERTY_FROM_VARIABLE, "variable {0} {1}", "Variable {0} {1}");
        both(TextKey.PROPERTY_WITHOUT_VALUE, "no value", "kein Wert");
        both(TextKey.PROPERTY_FROM_CODE_DEFAULT, "default in the code", "Default im Code");
        both(TextKey.COL_CONFIGURATION_FILE, "Configuration file", "Konfigurationsdatei");
        both(TextKey.COL_READ_BY, "Read by", "Liest");
        both(TextKey.PROPERTY_SECRET_VALUE, "(secret)", "(Secret)");
    }

    private PageTexts() {
    }

    private static void both(final TextKey key, final String english, final String german) {
        EN.put(key, english);
        DE.put(key, german);
    }

    /**
     * Returns a text in a language with its arguments inserted.
     *
     * @param text     the text
     * @param language {@code de} for German, otherwise English
     * @return the text
     */
    public static String of(final Text text, final String language) {
        if (text.literal() != null) {
            return text.literal();
        }
        String result = ("de".equals(language) ? DE : EN).get(text.key());
        for (int index = 0; index < text.arguments().size(); index++) {
            result = result.replace("{" + index + "}", text.arguments().get(index));
        }
        return result;
    }

    /**
     * Tells whether every key has a text in both languages.
     *
     * @return {@code true} if complete
     */
    public static boolean complete() {
        return EN.size() == TextKey.values().length && DE.size() == TextKey.values().length;
    }
}
