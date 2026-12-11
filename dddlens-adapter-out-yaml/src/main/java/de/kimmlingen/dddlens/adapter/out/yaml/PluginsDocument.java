package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Section {@code plugins} of a workspace file as read by Jackson.
 *
 * @param load    extensions to load: a Maven coordinate or a jar, or an entry with {@code artifact} and
 *                {@code repository}
 * @param disable identifiers of extensions to switch off
 */
record PluginsDocument(List<Entry> load, List<String> disable) {

    /**
     * One extension to load.
     *
     * @param artifact   Maven coordinate or path of a jar, relative to the folder of the workspace file
     * @param repository address of a further remote repository; {@code null} for the configured ones
     */
    record Entry(@JsonProperty(required = true) String artifact, String repository) {

        /**
         * Reads an entry given as text only.
         *
         * @param artifact Maven coordinate or path of a jar
         * @return the entry
         */
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static Entry of(final String artifact) {
            return new Entry(artifact, null);
        }
    }
}
