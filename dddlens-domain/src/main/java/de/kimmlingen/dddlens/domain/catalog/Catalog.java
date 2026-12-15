package de.kimmlingen.dddlens.domain.catalog;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The entries of the software catalogue read for the workspace, and the applications they describe.
 *
 * @param entries      the entries, sorted by kind and name
 * @param applications per application of the workspace the name of its component entry
 */
public record Catalog(List<CatalogEntry> entries, Map<String, String> applications) {

    /** No catalogue. */
    public static final Catalog NONE = new Catalog(null, null);

    /**
     * Copies and sorts.
     *
     * @param entries      {@code null} becomes empty
     * @param applications {@code null} becomes empty
     */
    public Catalog {
        entries = entries == null ? List.of() : entries.stream().sorted(Comparator.comparing(CatalogEntry::kind)
            .thenComparing(CatalogEntry::name)).toList();
        applications = applications == null ? Map.of()
            : java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(applications));
    }

    /**
     * Whether there is any entry.
     *
     * @return {@code true} without entries
     */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * An entry by kind and name.
     *
     * @param kind kind
     * @param name name
     * @return the entry, if any
     */
    public Optional<CatalogEntry> entry(final CatalogEntry.Kind kind, final String name) {
        return entries.stream().filter(entry -> entry.kind() == kind && entry.name().equals(name)).findFirst();
    }

    /**
     * Names a product system as people read it: by the title of its entry, else by its name.
     *
     * @param name name of the product system; may be blank
     * @return the title, the name, or the blank name as given
     */
    public String systemTitle(final String name) {
        if (name == null || name.isBlank()) {
            return name;
        }
        return entry(CatalogEntry.Kind.PRODUCT_SYSTEM, name).map(CatalogEntry::title).filter(title -> !title.isBlank())
            .orElse(name);
    }

    /**
     * The component entry of an application.
     *
     * @param application name of the application
     * @return the entry, if any
     */
    public Optional<CatalogEntry> component(final String application) {
        final String name = applications.get(application);
        return name == null ? Optional.empty() : entry(CatalogEntry.Kind.COMPONENT, name);
    }
}
