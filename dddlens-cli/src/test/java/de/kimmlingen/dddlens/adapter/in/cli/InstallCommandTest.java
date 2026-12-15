package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Action;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Result;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("InstallCommand")
class InstallCommandTest {

    private static final Path BIN = Path.of("/home/u/.dddlens/bin");

    private final StringWriter out = new StringWriter();

    private final StringWriter err = new StringWriter();

    private final List<Action> actions = new ArrayList<>();

    private StartScripts scripts = new StartScripts(BIN, List.of(BIN.resolve("dddlens"), BIN.resolve("dddlens.cmd")),
        "export PATH=\"/home/u/.dddlens/bin:$PATH\"", false);

    private int run(final ManageMachineUseCase machine) {
        final CommandLine line = new CommandLine(new InstallCommand(() -> machine));
        line.setOut(new PrintWriter(out, true));
        line.setErr(new PrintWriter(err, true));
        return line.execute();
    }

    private Result answer(final ManageMachineUseCase.Command command) {
        actions.add(command.action());
        return new Result(MachineSettings.NONE, new MachineFolder(BIN.getParent(), "default",
            BIN.resolveSibling("cache"), 0, Path.of("/home/u/.m2/repository"), scripts));
    }

    @Test
    @DisplayName("writes the start scripts and shows how to add their folder to the PATH")
    void shouldWriteTheStartScripts() {
        assertThat(run(this::answer)).isEqualTo(InstallCommand.DONE);

        assertThat(actions).containsExactly(Action.INSTALL_SCRIPTS);
        assertThat(out.toString()).contains("Start scripts in " + BIN, "  dddlens.cmd",
            "export PATH=\"/home/u/.dddlens/bin:$PATH\"").doesNotContain("Removed");
    }

    @Test
    @DisplayName("names the start scripts of an earlier version it removed")
    void shouldNameTheRemovedScripts() {
        scripts = new StartScripts(BIN, List.of(BIN.resolve("dddlens")), List.of(BIN.resolve("dddlens-ui"),
            BIN.resolve("dddlens-ui.cmd")), "hint", true);

        assertThat(run(this::answer)).isEqualTo(InstallCommand.DONE);
        assertThat(out.toString()).contains("Removed start scripts of an earlier version (dddlens ui replaces them):",
            "  dddlens-ui", "  dddlens-ui.cmd");
    }

    @Test
    @DisplayName("says so when the folder is on the PATH already")
    void shouldSayTheFolderIsOnThePath() {
        scripts = new StartScripts(BIN, List.of(BIN.resolve("dddlens")), "hint", true);

        assertThat(run(this::answer)).isEqualTo(InstallCommand.DONE);
        assertThat(out.toString()).contains("on the PATH already").doesNotContain("hint");
    }

    @Test
    @DisplayName("fails without a start artifact to start and when the folder cannot be written")
    void shouldFail() {
        scripts = new StartScripts(BIN, List.of(), "hint", false);
        assertThat(run(this::answer)).isEqualTo(InstallCommand.FAILED);
        assertThat(err.toString()).contains("java -jar dddlens-<version>.jar install");

        assertThat(run(command -> {
            throw new DddlensException(DddlensException.INVALID_INPUT, "cannot write " + BIN);
        })).isEqualTo(InstallCommand.FAILED);
        assertThat(err.toString()).contains("cannot write");
    }
}
