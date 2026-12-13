package de.kimmlingen.dddlens.adapter.out.deployment;

import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * Reads the icons the build wrote below {@code META-INF/dddlens/icons/}: per kind the icon, the small icon and the
 * PlantUML sprite.
 */
public final class Icons {

    private static final String FOLDER = "META-INF/dddlens/icons/";

    private static final Properties ORIGINS = origins();


    private Icons() {
    }

    /**
     * Returns the icons of kinds.
     *
     * @param kinds the kinds
     * @return the icons of those that have one, in the order given
     */
    public static List<IconFact> of(final List<String> kinds) {
        final List<IconFact> result = new ArrayList<>();
        for (final String kind : kinds) {
            final String origin = ORIGINS.getProperty(kind);
            final Optional<String> svg = read(kind + ".svg");
            if (origin == null || svg.isEmpty()) {
                continue;
            }
            result.add(new IconFact(kind, ResourceIcon.Origin.valueOf(origin), svg.get(), read(kind + ".small.svg")
                .orElse(svg.get()), read(kind + ".sprite").orElse(null)));
        }
        return result;
    }

    private static Properties origins() {
        final Properties properties = new Properties();
        try (InputStream in = Icons.class.getClassLoader().getResourceAsStream(FOLDER + "icons.properties")) {
            if (in != null) {
                properties.load(in);
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties;
    }

    private static Optional<String> read(final String name) {
        try (InputStream in = Icons.class.getClassLoader().getResourceAsStream(FOLDER + name)) {
            return in == null ? Optional.empty() : Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
