package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.List;

/**
 * Outcome of a change of rules or parts: why it is not allowed, or what it does to the types and the file.
 *
 * @param file        path of the configuration file
 * @param fingerprint fingerprint of the file the change is based on, or of the file after saving
 * @param rejection   reason why it is not allowed, e.g. {@code DUPLICATE_ID}; {@code null} if allowed
 * @param field       the input the rejection is about; {@code null} if none
 * @param hits        types the changed rules match
 * @param changed     types whose roles or part change
 * @param notApplied  types the rule matches where it does not take effect
 * @param excerpt     the change of the file
 * @param saved       {@code true} if the file was written
 */
public record RuleChangeResult(String file, String fingerprint, String rejection, String field, List<ElementRef> hits,
        List<TypeChange> changed, List<NotApplied> notApplied, List<CorrectionResult.ExcerptLine> excerpt,
        boolean saved) {

    /**
     * Copies the lists.
     *
     * @param file        any
     * @param fingerprint any
     * @param rejection   any
     * @param field       any
     * @param hits        {@code null} becomes empty
     * @param changed     {@code null} becomes empty
     * @param notApplied  {@code null} becomes empty
     * @param excerpt     {@code null} becomes empty
     * @param saved       any
     */
    public RuleChangeResult {
        hits = hits == null ? List.of() : List.copyOf(hits);
        changed = changed == null ? List.of() : List.copyOf(changed);
        notApplied = notApplied == null ? List.of() : List.copyOf(notApplied);
        excerpt = excerpt == null ? List.of() : List.copyOf(excerpt);
    }

    /**
     * A type whose roles or part change.
     *
     * @param type       the type
     * @param before     roles before
     * @param after      roles after
     * @param partBefore part before; {@code null} without
     * @param partAfter  part after; {@code null} without
     */
    public record TypeChange(ElementRef type, List<String> before, List<String> after, String partBefore,
            String partAfter) {
    }

    /**
     * A type a rule matches without taking effect.
     *
     * @param type   the type
     * @param reason {@code CODE}, {@code SINGLE_ENTRY} or {@code SHADOWED}
     * @param by     what takes effect instead, e.g. a single assignment or a rule
     */
    public record NotApplied(ElementRef type, String reason, String by) {
    }
}
