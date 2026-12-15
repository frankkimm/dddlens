package de.kimmlingen.dddlens.domain.system;

import java.util.Objects;

/**
 * Where the specification of a contract was named.
 */
public sealed interface ContractOrigin extends Comparable<ContractOrigin> {

    /**
     * Name for exports, e.g. {@code workspace}.
     *
     * @return the kind of origin
     */
    String type();

    /**
     * What the origin names: the application, the entity of the catalogue or the frontend.
     *
     * @return the name
     */
    String name();

    /**
     * {@inheritDoc}.
     */
    @Override
    default int compareTo(final ContractOrigin other) {
        final int type = type().compareTo(other.type());
        return type != 0 ? type : name().compareTo(other.name());
    }

    /**
     * Listed under {@code apis} of an application in the workspace, which offers it.
     *
     * @param application the application
     */
    record Workspace(String application) implements ContractOrigin {

        /**
         * Validates.
         *
         * @param application not {@code null}
         */
        public Workspace {
            Objects.requireNonNull(application, "application");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "workspace";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String name() {
            return application;
        }
    }

    /**
     * Listed under {@code consumesApis} of an application in the workspace, which uses it.
     *
     * @param application the application
     */
    record Consumed(String application) implements ContractOrigin {

        /**
         * Validates.
         *
         * @param application not {@code null}
         */
        public Consumed {
            Objects.requireNonNull(application, "application");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "consumed";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String name() {
            return application;
        }
    }

    /**
     * The definition of an interface entry of the software catalogue.
     *
     * @param entity the name of the entry
     * @param file   the file of the catalogue that holds it
     */
    record Catalog(String entity, String file) implements ContractOrigin {

        /**
         * Validates.
         *
         * @param entity not {@code null}
         * @param file   {@code null} becomes empty
         */
        public Catalog {
            Objects.requireNonNull(entity, "entity");
            file = file == null ? "" : file;
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "catalog";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String name() {
            return entity;
        }
    }

    /**
     * Listed under {@code apis} of a frontend in the workspace, which calls it.
     *
     * @param frontend the frontend
     */
    record Frontend(String frontend) implements ContractOrigin {

        /**
         * Validates.
         *
         * @param frontend not {@code null}
         */
        public Frontend {
            Objects.requireNonNull(frontend, "frontend");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "frontend";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String name() {
            return frontend;
        }
    }
}
