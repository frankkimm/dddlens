package de.kimmlingen.dddlens.adapter.in.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Rules for the container image of the web UI, checked on the Dockerfile and on the Maven profile that builds it,
 * without Docker.
 */
@DisplayName("Container image of the web UI")
class ContainerImageTest {

    private static final Path DOCKERFILE = Path.of("src/main/docker/Dockerfile");

    @TempDir
    private Path folder;

    private static List<String> instructions() throws IOException {
        return Files.readAllLines(DOCKERFILE, StandardCharsets.UTF_8).stream().map(String::strip)
            .filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
    }

    @Test
    @DisplayName("runs as a user without root, adds no files from outside and carries no secret")
    void shouldFollowTheRules() throws IOException {
        final List<String> lines = instructions();
        final List<String> users = lines.stream().filter(line -> line.startsWith("USER ")).toList();

        assertThat(users).last().satisfies(user -> assertThat(user).doesNotContain("root").isNotEqualTo("USER 0")
            .doesNotContain(" 0:"));
        assertThat(lines).noneMatch(line -> line.startsWith("ADD "));
        assertThat(lines).filteredOn(line -> line.startsWith("ENV ") || line.startsWith("ARG ")).noneMatch(
            line -> Pattern.compile("(?i)password|token|secret|credential|apikey").matcher(line).find());
        assertThat(lines).filteredOn(line -> line.startsWith("COPY ")).allSatisfy(line -> assertThat(line)
            .containsAnyOf("dddlens.jar /opt/dddlens/dddlens.jar", "bin /opt/dddlens/bin", "repository /opt/dddlens/",
                "preloaded.txt")
            .doesNotContain("settings.xml").doesNotContain(".git"));
        // the repository of the image is complete without network access, or the image is not built: the start
        // artifact resolves web UI and command line from it offline, the check every coordinate of preloaded.txt
        final String dockerfile = Files.readString(DOCKERFILE, StandardCharsets.UTF_8);
        assertThat(dockerfile).contains("-Ddddlens.repository.bundled=/opt/dddlens/repository",
            "-jar /opt/dddlens/dddlens.jar --prepare", "<offline>true</offline>",
            "de.kimmlingen.dddlens.bootstrap.RepositoryCheck /opt/dddlens/repository /opt/dddlens/preloaded.txt");
        assertThat(lines).anyMatch(line -> line.startsWith("ENTRYPOINT ") && line.contains("cp -R $keep /opt/dddlens/"
            + "repository/.") && line.contains("--update=none") && line.contains("exec java"));
        // the web UI through the start artifact; the command line on the PATH
        assertThat(lines).anyMatch(line -> line.startsWith("ENTRYPOINT ")
            && line.contains("-jar /opt/dddlens/dddlens.jar ui \\\"$@\\\""));
        assertThat(lines).anyMatch(line -> line.startsWith("PATH=/opt/dddlens/bin:$PATH"));
        // no warning of Java about native access and no "ERROR StatusLogger" of the Log4j API at the start
        assertThat(lines).anyMatch(line -> line.startsWith("ENTRYPOINT ")
            && line.contains("--enable-native-access=ALL-UNNAMED")
            && line.contains("-Dlog4j2.loggerContextFactory=org.apache.logging.log4j.simple.SimpleLoggerContextFactory"));
        assertThat(lines).anyMatch(line -> line.startsWith("CMD ") && line.contains("--no-browser")
            && line.contains("0.0.0.0"));
    }

    @Test
    @DisplayName("keeps the central folder with caches, Maven repository and temporary files on a volume")
    void shouldKeepTheCentralFolderOnAVolume() throws IOException {
        final String dockerfile = Files.readString(DOCKERFILE, StandardCharsets.UTF_8);

        assertThat(dockerfile).contains("ENV DDDLENS_HOME=/var/lib/dddlens", "VOLUME /var/lib/dddlens",
            "-Djava.io.tmpdir=/var/lib/dddlens/tmp", "-Dmaven.repo.local=/var/lib/dddlens/m2",
            "mkdir -p /opt/dddlens /workspace /var/lib/dddlens/tmp",
            "chown -R dddlens:dddlens /workspace /var/lib/dddlens");
    }

