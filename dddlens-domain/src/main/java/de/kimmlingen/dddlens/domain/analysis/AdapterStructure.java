package de.kimmlingen.dddlens.domain.analysis;

/**
 * Proposed adapter section of the configuration; each entry is {@code null} if the analysis found nothing for it.
 *
 * @param apiModelPackage     package of the types the inbound adapters exchange, relative to the base package
 * @param inPackage           package pattern of the inbound adapters
 * @param outPackage          package pattern of the outbound adapters
 * @param portPackage         package pattern of the outbound ports
 * @param liquibaseChangelogs class-path directory of the schema migrations
 */
public record AdapterStructure(String apiModelPackage, String inPackage, String outPackage, String portPackage,
        String liquibaseChangelogs) {

    /**
     * Tells whether the section has no entry.
     *
     * @return {@code true} if all entries are {@code null}
     */
    public boolean isEmpty() {
        return apiModelPackage == null && inPackage == null && outPackage == null && portPackage == null
            && liquibaseChangelogs == null;
    }

    /**
     * Copies the section with the directory of the schema migrations.
     *
     * @param directory class-path directory, {@code null} for none
     * @return the copy
     */
    public AdapterStructure withLiquibaseChangelogs(final String directory) {
        return new AdapterStructure(apiModelPackage, inPackage, outPackage, portPackage, directory);
    }
}
