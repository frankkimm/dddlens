package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import de.kimmlingen.dddlens.application.wizard.port.out.PathDialogPort;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Shows the dialog of the operating system through a program of the system: PowerShell with Windows Forms on Windows,
 * {@code osascript} on macOS, {@code zenity} or {@code kdialog} on Linux with a screen. Title and start folder go to
 * the program as environment variables or arguments, never as part of a script, so that no text can change what runs.
 * One dialog at a time; the dialog stays in front of other windows.
 */
public class NativePathDialogAdapter implements PathDialogPort {

    /** Environment variable with the title of the dialog. */
    static final String TITLE = "DDDLENS_DIALOG_TITLE";

    /** Environment variable with the start folder of the dialog. */
    static final String START = "DDDLENS_DIALOG_START";

    /** Environment variable with the process id of the server; the dialog ends when that process is gone. */
    static final String PARENT = "DDDLENS_DIALOG_PARENT";

    /** The program of the dialog that is open, ended when the server stops. */
    private static final AtomicReference<Process> OPEN = new AtomicReference<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            final Process open = OPEN.get();
            if (open != null) {
                open.descendants().forEach(ProcessHandle::destroyForcibly);
                open.destroyForcibly();
            }
        }, "dddlens-dialog-end"));
    }

    private static final long TIMEOUT_MINUTES = 15;

    private static final String WINDOWS_FORMS = String.join("\n",
        "$ErrorActionPreference = 'Stop'",
        "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
        "Add-Type -AssemblyName System.Windows.Forms",
        "[System.Windows.Forms.Application]::EnableVisualStyles()",
        "$owner = New-Object System.Windows.Forms.Form",
        "$owner.ShowInTaskbar = $false",
        "$owner.StartPosition = 'CenterScreen'",
        "$owner.Size = New-Object System.Drawing.Size(1, 1)",
        "$owner.Opacity = 0",
        "$owner.Show()",
        // Windows keeps the window of a process in the background unless the process has the foreground. As soon as
        // the dialog is open, a timer finds its window, makes it stay on top and brings it to the front with the input
        // of the window in front, usually the browser.
        "try {",
        "Add-Type -TypeDefinition @'",
        "using System;",
        "using System.Runtime.InteropServices;",
        "public static class DddlensFront {",
        "    public delegate bool EnumProc(IntPtr window, IntPtr data);",
        "    [DllImport(\"user32.dll\")] static extern bool EnumThreadWindows(uint thread, EnumProc callback, IntPtr data);",
        "    [DllImport(\"user32.dll\")] static extern bool IsWindowVisible(IntPtr window);",
        "    [DllImport(\"kernel32.dll\")] static extern uint GetCurrentThreadId();",
        "    [DllImport(\"user32.dll\")] static extern IntPtr GetForegroundWindow();",
        "    [DllImport(\"user32.dll\")] static extern uint GetWindowThreadProcessId(IntPtr window, out uint process);",
        "    [DllImport(\"user32.dll\")] static extern bool AttachThreadInput(uint from, uint to, bool attach);",
        "    [DllImport(\"user32.dll\")] static extern bool SetForegroundWindow(IntPtr window);",
        "    [DllImport(\"user32.dll\")] static extern bool BringWindowToTop(IntPtr window);",
        "    [DllImport(\"user32.dll\")] static extern bool SetWindowPos(IntPtr window, IntPtr after, int x, int y, int cx, int cy, uint flags);",
        "    public static IntPtr Dialog(IntPtr owner) {",
        "        IntPtr found = IntPtr.Zero;",
        "        EnumThreadWindows(GetCurrentThreadId(), (window, data) => {",
        "            if (window != owner && IsWindowVisible(window)) { found = window; return false; }",
        "            return true;",
        "        }, IntPtr.Zero);",
        "        return found;",
        "    }",
        "    public static void Front(IntPtr window) {",
        "        uint process;",
        "        uint front = GetWindowThreadProcessId(GetForegroundWindow(), out process);",
        "        uint own = GetCurrentThreadId();",
        "        AttachThreadInput(own, front, true);",
        "        SetWindowPos(window, new IntPtr(-1), 0, 0, 0, 0, 0x0001 | 0x0002 | 0x0040);",
        "        BringWindowToTop(window);",
        "        SetForegroundWindow(window);",
        "        AttachThreadInput(own, front, false);",
        "    }",
        "}",
        "'@",
        "  $front = New-Object System.Windows.Forms.Timer",
        "  $front.Interval = 100",
        "  $front.Add_Tick({",
        "    $window = [DddlensFront]::Dialog($owner.Handle)",
        "    if ($window -ne [IntPtr]::Zero) { $front.Stop(); [DddlensFront]::Front($window) }",
        "  })",
        "  $front.Start()",
        "} catch { }",
        // a dialog nobody answers does not stay: it ends when the server is gone, even if that was killed, and after
        // the time limit
        "$started = Get-Date",
        "$watch = New-Object System.Windows.Forms.Timer",
        "$watch.Interval = 1000",
        "$watch.Add_Tick({",
        "  $gone = $env:" + PARENT + " -and -not (Get-Process -Id ([int]$env:" + PARENT
            + ") -ErrorAction SilentlyContinue)",
        "  if ($gone -or ((Get-Date) - $started).TotalMinutes -ge " + TIMEOUT_MINUTES + ") {",
        "    $watch.Stop(); [System.Environment]::Exit(0) }",
        "})",
        "$watch.Start()");

    private static final String WINDOWS_DIRECTORY = String.join("\n", WINDOWS_FORMS,
        "$dialog = New-Object System.Windows.Forms.FolderBrowserDialog",
        "$dialog.Description = $env:" + TITLE,
        "try { $dialog.UseDescriptionForTitle = $true } catch { }",
        "if ($env:" + START + ") { $dialog.SelectedPath = $env:" + START + " }",
        "if ($dialog.ShowDialog($owner) -eq [System.Windows.Forms.DialogResult]::OK) {"
            + " [Console]::Out.Write($dialog.SelectedPath) }",
        "$owner.Close()");

    private static final String WINDOWS_YAML = String.join("\n", WINDOWS_FORMS,
        "$dialog = New-Object System.Windows.Forms.OpenFileDialog",
        "$dialog.Title = $env:" + TITLE,
        "$dialog.Filter = 'YAML (*.yaml;*.yml)|*.yaml;*.yml'",
        "if ($env:" + START + ") { $dialog.InitialDirectory = $env:" + START + " }",
        "if ($dialog.ShowDialog($owner) -eq [System.Windows.Forms.DialogResult]::OK) {"
            + " [Console]::Out.Write($dialog.FileName) }",
        "$owner.Close()");

    private static final String WINDOWS_PROGRAM = String.join("\n", WINDOWS_FORMS,
        "$dialog = New-Object System.Windows.Forms.OpenFileDialog",
        "$dialog.Title = $env:" + TITLE,
        "$dialog.Filter = 'Programs (*.exe)|*.exe|All files (*.*)|*.*'",
        "if ($env:" + START + ") { $dialog.InitialDirectory = $env:" + START + " }",
        "if ($dialog.ShowDialog($owner) -eq [System.Windows.Forms.DialogResult]::OK) {"
            + " [Console]::Out.Write($dialog.FileName) }",
        "$owner.Close()");

    private final String os;

    private final Map<String, String> environment;

    private final Function<String, Optional<Path>> programs;

    /**
     * Creates the adapter for the running system.
     */
    public NativePathDialogAdapter() {
        this(System.getProperty("os.name", ""), System.getenv(), NativePathDialogAdapter::onPath);
    }

    /**
     * Creates the adapter for a given system, for tests.
     *
     * @param os          name of the operating system as in {@code os.name}
     * @param environment environment variables
     * @param programs    finds a program by name on the path
     */
    NativePathDialogAdapter(final String os, final Map<String, String> environment,
            final Function<String, Optional<Path>> programs) {
        this.os = os.toLowerCase(Locale.ROOT);
        this.environment = Map.copyOf(environment);
        this.programs = programs;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean available() {
        return command(PathKind.DIRECTORY, "", null).isPresent();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized Optional<Path> choose(final PathKind kind, final String title, final Path start) {
        return command(kind, title == null ? "" : title, start).flatMap(NativePathDialogAdapter::run)
            .flatMap(NativePathDialogAdapter::chosen);
    }

    /**
     * Runs the program of a dialog and waits until it ends.
     *
     * @param dialog program, arguments and environment
     * @return what it printed; empty if it cannot be started or does not end in time
     */
    static Optional<String> run(final Dialog dialog) {
        final ProcessBuilder builder = new ProcessBuilder(dialog.arguments())
            .redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().putAll(dialog.environment());
        Process process = null;
        try {
            process = builder.start();
            OPEN.set(process);
            process.getOutputStream().close();
            // the output is only a path; waiting first keeps the time limit, reading first would block until the end
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                return Optional.empty();
            }
            try (InputStream in = process.getInputStream()) {
                return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (final IOException e) {
            return Optional.empty();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            return Optional.empty();
        } finally {
            OPEN.compareAndSet(process, null);
        }
    }

    /**
     * A script for {@code -EncodedCommand} of PowerShell: Base64 of its UTF-16LE bytes.
     *
     * @param script the script
     * @return the encoded script
     */
    static String encoded(final String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    /**
     * The script of an encoded command, the reverse of {@link #encoded(String)}.
     *
     * @param encoded the encoded script
     * @return the script
     */
    static String decoded(final String encoded) {
        return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_16LE);
    }

    /**
     * The program that shows the dialog on this system.
     *
     * @param kind  what may be chosen
     * @param title title of the dialog
     * @param start start folder or {@code null}
     * @return arguments and environment; empty if there is no screen or no program
     */
    Optional<Dialog> command(final PathKind kind, final String title, final Path start) {
        final String folder = start == null ? "" : start.toString();
        if (os.startsWith("windows")) {
            final Optional<Path> shell = programs.apply("pwsh").or(() -> programs.apply("powershell"));
            // Encoded, because Windows drops the quotation marks of a script passed as plain text on the command
            // line; the part that brings the dialog to the front would then not compile and the dialog would stay
            // behind the browser.
            return shell.map(program -> new Dialog(List.of(program.toString(), "-NoProfile", "-NonInteractive",
                "-Sta", "-EncodedCommand", encoded(switch (kind) {
                    case DIRECTORY -> WINDOWS_DIRECTORY;
                    case YAML_FILE -> WINDOWS_YAML;
                    case PROGRAM -> WINDOWS_PROGRAM;
                })),
                Map.of(TITLE, title, START, folder, PARENT, String.valueOf(ProcessHandle.current().pid()))));
        }
        if (os.contains("mac")) {
            final String choose = switch (kind) {
                case DIRECTORY -> "choose folder with prompt (item 1 of argv)";
                case YAML_FILE -> "choose file with prompt (item 1 of argv) of type {\"yaml\", \"yml\"}";
                case PROGRAM -> "choose file with prompt (item 1 of argv)";
            };
            final String place = start == null ? "" : " default location (POSIX file (item 2 of argv))";
            return programs.apply("osascript").map(program -> new Dialog(List.of(program.toString(),
                "-e", "on run argv", "-e", "tell application \"System Events\" to activate",
                "-e", "POSIX path of (" + choose + place + ")", "-e", "end run", title, folder), Map.of()));
        }
        if (blank(environment.get("DISPLAY")) && blank(environment.get("WAYLAND_DISPLAY"))) {
            return Optional.empty();
        }
        final Optional<Path> zenity = programs.apply("zenity");
        if (zenity.isPresent()) {
            final List<String> arguments = new ArrayList<>(List.of(zenity.get().toString(), "--file-selection",
                "--title=" + title));
            if (kind == PathKind.DIRECTORY) {
                arguments.add("--directory");
            } else if (kind == PathKind.YAML_FILE) {
                arguments.add("--file-filter=YAML | *.yaml *.yml");
            }
            if (start != null) {
                arguments.add("--filename=" + folder + File.separator);
            }
            return Optional.of(new Dialog(arguments, Map.of()));
        }
        return programs.apply("kdialog").map(program -> new Dialog(kind == PathKind.DIRECTORY
            ? List.of(program.toString(), "--title", title, "--getexistingdirectory", start == null ? "." : folder)
            : List.of(program.toString(), "--title", title, "--getopenfilename", start == null ? "." : folder,
                kind == PathKind.YAML_FILE ? "*.yaml *.yml" : "*"), Map.of()));
    }

    /** The path a dialog printed; empty if it printed none, e.g. after cancel. */
    static Optional<Path> chosen(final String output) {
        // Windows PowerShell may start its output with a byte order mark
        final String line = output.replace("\uFEFF", "").strip();
        if (line.isEmpty()) {
            return Optional.empty();
        }
        final String path = line.length() > 1 && (line.endsWith("/") || line.endsWith("\\")) ? line.substring(0,
            line.length() - 1) : line;
        return Optional.of(Path.of(path));
    }

    private static boolean blank(final String text) {
        return text == null || text.isBlank();
    }

    private static Optional<Path> onPath(final String name) {
        final String path = System.getenv("PATH");
        if (path == null) {
            return Optional.empty();
        }
        final boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
        for (final String folder : path.split(File.pathSeparator)) {
            if (folder.isBlank()) {
                continue;
            }
            for (final String file : windows ? List.of(name + ".exe") : List.of(name)) {
                try {
                    final Path candidate = Path.of(folder.strip(), file);
                    if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                        return Optional.of(candidate);
                    }
                } catch (final RuntimeException e) {
                    // a malformed entry of the path is skipped
                }
            }
        }
        return Optional.empty();
    }

    /**
     * A program call that shows a dialog.
     *
     * @param arguments   program and arguments
     * @param environment additional environment variables
     */
    record Dialog(List<String> arguments, Map<String, String> environment) {

        /**
         * Copies the components.
         *
         * @param arguments   not {@code null}
         * @param environment not {@code null}
         */
        Dialog {
            arguments = List.copyOf(arguments);
            environment = Map.copyOf(environment);
        }
    }
}
