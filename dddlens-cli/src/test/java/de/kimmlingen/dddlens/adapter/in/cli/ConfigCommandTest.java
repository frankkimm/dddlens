package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult;
import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult.EffectiveConfiguration;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationCommand;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConfigCommand")
class ConfigCommandTest {

    private static final Path FILE = Path.of("").toAbsolutePath().resolve("ws/dddlens-workspace.yaml");

    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private final List<ShowEffectiveConfigurationCommand> commands = new ArrayList<>();
    private List<EffectiveConfiguration> results = List.of();

    private final ShowEffectiveConfigurationUseCase useCase = command -> {
        commands.add(command);
        return new EffectiveConfigurationResult(command.workspaceFile(), results);
    };

    @Test
    @DisplayName("names the origin of every entry: the file, a convention or the profile")
    void shouldNameTheOrigin() {
        results = List.of(effective());

        final int exit = run("config", "--effective", FILE.toString(), "order", "--no-build", "--current");

        assertThat(exit).isZero();
        assertThat(commands.getFirst().applications()).containsExactly("order");
        assertThat(commands.getFirst().options().skipBuilds()).isTrue();
        assertThat(commands.getFirst().options().current()).isTrue();
        assertThat(out.toString()).contains("profile: hexagonal   # convention:profileRules, recognised; roles of 3",
            "technicalPackages: on   # default; decided 1", "nestedTypes: off   # file",
            "- domain..   # file", "- adapter.mapper..   # convention:technicalPackages",
            "out.portPackage: application..port.out..   # convention:diagramDefaults",
            "section: rules", "coveredBy: profileRules:hexagonal");
    }

    @Test
    @DisplayName("writes JSON with value and origin per entry")
    void shouldWriteJson() {
        results = List.of(effective());

        final int exit = run("config", "--effective", FILE.toString(), "--format", "json");

        assertThat(exit).isZero();
        assertThat(out.toString().strip()).startsWith("[{\"application\":\"order\"")
            .contains("{\"value\":\"adapter.mapper..\",\"origin\":\"convention:technicalPackages\"}");
    }

    @Test
    @DisplayName("needs --effective and a known format, and reports applications that fail")
    void shouldRejectInvalidInput() {
        assertThat(run("config", FILE.toString())).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(run("config", "--effective", "--format", "xml")).isEqualTo(RunCommand.INVALID_INPUT);

        results = List.of(new EffectiveConfiguration("billing", Path.of("billing.yaml"), null, null, 0,
            new ApplicationFailure(FailureStage.CONFIGURATION, "unreadable", List.of())));
        assertThat(run("config", "--effective")).isEqualTo(RunCommand.FAILED);
        assertThat(err.toString()).contains("billing: unreadable");
    }

    private static EffectiveConfiguration effective() {
        final DddlensConfiguration file = new DddlensConfiguration(1, "com.example",
            new DddlensConfiguration.ScopeConfig(List.of("domain.."), List.of("adapter.mapper.."), null), null, null,
            null, null, new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, "adapter.out..",
                "application..port.out..", null, null), null, null);
        final ConventionReport report = new ConventionReport(List.of(
            new ConventionEntry(Convention.TECHNICAL_PACKAGES, "scope.ignorePackages", "adapter.mapper.."),
            new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "adapters.out.portPackage", "application..port.out..")),
            List.of(new ConventionEffect(Convention.TECHNICAL_PACKAGES, 1, List.of("adapter.mapper.."))),
            Set.of(Convention.NESTED_TYPES), List.of(new RedundantEntry("rules", "ports", "profileRules:hexagonal")));
        return new EffectiveConfiguration("order", Path.of("order.yaml"), file.withConventions(
            new ConventionSettings(Set.of(Convention.NESTED_TYPES), null, report)), "hexagonal", 3, null);
    }

    private int run(final String... args) {
        commands.clear();
        return DddlensCommand.execute(args, new PrintWriter(out, true), new PrintWriter(err, true), () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> useCase, new PluginChoice(), List::of);
    }
}
