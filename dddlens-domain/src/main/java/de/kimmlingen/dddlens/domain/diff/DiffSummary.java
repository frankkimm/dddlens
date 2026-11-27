package de.kimmlingen.dddlens.domain.diff;

/**
 * Numbers of changes of a comparison.
 *
 * @param typesAdded         added types
 * @param typesRemoved       removed types
 * @param typesMoved         moved types
 * @param rolesChanged       types with a changed role
 * @param detailsChanged     types with changed details of their roles
 * @param assignmentsChanged types whose roles come from another source
 * @param placementsChanged  types with another layer or module
 * @param relationsAdded     added relations
 * @param relationsRemoved   removed relations
 * @param edgesAdded         added elements at the edges
 * @param edgesRemoved       removed elements at the edges
 * @param findingsNew        new findings
 * @param findingsResolved   resolved findings
 * @param newUnassigned      new findings about types without role
 * @param newErrors          new findings of severity error
 */
public record DiffSummary(int typesAdded, int typesRemoved, int typesMoved, int rolesChanged, int detailsChanged,
        int assignmentsChanged, int placementsChanged, int relationsAdded, int relationsRemoved, int edgesAdded,
        int edgesRemoved, int findingsNew, int findingsResolved, int newUnassigned, int newErrors) {

    /**
     * Returns the number of changes of all groups; new findings about types without role and errors are part of the
     * new findings and not counted again.
     *
     * @return the total
     */
    public int total() {
        return typesAdded + typesRemoved + typesMoved + rolesChanged + detailsChanged + assignmentsChanged
            + placementsChanged + relationsAdded + relationsRemoved + edgesAdded + edgesRemoved + findingsNew
            + findingsResolved;
    }
}
