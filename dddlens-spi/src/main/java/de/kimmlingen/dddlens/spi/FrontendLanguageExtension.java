package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.frontend.port.out.FrontendSourcePort;

/**
 * Extension point for languages of frontends, e.g. TypeScript: reads the sources of a frontend project into routes,
 * components, services and calls of interfaces. Its technologies, e.g. a framework, are packages of the extension.
 */
public interface FrontendLanguageExtension extends DddlensExtension, FrontendSourcePort {
}
