package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Action;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Command;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/**
 * {@code dddlens install}: writes the start scripts of the start artifact ({@code dddlens <command>},
 * {@code dddlens ui}) into {@code bin/} of the central folder of dddlens ({@code ~/.dddlens} or {@code DDDLENS_HOME})
 * and tells how to add that folder to the {@code PATH}; the {@code PATH} itself stays as it is.
 */
@picocli.CommandLine.Command(name = "install", mixinStandardHelpOptions = true,
    description = "Write the start scripts into bin/ of the central folder of dddlens (~/.dddlens or DDDLENS_HOME).")
public class InstallCommand implements Callable<Integer> {

    /** Exit code: written. */
    public static final int DONE = 0;

    /** Exit code: nothing written. */
    public static final int FAILED = 1;

    private final Supplier<ManageMachineUseCase> machine;

    @Spec
    private CommandSpec spec;

    /**
     * Creates the command.
     *
     * @param machine use case for the central folder, created only when the command runs
     */
    public InstallCommand(final Supplier<ManageMachineUseCase> machine) {
        this.machine = Objects.requireNonNull(machine, "machine");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        final StartScripts scripts;
        try {
            scripts = machine.get().execute(new Command(Action.INSTALL_SCRIPTS)).folder().scripts();
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            err.flush();
            return FAILED;
        }
        if (scripts.written().isEmpty()) {
            err.println("No start scripts written: dddlens was not started from its start artifact "
                + "(java -jar dddlens-<version>.jar install).");
            err.flush();
            return FAILED;
        }
        out.println("Start scripts in " + scripts.folder() + ":");
        for (final Path script : scripts.written()) {
            out.println("  " + script.getFileName());
        }
        if (!scripts.removed().isEmpty()) {
            out.println("Removed start scripts of an earlier version (dddlens ui replaces them):");
            for (final Path script : scripts.removed()) {
                out.println("  " + script.getFileName());
            }
        }
        if (scripts.onPath()) {
            out.println("The folder is on the PATH already.");
        } else {
            out.println("Add the folder to the PATH, e.g.:");
            out.println("  " + scripts.pathHint());
        }
        out.flush();
        return DONE;
    }
}
