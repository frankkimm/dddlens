package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessFlow;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A process of a model with its elements and flows.
 *
 * @param id         identifier, the key the engine starts it by
 * @param name       name for people, or {@code null}
 * @param executable {@code true} if the model marks it as executable
 * @param elements   elements in the order of the model
 * @param flows      flows in the order of the model
 */
public record Process(String id, String name, boolean executable, List<ProcessElement> elements,
        List<ProcessFlow> flows) {

    /**
     * Validates the components: the identifiers of the elements are unique.
     *
     * @param id         identifier; not blank
     * @param name       name; blank becomes {@code null}
     * @param executable executable or not
     * @param elements   elements; {@code null} becomes empty
     * @param flows      flows; {@code null} becomes empty
     */
    public Process {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a process needs an identifier");
        }
        name = Work.label(name);
        elements = elements == null ? List.of() : List.copyOf(elements);
        flows = flows == null ? List.of() : List.copyOf(flows);
        final Set<String> ids = new LinkedHashSet<>();
        for (final ProcessElement element : elements) {
            if (!ids.add(element.id())) {
                throw new IllegalArgumentException("process " + id + " has element " + element.id() + " twice");
            }
        }
    }

    /**
     * Returns the name for people: the name or, without one, the identifier.
     *
     * @return the label
     */
    public String label() {
        return name == null ? id : name;
    }

    /**
     * Finds an element by its identifier.
     *
     * @param elementId identifier
     * @return the element, if the process has it
     */
    public Optional<ProcessElement> element(final String elementId) {
        return elements.stream().filter(element -> element.id().equals(elementId)).findFirst();
    }

    /**
     * Returns the elements that are work: tasks and calls.
     *
     * @return the steps in the order of the model
     */
    public List<ProcessElement> steps() {
        return elements.stream().filter(element -> element.kind().work()).toList();
    }

    /**
     * Returns the work types the process names, of its steps and their companions, without expressions.
     *
     * @return the work types in the order of the model
     */
    public Set<String> workTypes() {
        final Set<String> result = new LinkedHashSet<>();
        for (final ProcessElement element : elements) {
            if (element.work().workType() != null && !element.work().dynamic()) {
                result.add(element.work().workType());
            }
            element.work().companions().stream().filter(companion -> !companion.dynamic())
                .forEach(companion -> result.add(companion.workType()));
        }
        return result;
    }
}