    @Test
    @DisplayName("takes base image and package manager as parameters and checks Java 25, dot and git with a clear "
        + "message")
    void shouldTakeTheParameters() throws IOException {
        final String dockerfile = Files.readString(DOCKERFILE, StandardCharsets.UTF_8);
        final String pom = Files.readString(Path.of("../dddlens-image/pom.xml"), StandardCharsets.UTF_8);
        final String licenses = Files.readString(Path.of("../allowed-licenses.txt"), StandardCharsets.UTF_8);

        assertThat(dockerfile).contains("ARG BASE_IMAGE=eclipse-temurin:25-jre", "FROM ${BASE_IMAGE}",
            "ARG PACKAGES=apt-get", "case \"$PACKAGES\" in",
            "PACKAGES must be apt-get, apk, microdnf or none", "The base image must bring Java 25",
            "Graphviz (dot) is missing", "command -v git", "git is missing");
        assertThat(pom).contains("<id>container</id>",
            "<dddlens.container.baseImage>eclipse-temurin:25-jre</dddlens.container.baseImage>",
            "<dddlens.container.packages>apt-get</dddlens.container.packages>",
            "<argument>BASE_IMAGE=${dddlens.container.baseImage}</argument>",
            "<argument>PACKAGES=${dddlens.container.packages}</argument>",
            // the parent of the modules belongs to the repository of the image, which every build checks
            "dddlens-parent/${project.version}/dddlens-parent-${project.version}.pom",
            "<id>container-repository-prepare</id>", "<argument>--prepare</argument>",
            "<id>container-repository-check</id>",
            // the offline archive with the native libraries of Helm for every platform, never deployed
            "<id>offline-archive</id>", "<attach>false</attach>", "<artifactId>darwin-arm64</artifactId>",
            "<artifactId>windows-amd64</artifactId>");
        assertThat(licenses).contains("eclipse-temurin:25-jre", "Classpath Exception");
    }

    @Test
    @DisplayName("installs Graphviz, git and the certificates with every package manager it offers")
    void shouldInstallTheToolsWithEveryPackageManager() throws IOException {
        final List<String> installs = instructions().stream()
            .filter(line -> line.startsWith("&& apt-get install") || line.startsWith("apk)")
                || line.startsWith("microdnf)")).toList();

        assertThat(installs).hasSize(3).allSatisfy(line -> assertThat(line).contains("graphviz", "git",
            "openssh-client", "ca-certificates"));
        // the user of the image is created with useradd, which Alpine and UBI minimal bring only as a package
        assertThat(installs).anySatisfy(line -> assertThat(line).startsWith("apk)").contains("shadow"))
            .anySatisfy(line -> assertThat(line).startsWith("microdnf)").contains("shadow-utils"));
    }

