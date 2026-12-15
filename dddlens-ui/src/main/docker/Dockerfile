# Container image of dddlens: the web UI and, with dddlens on the PATH, the command line. Built by the Maven profile
# "container" of dddlens-image: mvn -Pui,container -pl dddlens-image -am package
# Build context is dddlens-image/target: the start artifact as dddlens.jar, bin/ with its start script, the Maven
# repository and the list of what it must hold.
#
# BASE_IMAGE: an image with Java 25, by default Eclipse Temurin (GPL v2 with Classpath Exception). A base image of
#             one's own, e.g. from an internal registry, works as long as it brings Java 25 and a shell.
# PACKAGES:   the package manager that installs what the web UI needs besides Java: Graphviz for the diagrams of
#             PlantUML, git with the client of SSH for fetching repositories and the certificates of the
#             certificate authorities for HTTPS.
#             "apt-get" (Debian, Ubuntu), "apk" (Alpine), "microdnf" (Red Hat UBI minimal), or "none" when the base
#             image brings all of them.
ARG BASE_IMAGE=eclipse-temurin:25-jre
FROM ${BASE_IMAGE}

ARG PACKAGES=apt-get

USER root
RUN case "$PACKAGES" in \
        apt-get) apt-get update \
            && apt-get install --yes --no-install-recommends graphviz git openssh-client ca-certificates \
            && rm -rf /var/lib/apt/lists/* ;; \
        apk) apk add --no-cache graphviz git openssh-client ca-certificates shadow ;; \
        microdnf) microdnf install --assumeyes --nodocs graphviz git openssh-clients ca-certificates shadow-utils \
            && microdnf clean all ;; \
        none) ;; \
        *) echo "PACKAGES must be apt-get, apk, microdnf or none, not $PACKAGES" >&2; exit 1 ;; \
    esac \
    && (java -version 2>&1 | grep -q 'version "25' \
        || (echo "The base image must bring Java 25: java -version says $(java -version 2>&1 | head -n 1)" >&2; exit 1)) \
    && (command -v dot > /dev/null \
        || (echo "Graphviz (dot) is missing: choose PACKAGES for the base image or a base image that brings it" >&2; \
            exit 1)) \
    && (command -v git > /dev/null \
        || (echo "git is missing: choose PACKAGES for the base image or a base image that brings it" >&2; exit 1)) \
    && groupadd --system --gid 10001 dddlens \
    && useradd --system --uid 10001 --gid dddlens --home-dir /home/dddlens --create-home dddlens \
    && mkdir -p /opt/dddlens /workspace /var/lib/dddlens/tmp \
    && chown -R dddlens:dddlens /workspace /var/lib/dddlens

# The start artifact and its start script: dddlens on the PATH starts the command line in the container
# (docker exec … dddlens run …, kubectl exec … -- dddlens run …).
COPY --chown=root:root dddlens.jar /opt/dddlens/dddlens.jar
COPY --chown=root:root bin /opt/dddlens/bin
# The web UI, the command line and what dddlens loads on demand (modules, renderers, native libraries of Helm), as a
# Maven repository: in an isolated network nothing of dddlens itself needs a download. The build stops if the
# repository is incomplete: the start artifact resolves the web UI and the command line from it without network, as
# bin/dddlens does, and the check resolves every coordinate of preloaded.txt with the class path of the command line.
COPY --chown=root:root repository /opt/dddlens/repository
COPY --chown=root:root preloaded.txt /opt/dddlens/preloaded.txt
RUN chmod 0755 /opt/dddlens/bin/dddlens \
    && printf '<settings><offline>true</offline></settings>\n' > /tmp/offline-settings.xml \
    && java -Dmaven.repo.local=/tmp/prepare/m2 -Dmaven.settings=/tmp/offline-settings.xml \
        -Ddddlens.home=/tmp/prepare/home -Ddddlens.repository.bundled=/opt/dddlens/repository \
        -jar /opt/dddlens/dddlens.jar --prepare \
    && java -cp "$(tail -n +2 /tmp/prepare/home/launcher/*/cli.classpath | paste -sd : -)" \
        de.kimmlingen.dddlens.bootstrap.RepositoryCheck /opt/dddlens/repository /opt/dddlens/preloaded.txt \
    && rm -rf /tmp/prepare /tmp/offline-settings.xml

# The central folder of dddlens: caches, unpacked native libraries, the local Maven repository and temporary
# files, on a volume so that a new container need not fetch all of it again (DDDLENS_HOME, docs/kubernetes.md).
ENV DDDLENS_HOME=/var/lib/dddlens \
    XDG_CACHE_HOME=/var/lib/dddlens/cache/xdg \
    JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=/var/lib/dddlens/tmp -Dmaven.repo.local=/var/lib/dddlens/m2" \
    PATH=/opt/dddlens/bin:$PATH
VOLUME /var/lib/dddlens

USER 10001:10001
WORKDIR /workspace
EXPOSE 8686
# The folders of the local Maven repository and of the temporary files (java.io.tmpdir above) are created first: on a
# new, empty volume they are missing, and Java would warn about the temporary folder at its first start. The
# repository of the image joins the local Maven repository in the central folder (maven.repo.local above, on the
# volume) without replacing anything there; then the web UI starts. GNU cp from 9.2 on warns about -n at every start
# and takes --update=none instead, which busybox (Alpine) and older GNU cp do not know: the option cp accepts is used.
# The options of java stay here and not in JAVA_TOOL_OPTIONS, which the chart sets: native access for the libraries
# loading native code (JNA, Helm), so that Java 25 does not warn at every start, and the simple logger for the
# Log4j API a bundled library brings without implementation, so that no "ERROR StatusLogger" line appears.
ENTRYPOINT ["/bin/sh", "-c", "mkdir -p \"$DDDLENS_HOME/m2\" \"$DDDLENS_HOME/tmp\" && keep=-n && if cp --update=none --help >/dev/null 2>&1; then keep=--update=none; fi && cp -R $keep /opt/dddlens/repository/. \"$DDDLENS_HOME/m2/\" && exec java -XX:MaxRAMPercentage=75 --enable-native-access=ALL-UNNAMED -Dlog4j2.loggerContextFactory=org.apache.logging.log4j.simple.SimpleLoggerContextFactory -jar /opt/dddlens/dddlens.jar ui \"$@\"", "dddlens"]
CMD ["/workspace/dddlens-workspace.yaml", "--host", "0.0.0.0", "--port", "8686", "--no-browser"]
