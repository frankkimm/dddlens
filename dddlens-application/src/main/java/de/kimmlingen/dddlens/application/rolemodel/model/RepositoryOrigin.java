package de.kimmlingen.dddlens.application.rolemodel.model;

/**
 * Where the classes of a fetched repository come from, as named in reports and exports.
 *
 * @param url       address of the repository
 * @param requested requested state: the commit or {@code tags/<name>}
 * @param commit    full hash of the checked out commit
 */
public record RepositoryOrigin(String url, String requested, String commit) {

    /**
     * Checks that every value is given.
     *
     * @param url       address; must not be blank
     * @param requested requested state; must not be blank
     * @param commit    hash; must not be blank
     */
    public RepositoryOrigin {
        if (url == null || url.isBlank() || requested == null || requested.isBlank() || commit == null
            || commit.isBlank()) {
            throw new IllegalArgumentException("address, requested state and commit must be given");
        }
    }
}