    @Test
    @DisplayName("adds the repository of the image to the central folder at the start without replacing or warning")
    void shouldAddTheRepositoryWithoutReplacingOrWarning() throws IOException, InterruptedException {
        final String entrypoint = instructions().stream().filter(line -> line.startsWith("ENTRYPOINT ")).findFirst()
            .orElseThrow();
        final Matcher command = Pattern.compile("\\[\"/bin/sh\", \"-c\", \"(.*?)\", \"dddlens\"]").matcher(entrypoint);
        assertThat(command.find()).isTrue();
        final String script = command.group(1).replace("\\\"", "\"");
        final Path image = Files.createDirectories(folder.resolve("image/org/example/lib/1.0"));
        Files.writeString(image.resolve("lib-1.0.jar"), "from the image");
        Files.writeString(image.resolve("lib-1.0.pom"), "from the image");
        final Path home = folder.resolve("home");
        final Path known = Files.createDirectories(home.resolve("m2/org/example/lib/1.0")).resolve("lib-1.0.pom");
        Files.writeString(known, "downloaded before");
        // everything up to the start of the web UI, with the repository of the image in the folder of the test
        final String copy = script.substring(0, script.indexOf(" && exec java"))
            .replace("/opt/dddlens/repository/.", folder.resolve("image").toString().replace('\\', '/') + "/.");

        final ProcessBuilder builder = new ProcessBuilder("sh", "-c", copy).redirectErrorStream(true);
        builder.environment().put("DDDLENS_HOME", home.toString().replace('\\', '/'));
        final Process process;
        try {
            process = builder.start();
        } catch (final IOException e) {
            assumeTrue(false, "no sh on this machine: " + e.getMessage());
            return;
        }
        process.getOutputStream().close();
        assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(process.exitValue()).as(output).isZero();
        assertThat(output).as("no warning at the start").isEmpty();
        assertThat(home.resolve("m2/org/example/lib/1.0/lib-1.0.jar")).hasContent("from the image");
        assertThat(known).hasContent("downloaded before");
        // the temporary folder of java.io.tmpdir exists before Java starts, also on a new, empty volume
        assertThat(home.resolve("tmp")).isDirectory();
    }

    @Test
    @DisplayName("names the setting of Docker Desktop when the containers of its nodes are hidden")
    void shouldNameTheSettingWhenTheNodesAreHidden() throws IOException, InterruptedException {
        final Load hidden = load("node/desktop-control-plane");
        assertThat(hidden.exit()).as(hidden.output()).isEqualTo(1);
        assertThat(hidden.output()).contains("Show system containers").doesNotContain("Loading");

        final Load kubeadm = load("node/docker-desktop");
        assertThat(kubeadm.exit()).as(kubeadm.output()).isZero();
        assertThat(kubeadm.output()).contains("kubeadm");

        final Load none = load("");
        assertThat(none.exit()).as(none.output()).isEqualTo(1);
        assertThat(none.output()).contains("kubectl names no node");
    }

    /** Exit code and output of a run of the script. */
    private record Load(int exit, String output) {
    }

    /**
     * Runs load-into-cluster.sh with a docker that lists no node container and a kubectl that names the given nodes.
     *
     * @param nodes the output of {@code kubectl get nodes -o name}
     * @return exit code and output of the script
     */
    private Load load(final String nodes) throws IOException, InterruptedException {
        final Path bin = Files.createDirectories(folder.resolve("bin-" + nodes.hashCode()));
        Files.writeString(bin.resolve("docker"), """
            #!/bin/sh
            case "$1" in
              images) echo dddlens-ui:test ;;
              image) exit 0 ;;
              ps) exit 0 ;;
              *) echo "unexpected docker $*" >&2; exit 2 ;;
            esac
            """);
        Files.writeString(bin.resolve("kubectl"), "#!/bin/sh\nprintf '%s\\n' '" + nodes + "' | grep . || true\n");
        final String path = bin.toString().replace('\\', '/');
        // on Windows (Git Bash) the folder is written C:/…, whose colon PATH would split
        final ProcessBuilder builder = new ProcessBuilder("sh", "-c", "d=\"" + path + "\"; if command -v cygpath"
            + " > /dev/null; then d=$(cygpath -u \"$d\"); fi; chmod +x \"$d\"/* && PATH=\"$d:$PATH\" && export PATH"
            + " && sh src/main/docker/load-into-cluster.sh").redirectErrorStream(true);
        final Process process;
        try {
            process = builder.start();
        } catch (final IOException e) {
            assumeTrue(false, "no sh on this machine: " + e.getMessage());
            return null;
        }
        process.getOutputStream().close();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
        return new Load(process.exitValue(), output);
    }
}
