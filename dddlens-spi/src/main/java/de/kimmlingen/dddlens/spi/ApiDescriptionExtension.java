package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiDescriptionPort;

/**
 * Extension point for descriptions of interfaces, e.g. OpenAPI: reads the operations of a specification from its
 * text. It gets the text only and reads no files, artifacts or addresses of its own.
 */
public interface ApiDescriptionExtension extends DddlensExtension, ApiDescriptionPort {
}
