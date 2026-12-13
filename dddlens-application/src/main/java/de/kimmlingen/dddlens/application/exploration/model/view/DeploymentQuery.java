package de.kimmlingen.dddlens.application.exploration.model.view;

/**
 * Which view of the operations of the open workspace to load.
 */
public sealed interface DeploymentQuery extends ViewQuery permits DeploymentQuery.Overview,
        DeploymentQuery.Tree, DeploymentQuery.Resource, DeploymentQuery.Icons,
        DeploymentQuery.Source, DeploymentQuery.Properties, DeploymentQuery.Reachability, DeploymentQuery.Mesh,
        DeploymentQuery.Comparison {

    /**
     * The environment matrix with the definitions and the catalogue.
     */
    record Overview() implements DeploymentQuery {
    }

    /**
     * The tree of resources of an application in an environment.
     *
     * @param environment the environment
     * @param application the application
     */
    record Tree(String environment, String application) implements DeploymentQuery {
    }

    /**
     * One resource of the tree of an application in an environment.
     *
     * @param environment the environment
     * @param application the application
     * @param namespace   the namespace of the resource
     * @param kind        its kind
     * @param name        its name
     */
    record Resource(String environment, String application, String namespace, String kind, String name)
        implements DeploymentQuery {
    }

    /**
     * The icons of the kinds of resources.
     */
    record Icons() implements DeploymentQuery {
    }

    /**
     * A file of a copy of a repository fetched for the deliveries.
     *
     * @param repository address of the repository as named in the deliveries
     * @param ref        branch, tag or commit as named
     * @param path       the file in the repository
     */
    record Source(String repository, String ref, String path) implements DeploymentQuery {
    }

    /**
     * The values of the properties of an application per environment.
     *
     * @param application the application
     */
    record Properties(String application) implements DeploymentQuery {
    }

    /**
     * The paths from outside to the operations of the applications per environment.
     *
     * @param application the application; {@code null} for all
     */
    record Reachability(String application) implements DeploymentQuery {
    }

    /**
     * The rules of network and mesh at the connections of the system per environment.
     */
    record Mesh() implements DeploymentQuery {
    }

    /**
     * The differences of what is delivered of an application in two environments.
     *
     * @param application the application
     * @param from        the first environment
     * @param to          the second environment
     */
    record Comparison(String application, String from, String to) implements DeploymentQuery {
    }
}
