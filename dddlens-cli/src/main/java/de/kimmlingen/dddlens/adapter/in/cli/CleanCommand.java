package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import de.kimmlingen.dddlens.application.workspace.model.StateCopy;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase.ClearCopiesCommand;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;
import picocli.CommandLine.TypeConversionException;

/**
 * {@code dddlens clean}: lists the copies of states that comparisons and fixed states leave in the folder for copies,
 * with size and last use, and removes them.
 */
@Command(name = "clean", mixinStandardHelpOptions = true,
    description = "List and remove the copies of states of the projects of a workspace.")
public class CleanCommand implements Callable<Integer> {

    /** Exit code: listed or removed. */
    public static final int DONE = 0;

    /** Exit code: invalid input. */
    public static final int INVALID_INPUT = 2;

    private final Supplier<ClearCopiesUseCase> clearCopies;

    @Spec
    private CommandSpec spec;

    @Option(names = "--workspace", paramLabel = "<workspace-file>", defaultValue = RunCommand.DEFAULT_WORKSPACE,
        description = "Workspace file; default: " + RunCommand.DEFAULT_WORKSPACE + ".")
    private Path workspace;

    @Option(names = "--older-than", paramLabel = "<duration>", converter = AgeConverter.class,
        description = "Only copies not used for this long, e.g. 30d or 12h; default: every copy.")
    private Duration olderThan;

    @Option(names = "--dry-run", description = "List what would be removed, remove nothing.")
    private boolean dryRun;

    @Option(names = "--all", description = "Remove also the copies a fixed state of the workspace file points to.")
    private boolean all;

    /**
     * Creates the command.
     *
     * @param clearCopies use case that lists and removes the copies, created only when the command runs
     */
    public CleanCommand(final Supplier<ClearCopiesUseCase> clearCopies) {
        this.clearCopies = Objects.requireNonNull(clearCopies, "clearCopies");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        final ClearedCopies cleared;
        try {
            cleared = clearCopies.get().execute(new ClearCopiesCommand(workspace.toAbsolutePath().normalize(),
                olderThan, dryRun, all));
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            err.flush();
            return INVALID_INPUT;
        }
        for (final StateCopy copy : cleared.copies()) {
            final String mark = cleared.removed().contains(copy) ? (dryRun ? "would remove" : "removed")
                : cleared.kept().contains(copy) ? "kept (fixed state)" : "kept";
            out.println(copy.project() + "  " + (copy.commit() == null ? "?" : copy.commit().substring(0, 12)) + "  "
                + megabytes(copy.bytes()) + "  last used " + copy.lastUsed() + "  " + mark);
        }
        final long freed = cleared.removed().stream().mapToLong(StateCopy::bytes).sum();
        out.println(cleared.copies().size() + " copies, " + cleared.removed().size()
            + (dryRun ? " would be removed (" : " removed (") + megabytes(freed) + ")");
        out.flush();
        return DONE;
    }

    private static String megabytes(final long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /**
     * Reads an age such as {@code 30d}, {@code 12h} or {@code 90m}.
     */
    static final class AgeConverter implements ITypeConverter<Duration> {

        private static final Pattern AGE = Pattern.compile("(\\d+)([dhm])");

        /** {@inheritDoc}. */
        @Override
        public Duration convert(final String value) {
            final Matcher matcher = AGE.matcher(value.strip());
            if (!matcher.matches()) {
                throw new TypeConversionException("'" + value + "' is no age; use e.g. 30d, 12h or 90m");
            }
            final long amount = Long.parseLong(matcher.group(1));
            return switch (matcher.group(2)) {
                case "d" -> Duration.ofDays(amount);
                case "h" -> Duration.ofHours(amount);
                default -> Duration.ofMinutes(amount);
            };
        }
    }
}
