package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The conventions at work on the examples: what holds without an entry, and that switching a convention off brings
 * back what the file alone says.
 */
@DisplayName("Conventions")
class ConventionsAcceptanceTest {

    private static final TypeRef COUPON = TypeRef.of("com.example.order.domain.Coupon");

    @Test
    @DisplayName("the profile gives a type without entry its role, with the convention as source")
    void shouldGiveTheRoleOfTheProfile() throws IOException {
        final ArchitectureModel withProfile = model("order-conflicts", "profile-on.yaml",
            text -> text.replace("conventions:\n  profileRules: false\n", ""));
        final ArchitectureModel withoutProfile = model("order-conflicts", "profile-off.yaml", text -> text);

        final Optional<ResolvedRole> role = withProfile.rolesOf(COUPON).dddRole();
        assertThat(role).hasValueSatisfying(resolved -> {
            assertThat(resolved.effective().role().name()).isEqualTo("VALUE_OBJECT");
            assertThat(resolved.effective().source().kind()).isEqualTo(RoleSourceKind.CONVENTION);
            assertThat(resolved.effective().source().ref()).startsWith("profileRules:");
        });
        assertThat(withoutProfile.rolesOf(COUPON).dddRole()).isEmpty();
    }

    @Test
    @DisplayName("an application with adapters gets the diagrams of its adapters and sequences without entry")
    void shouldDrawAdaptersAndSequencesByDefault() throws IOException {
        final BuildModelResult withDefaults = build("billing-spring", "defaults-on.yaml",
            text -> text.replace("conventions:\n  diagramDefaults: false\n", ""));
        final BuildModelResult withoutDefaults = build("billing-spring", "defaults-off.yaml", text -> text);

        assertThat(withDefaults.configuration().diagrams().adapters()).isTrue();
        assertThat(withDefaults.configuration().diagrams().sequences()).isTrue();
        assertThat(withoutDefaults.configuration().diagrams().adapters()).isFalse();
        assertThat(withoutDefaults.configuration().diagrams().sequences()).isFalse();
    }

    @Test
    @DisplayName("config --effective names the origin of the entries and the entries a convention covers")
    void shouldShowTheEffectiveConfiguration() throws IOException {
        final Path folder = Files.createDirectories(Examples.output("conventions-effective/order"));
        Files.copy(Path.of("../dddlens-examples/order-yaml/dddlens.yaml"), folder.resolve("dddlens.yaml"),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        final Path workspace = Files.writeString(folder.getParent().resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order
                analysis: com.example.examples:order-yaml:1.0
            """, StandardCharsets.UTF_8);
        final java.io.StringWriter out = new java.io.StringWriter();
        final DddlensRunner runner = new DddlensRunner(ExampleArtifactResolution.examples());

        final int exit = de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand.execute(new String[] {"config",
            "--effective", workspace.toString()}, new java.io.PrintWriter(out, true),
            new java.io.PrintWriter(out, true), runner::runWorkspace, runner::compareModels,
            runner::compareWorkspace, runner::analyzeWorkspace, runner::compareCodeStates, runner::clearCopies,
            runner::showEffectiveConfiguration, new de.kimmlingen.dddlens.adapter.in.cli.PluginChoice(), List::of);

        assertThat(exit).as(out.toString()).isZero();
        assertThat(out.toString()).contains("# effective configuration of order", "profile: hexagonal",
            "profileRules: on   # default", "# file", "coveredBy: profileRules:hexagonal");
    }

    private static ArchitectureModel model(final String example, final String name,
            final UnaryOperator<String> change) throws IOException {
        return build(example, name, change).model();
    }

    private static BuildModelResult build(final String example, final String name,
            final UnaryOperator<String> change) throws IOException {
        final Path base = Examples.classes(example).getParent().getParent();
        final Path folder = Files.createDirectories(Examples.output("conventions"));
        final Path config = Files.writeString(folder.resolve(name),
            change.apply(Files.readString(base.resolve("dddlens.yaml"), StandardCharsets.UTF_8)),
            StandardCharsets.UTF_8);
        final BuildModelResult result = new DddlensRunner().buildModel(new DddlensRequest(config,
            List.of(base.resolve("target/classes")), Examples.classpath(), Examples.output("conventions-" + name),
            false));
        return result;
    }
}
