package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What compiling the sources showed: files read and skipped, types and methods that are missing or could not be
 * compiled, dependencies that could not be resolved, and how Lombok took part.
 *
 * @param filesRead              number of compiled Java files
 * @param skippedFiles           files not compiled, sorted by path
 * @param missingTypes           name of a type found neither in the project nor in a dependency, with the types
 *                               that refer to it
 * @param uncompilableMethods    methods whose body could not be compiled, as {@code type#method}
 * @param unresolvedDependencies coordinates of dependencies that could not be resolved
 * @param lombok                 how Lombok took part
 */
public record SourceReport(int filesRead, List<SkippedFile> skippedFiles,
        SortedMap<String, SortedSet<String>> missingTypes, SortedSet<String> uncompilableMethods,
        List<String> unresolvedDependencies, LombokUse lombok) {

    /**
     * Copies and sorts the collections.
     *
     * @param filesRead              number; must not be negative
     * @param skippedFiles           files or {@code null}
     * @param missingTypes           missing types or {@code null}
     * @param uncompilableMethods    methods or {@code null}
     * @param unresolvedDependencies coordinates or {@code null}; sorted
     * @param lombok                 Lombok or {@code null} for {@link LombokUse#NONE}
     */
    public SourceReport {
        if (filesRead < 0) {
            throw new IllegalArgumentException("filesRead must not be negative");
        }
        skippedFiles = skippedFiles == null ? List.of()
            : skippedFiles.stream().sorted(Comparator.comparing(SkippedFile::path)).toList();
        final SortedMap<String, SortedSet<String>> types = new TreeMap<>();
        if (missingTypes != null) {
            missingTypes.forEach((type, users) -> types.put(type,
                Collections.unmodifiableSortedSet(new TreeSet<>(users))));
        }
        missingTypes = Collections.unmodifiableSortedMap(types);
        uncompilableMethods = Collections.unmodifiableSortedSet(
            uncompilableMethods == null ? new TreeSet<>() : new TreeSet<>(uncompilableMethods));
        unresolvedDependencies = unresolvedDependencies == null ? List.of()
            : unresolvedDependencies.stream().sorted().toList();
        lombok = lombok == null ? LombokUse.NONE : lombok;
    }
}
