package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Building block for technologies that receive messages in methods annotated with a listener annotation, the
 * destination named in one of its properties. Where the annotation sits on the class, the methods with the handler
 * annotation receive.
 */
public final class Listeners {

    private final String annotation;
    private final String destination;
    private final String handler;

    private Listeners(final String annotation, final String destination, final String handler) {
        this.annotation = annotation;
        this.destination = destination;
        this.handler = handler;
    }

    /**
     * Describes a listener annotation.
     *
     * @param annotation  binary name of the annotation
     * @param destination property that names the destination, e.g. {@code topics}
     * @return the building block
     */
    public static Listeners annotation(final String annotation, final String destination) {
        return new Listeners(annotation, destination, null);
    }

    /**
     * Adds the annotation of the methods that receive where the listener annotation sits on the class.
     *
     * @param annotation binary name of the handler annotation
     * @return the building block with handlers
     */
    public Listeners handlers(final String annotation) {
        return new Listeners(this.annotation, destination, annotation);
    }

    /**
     * Reads the channels a class receives from through the annotation: one per named destination, one without name
     * if the annotation names none.
     *
     * @param type       the class
     * @param technology the technology of the channels
     * @return the channels in order of the methods; empty for interfaces and abstract classes
     */
    public List<MessageChannel> read(final JavaType type, final Technology technology) {
        if (type.isInterface() || type.isAbstract()) {
            return List.of();
        }
        final Set<MessageChannel> result = new LinkedHashSet<>();
        final TypeRef ref = TypeRef.of(type.name());
        final Optional<JavaAnnotation> onClass = handler == null ? Optional.empty() : type.annotation(annotation);
        for (final JavaMethod method : type.methods()) {
            final Optional<JavaAnnotation> found = method.annotation(annotation)
                .or(() -> onClass.filter(listener -> method.annotation(handler).isPresent()));
            found.ifPresent(listener -> {
                final List<String> names = listener.texts(destination);
                if (names.isEmpty()) {
                    result.add(new MessageChannel(null, technology, Flow.IN, ref, method.name()));
                }
                names.forEach(name -> result.add(MessageChannel.of(name, technology, Flow.IN, ref, method.name())));
            });
        }
        return new ArrayList<>(result);
    }
}
