package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.List;
import java.util.Map;

/**
 * A view of the operations: the environment matrix, the tree of resources of an application in an environment, one
 * resource, or the icons of the kinds of resources.
 */
public sealed interface DeploymentView extends View permits DeploymentView.Overview, DeploymentView.Tree,
        DeploymentView.ResourceDetail, DeploymentView.Icons, DeploymentView.SourceFile, DeploymentView.Properties,
        DeploymentView.Reachability, DeploymentView.Mesh, DeploymentView.Comparison {

    /**
     * The environment matrix with the definitions and the catalogue.
     *
     * @param environments the environments, in their order
     * @param rows         one row per application, one cell per environment
     * @param processes    one row per process of a delivered application, with the cells of its application
     * @param definitions  the delivery definitions with their origin
     * @param catalog      the entries of the catalogue
     * @param findings     the findings about deliveries and catalogue
     * @param layout       whether the tables have one row per environment and how those are grouped
     */
    record Overview(List<EnvironmentColumn> environments, List<MatrixRow> rows, List<ProcessRow> processes,
            List<DefinitionRow> definitions, List<CatalogRow> catalog, List<FindingRow> findings,
            EnvironmentLayout layout) implements DeploymentView {
    }

    /**
     * The layout of the tables of the environments: from a threshold on one row per environment, in groups.
     *
     * @param rotated   whether the environments are rows
     * @param threshold from this number of environments on they are rows
     * @param basis     what they are grouped by: {@code NONE}, {@code CLUSTER}, {@code PREFIX} or {@code FOLDER}
     * @param groups    the groups in order
     */
    record EnvironmentLayout(boolean rotated, int threshold, String basis, List<EnvironmentGroup> groups) {
    }

    /**
     * Environments shown together.
     *
     * @param name         the cluster, prefix or folder; {@code null} for the environments without
     * @param environments the names of the environments in order
     */
    record EnvironmentGroup(String name, List<String> environments) {
    }

    /**
     * A process in the environments: what is delivered of the application that holds it, per environment.
     *
     * @param process     the process
     * @param application the application whose models hold it
     * @param cells       one cell per environment; {@code null} where the application is not delivered
     * @param differs     whether the versions differ between the environments
     */
    record ProcessRow(ElementRef process, ElementRef application, List<MatrixCell> cells, boolean differs) {
    }

    /**
     * An environment as a column of the matrix.
     *
     * @param id        its name
     * @param namespace its namespace; {@code null} if several
     * @param cluster   its cluster; {@code null} if unknown
     */
    record EnvironmentColumn(String id, String namespace, String cluster) {
    }

    /**
     * An application as a row of the matrix.
     *
     * @param application the application
     * @param component   its entry in the catalogue; {@code null} without
     * @param system      the product system the catalogue names; {@code null} without; rows come grouped by it
     * @param cells       one cell per environment; {@code null} where it is not delivered
     */
    record MatrixRow(ElementRef application, String component, String system, List<MatrixCell> cells) {
    }

    /**
     * What is delivered of an application in an environment.
     *
     * @param environment the environment
     * @param charts      chart name and version per delivery
     * @param ref         the branch or tag of the first chart
     * @param commit      the commit of the first chart
     * @param images      the images of its workloads with their state
     * @param rendering   {@code RENDERED}, {@code NOT_RENDERED} or {@code NOT_IN_WORKSPACE}
     * @param resources   number of resources
     * @param findings    number of findings about its resources
     * @param differs     whether chart, version or images differ from the environment before
     */
    record MatrixCell(String environment, List<String> charts, String ref, String commit, List<String> images,
            String rendering, int resources, int findings, boolean differs) {
    }

    /**
     * A delivery definition.
     *
     * @param id      its name
     * @param kind    {@code SINGLE}, {@code GENERATED}, {@code AGGREGATE} or {@code WORKSPACE}
     * @param parent  the definition it comes from; {@code null} if none
     * @param origin  file and line of its definition
     * @param source  link into the source of the definition; {@code null} if unknown
     */
    record DefinitionRow(String id, String kind, String parent, String origin, SourceLink source) {
    }

    /**
     * An entry of the catalogue.
     *
     * @param kind        its kind
     * @param name        its name
     * @param title       its title
     * @param owner       who is responsible
     * @param system      the product system by the title of its entry, else by its name
     * @param application the application it stands for; {@code null} if none
     * @param file        where it is written
     * @param lifecycle   its lifecycle, e.g. {@code production}; {@code null} if none
     * @param provides    the interfaces it provides
     * @param consumes    the interfaces it consumes
     * @param links       its links as title and address
     * @param area        the business area: its own, else the one of its product system; {@code null} if none
     * @param systemLinks the links of its product system, looked up by name
     * @param areaLinks   the links of its business area, looked up by name
     * @param specification for an interface: the specification its definition was read into; {@code null} if none
     */
    record CatalogRow(String kind, String name, String title, String owner, String system, ElementRef application,
            String file, String lifecycle, List<String> provides, List<String> consumes, List<CatalogLink> links,
            String area, List<CatalogLink> systemLinks, List<CatalogLink> areaLinks, ElementRef specification) {
    }

    /**
     * A link of an entry of the catalogue.
     *
     * @param title its title
     * @param url   its address
     */
    record CatalogLink(String title, String url) {
    }

    /**
     * A finding.
     *
     * @param severity    its severity
     * @param category    its category, e.g. {@code workload-without-probes}
     * @param code        its code
     * @param application the application it concerns
     * @param subject     what it concerns
     * @param message     the message
     */
    record FindingRow(String severity, String category, String code, String application, String subject,
            String message) {
    }

    /**
     * The tree of resources of an application in an environment.
     *
     * @param environment  the environment
     * @param application  the application
     * @param environments the environments the application is delivered in, for switching
     * @param sources      the cards of definition, chart and values, in order
     * @param frames       one frame per namespace
     * @param edges        the connections between the cards
     * @param files        the files of the last full run that show the tree
     */
    record Tree(String environment, ElementRef application, List<String> environments, List<TreeCard> sources,
            List<TreeFrame> frames, List<TreeEdge> edges, List<ApplicationCard.FileLink> files)
        implements DeploymentView {
    }

    /**
     * A card of the tree.
     *
     * @param id         its identifier, e.g. {@code shop-test/Deployment/order} for a resource
     * @param kind       the kind it shows, also the name of its icon
     * @param name       its name
     * @param lines      up to two lines about it
     * @param findings   the categories of findings about it
     * @param targetKind {@code NONE}, {@code SOURCE} or {@code APPLICATION}
     * @param targetKey  the application for {@code APPLICATION}; empty otherwise
     * @param source     the place in the sources for {@code SOURCE}; {@code null} otherwise
     */
    record TreeCard(String id, String kind, String name, List<String> lines, List<String> findings,
            String targetKind, String targetKey, SourceLink source) {
    }

    /**
     * The frame of a namespace with one row per group of resources.
     *
     * @param namespace the namespace
     * @param rows      the rows in the fixed order of the groups
     */
    record TreeFrame(String namespace, List<TreeRow> rows) {
    }

    /**
     * A row of resources of one group.
     *
     * @param group the group, e.g. {@code WORKLOAD}
     * @param cards the resources
     */
    record TreeRow(String group, List<TreeCard> cards) {
    }

    /**
     * A connection between two cards, or from a card to a namespace ({@code namespace:<name>}).
     *
     * @param from  identifier of the card it starts at
     * @param to    identifier of the card or namespace it ends at
     * @param label its label; empty without
     */
    record TreeEdge(String from, String to, String label) {
    }

    /**
     * One resource.
     *
     * @param environment the environment
     * @param application the application
     * @param kind        its kind
     * @param apiGroup    its API group
     * @param name        its name
     * @param namespace   its namespace
     * @param labels      its labels
     * @param references  the resources it names, as {@code Kind/name}
     * @param template    the template it was rendered from
     * @param line        the line of the template
     * @param concept     what it means, e.g. {@code workload}
     * @param details     the facts of the concept as label and text, in order; secrets only with names and keys
     * @param source      link into the template; {@code null} if unknown
     * @param findings    the findings about it
     * @param manifest    the rendered document as YAML, data of secrets masked; empty if unknown
     */
    record ResourceDetail(String environment, ElementRef application, String kind, String apiGroup, String name,
            String namespace, Map<String, String> labels, List<String> references, String template, int line,
            String concept, List<Fact> details, SourceLink source, List<FindingRow> findings, String manifest)
        implements DeploymentView {
    }

    /**
     * A fact about a resource.
     *
     * @param label what it is
     * @param value its value as text
     */
    record Fact(String label, String value) {
    }

    /**
     * A place in a source.
     *
     * @param repository the repository
     * @param ref        branch or tag
     * @param commit     commit; {@code null} if unknown
     * @param path       the file in the repository
     * @param line       the line; {@code 0} for the file
     * @param web        the page of the file on its Git host at the commit; {@code null} for an unknown host
     */
    record SourceLink(String repository, String ref, String commit, String path, int line, String web) {
    }

    /**
     * A file of a copy of a repository fetched for the deliveries, read-only.
     *
     * @param repository address of the repository as named
     * @param ref        branch, tag or commit as named
     * @param commit     the commit of the copy; {@code null} if not known
     * @param path       the file in the repository
     * @param text       its text
     * @param web        the page of the file on its Git host at the commit; {@code null} for an unknown host
     */
    record SourceFile(String repository, String ref, String commit, String path, String text, String web)
        implements DeploymentView {
    }

    /**
     * The icons of the kinds of resources.
     *
     * @param icons per kind: origin and the icon in two sizes
     */
    record Icons(Map<String, Icon> icons) implements DeploymentView {
    }

    /**
     * An icon.
     *
     * @param origin {@code OFFICIAL} or {@code OWN}
     * @param svg    the icon
     * @param small  the icon for small sizes
     */
    record Icon(String origin, String svg, String small) {
    }

    /**
     * The values of the properties of an application per environment.
     *
     * @param application  the application
     * @param environments the environments it is delivered to, in their order
     * @param rows         one row per property
     * @param findings     the properties without value
     */
    record Properties(ElementRef application, List<String> environments, List<PropertyRow> rows,
            List<FindingRow> findings) implements DeploymentView {
    }

    /**
     * A property with its value per environment.
     *
     * @param key      its key
     * @param channels the channels it names
     * @param values   one value per environment of the view, in its order
     * @param readers  the places in the code that read it, each a reference to its class labelled with class and
     *                 member, e.g. {@code OrderClient.timeout}
     * @param readerSources the line of each reader in the sources of the application, in the order of the readers;
     *                 empty if the sources are not known
     * @param readersInModel whether the class of each reader is in the model of the application, in the order of the
     *                 readers; a reader outside it, e.g. in an ignored package, is shown without a link to its view;
     *                 empty if the model is not known
     */
    record PropertyRow(String key, List<String> channels, List<PropertyCell> values, List<ElementRef> readers,
            List<SourceLink> readerSources, List<Boolean> readersInModel) {

        /**
         * Creates a row whose readers have no known lines.
         *
         * @param key      its key
         * @param channels the channels
         * @param values   the values
         * @param readers  the readers
         */
        public PropertyRow(final String key, final List<String> channels, final List<PropertyCell> values,
                final List<ElementRef> readers) {
            this(key, channels, values, readers, List.of(), List.of());
        }
    }

    /**
     * The value of a property in one environment and the way it takes.
     *
     * @param environment the environment
     * @param profile     the profile of the configuration files there
     * @param value       the value; {@code null} without one or from a secret
     * @param source      {@code VARIABLE}, {@code CONFIGURATION}, {@code SECRET}, {@code FILE} or {@code NONE}
     * @param variable    the environment variable it comes through; empty if none
     * @param holder      the configuration or secret with its key; empty if none
     * @param origins     the lines of the files of values that set it, the last one wins
     * @param place       where the configuration files of the application write the value, as {@code file:line};
     *                    empty if unknown
     * @param entries     the entries of the templates of the chart the value passes: the variable of the workload and
     *                    the key of the configuration
     * @param configuration the line of {@code place} in the sources of the application; {@code null} if unknown
     */
    record PropertyCell(String environment, String profile, String value, String source, String variable,
            String holder, List<SourceLink> origins, String place, List<SourceLink> entries,
            SourceLink configuration) {

        /**
         * Returns the cell with the line of its place in the sources of the application.
         *
         * @param link the line, or {@code null}
         * @return the cell
         */
        public PropertyCell withConfiguration(final SourceLink link) {
            return new PropertyCell(environment, profile, value, source, variable, holder, origins, place, entries,
                link);
        }
    }

    /**
     * The paths from outside to the operations of applications per environment.
     *
     * @param application the application; {@code null} for all applications
     * @param rows        one row per rule of an access and application
     * @param findings    accesses without endpoint and management endpoints reachable from outside
     */
    record Reachability(ElementRef application, List<AccessRow> rows, List<FindingRow> findings)
            implements DeploymentView {
    }

    /**
     * A rule of an access from outside and what it reaches.
     *
     * @param application the application reached
     * @param environment the environment
     * @param access      the access as kind and name, e.g. {@code Ingress/shop}
     * @param hosts       its hosts
     * @param path        the path or prefix of the rule
     * @param operations  the operations reached, as {@code METHOD /path}
     * @param management  whether management endpoints are reached
     * @param endpoints   the endpoints of offered interfaces that the operations are, each labelled with the operation
     *                    as reached; operations without a known interface are left out
     */
    record AccessRow(ElementRef application, String environment, String access, List<String> hosts, String path,
            List<String> operations, boolean management, List<ElementRef> endpoints) {

        /**
         * Copies the lists.
         *
         * @param application the application reached
         * @param environment the environment
         * @param access      the access
         * @param hosts       its hosts
         * @param path        the path or prefix of the rule
         * @param operations  the operations reached
         * @param management  whether management endpoints are reached
         * @param endpoints   the endpoints; {@code null} becomes empty
         */
        public AccessRow {
            endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
        }

        /**
         * The same row with the endpoints of the operations.
         *
         * @param found the endpoints
         * @return the row
         */
        public AccessRow withEndpoints(final List<ElementRef> found) {
            return new AccessRow(application, environment, access, hosts, path, operations, management, found);
        }
    }

    /**
     * The rules of network and mesh at the connections of the system per environment.
     *
     * @param rows     one row per rule at a connection
     * @param findings calls without permission, permissions without call and retries or time limits set twice
     */
    record Mesh(List<MeshRow> rows, List<FindingRow> findings) implements DeploymentView {
    }

    /**
     * A rule of network or mesh at a connection.
     *
     * @param from        the calling participant
     * @param to          the called participant or host
     * @param environment the environment
     * @param kind        the kind of rule: {@code PERMISSION}, {@code EXTERNAL}, {@code CONNECTION} or
     *                    {@code NETWORK}
     * @param text        short description, e.g. {@code 3 retries, timeout 2s}
     * @param resource    the resource that holds the rule as kind and name
     */
    record MeshRow(String from, String to, String environment, String kind, String text, String resource) {
    }

    /**
     * The differences of what is delivered of an application in two environments: charts, images, values of the
     * configuration (secrets only by their source) and resources.
     *
     * @param application  the application
     * @param from         the first environment
     * @param to           the second environment
     * @param environments the environments the application is delivered to, for the choice of the comparison
     * @param rows         the differences; empty if both are alike
     */
    record Comparison(ElementRef application, String from, String to, List<String> environments,
            List<DifferenceRow> rows) implements DeploymentView {
    }

    /**
     * A difference between two environments.
     *
     * @param aspect  {@code CHART}, {@code IMAGE}, {@code VALUE} or {@code RESOURCE}
     * @param subject the chart, workload, property or resource
     * @param before  the value in the first environment; {@code null} if absent there
     * @param after   the value in the second environment; {@code null} if absent there
     */
    record DifferenceRow(String aspect, String subject, String before, String after) {
    }
}
