package de.kimmlingen.dddlens.domain.deployment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Compares what is delivered of an application in two places: two environments of one state, e.g. test against prod,
 * or one environment in two states of the workspace. Compared are the charts with version, the images of the
 * workloads with their state, the values of the configuration properties (secrets only by their source) and the
 * resources by kind and name.
 */
public final class DeploymentComparison {

    private DeploymentComparison() {
    }

    /**
     * Compares one application in two places.
     *
     * @param application the application
     * @param before      the deliveries of the first place
     * @param from        the environment of the first place
     * @param after       the deliveries of the second place
     * @param to          the environment of the second place
     * @return the differences in the order chart, image, value, resource; empty if both are alike
     */
    public static List<Difference> compare(final String application, final DeploymentModel before,
            final String from, final DeploymentModel after, final String to) {
        final List<Difference> result = new ArrayList<>();
        differences(result, application, Aspect.CHART, charts(before, from, application), charts(after, to,
            application));
        differences(result, application, Aspect.IMAGE, images(before, from, application), images(after, to,
            application));
        differences(result, application, Aspect.VALUE, values(before, from, application), values(after, to,
            application));
        differences(result, application, Aspect.RESOURCE, resources(before, from, application), resources(after, to,
            application));
        return result;
    }

    /**
     * Compares every application delivered in one environment of two states.
     *
     * @param before the deliveries of the first state
     * @param after  the deliveries of the second state
     * @return the differences per environment and application, in order of the environments of the second state
     */
    public static List<Difference> compareStates(final DeploymentModel before, final DeploymentModel after) {
        final Set<String> places = new TreeSet<>();
        before.placements().forEach(placement -> places.add(placement.environment() + "\n" + placement
            .application()));
        after.placements().forEach(placement -> places.add(placement.environment() + "\n" + placement
            .application()));
        final List<Difference> result = new ArrayList<>();
        for (final String place : places) {
            final String environment = place.substring(0, place.indexOf('\n'));
            final String application = place.substring(place.indexOf('\n') + 1);
            compare(application, before, environment, after, environment).forEach(difference -> result.add(
                difference.in(environment)));
        }
        return result;
    }

    private static void differences(final List<Difference> result, final String application, final Aspect aspect,
            final Map<String, String> before, final Map<String, String> after) {
        final Set<String> subjects = new TreeSet<>(before.keySet());
        subjects.addAll(after.keySet());
        for (final String subject : subjects) {
            final String was = before.get(subject);
            final String is = after.get(subject);
            if (!Objects.equals(was, is)) {
                result.add(new Difference(application, null, aspect, subject, was, is));
            }
        }
    }

    private static Map<String, String> charts(final DeploymentModel model, final String environment,
            final String application) {
        final Map<String, String> result = new TreeMap<>();
        model.deliveries(environment, application).forEach(delivery -> result.put(delivery.chart().name(),
            (delivery.chart().version() + " " + delivery.chart().ref()).strip()));
        return result;
    }

    private static Map<String, String> images(final DeploymentModel model, final String environment,
            final String application) {
        final Map<String, String> result = new TreeMap<>();
        workloads(model, environment, application).forEach((key, workload) -> {
            if (workload.image() != null) {
                result.put(key, workload.image().nameWithState());
            }
        });
        return result;
    }

    private static Map<String, ResourceConcept.Workload> workloads(final DeploymentModel model,
            final String environment, final String application) {
        final Map<String, ResourceConcept.Workload> result = new LinkedHashMap<>();
        model.deliveries(environment, application).stream().flatMap(delivery -> delivery.resources().stream())
            .filter(resource -> application.equals(resource.application()))
            .filter(resource -> resource.concept() instanceof ResourceConcept.Workload)
            .forEach(resource -> result.put(resource.key(), (ResourceConcept.Workload) resource.concept()));
        return result;
    }

    private static Map<String, String> values(final DeploymentModel model, final String environment,
            final String application) {
        final Map<String, String> result = new TreeMap<>();
        for (final PropertyValues property : model.properties()) {
            if (property.application().equals(application)) {
                property.values().stream().filter(value -> value.environment().equals(environment)).findFirst()
                    .ifPresent(value -> result.put(property.key(), value.source() == PropertyValues.Source.SECRET
                        ? "(" + value.variable() + ")" : Objects.toString(value.value(), "")));
            }
        }
        return result;
    }

    private static Map<String, String> resources(final DeploymentModel model, final String environment,
            final String application) {
        final Map<String, String> result = new TreeMap<>();
        model.deliveries(environment, application).stream().flatMap(delivery -> delivery.resources().stream())
            .filter(resource -> application.equals(resource.application()))
            .forEach(resource -> result.put(resource.key(), "present"));
        return result;
    }

    /** What a difference is about. */
    public enum Aspect {

        /** A chart with version and state. */
        CHART,

        /** The image of a workload. */
        IMAGE,

        /** The value of a configuration property. */
        VALUE,

        /** A resource, present in one place only. */
        RESOURCE
    }

    /**
     * A difference between two places.
     *
     * @param application the application
     * @param environment the environment when two states are compared; {@code null} when two environments are
     * @param aspect      what it is about
     * @param subject     the chart, workload, property or resource
     * @param before      the value in the first place; {@code null} if absent there
     * @param after       the value in the second place; {@code null} if absent there
     */
    public record Difference(String application, String environment, Aspect aspect, String subject, String before,
            String after) {

        /**
         * Validates.
         *
         * @param application not {@code null}
         * @param environment environment or {@code null}
         * @param aspect      not {@code null}
         * @param subject     not {@code null}
         * @param before      value or {@code null}
         * @param after       value or {@code null}
         */
        public Difference {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(aspect, "aspect");
            Objects.requireNonNull(subject, "subject");
        }

        /**
         * Returns the difference in an environment.
         *
         * @param name the environment
         * @return the difference
         */
        public Difference in(final String name) {
            return new Difference(application, name, aspect, subject, before, after);
        }
    }
}
