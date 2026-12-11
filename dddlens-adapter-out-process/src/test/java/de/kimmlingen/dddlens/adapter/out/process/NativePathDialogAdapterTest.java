package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("NativePathDialogAdapter")
class NativePathDialogAdapterTest {

    private static final Path START = Path.of("projects", "Ordner mit Ümlaut");

    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    @Test
    @DisplayName("runs the program of a dialog and reads what it prints; nothing if it cannot start")
    void shouldRunTheProgram() {
        assertThat(NativePathDialogAdapter.run(new NativePathDialogAdapter.Dialog(List.of(JAVA, "--version"),
            Map.of(NativePathDialogAdapter.TITLE, "t")))).hasValueSatisfying(output ->
                assertThat(output).contains(String.valueOf(Runtime.version().feature())));
        assertThat(NativePathDialogAdapter.run(new NativePathDialogAdapter.Dialog(List.of("dddlens-no-such-program"),
            Map.of()))).isEmpty();
    }

    @Test
    @DisplayName("finds the programs of the running system on the path without opening a dialog")
    void shouldLookAtTheRunningSystem() {
        final NativePathDialogAdapter adapter = new NativePathDialogAdapter();

        assertThat(adapter.available()).isEqualTo(adapter.command(PathKind.YAML_FILE, "t", null).isPresent());
    }

    @Test
    @DisplayName("uses PowerShell on Windows with title and start folder only in the environment")
    void shouldUsePowerShellOnWindows() {
        final NativePathDialogAdapter adapter = adapter("Windows 11", Map.of(), "powershell");

        final NativePathDialogAdapter.Dialog dialog = adapter.command(PathKind.DIRECTORY, "Projekt'; Remove-Item x",
            START).orElseThrow();

        assertThat(dialog.arguments().getFirst()).endsWith("powershell");
        assertThat(dialog.arguments()).contains("-Sta", "-NoProfile", "-EncodedCommand");
        // the script goes encoded: as plain text Windows would drop its quotation marks, and the part bringing the
        // dialog to the front would not compile
        final String script = NativePathDialogAdapter.decoded(dialog.arguments().getLast());
        assertThat(script).contains("FolderBrowserDialog", "[DllImport(\"user32.dll\")]").doesNotContain("Remove-Item");
        assertThat(dialog.environment()).containsEntry(NativePathDialogAdapter.TITLE, "Projekt'; Remove-Item x")
            .containsEntry(NativePathDialogAdapter.START, START.toString());
        // the dialog ends by itself when the server is gone or after the time limit
        assertThat(dialog.environment()).containsEntry(NativePathDialogAdapter.PARENT,
            String.valueOf(ProcessHandle.current().pid()));
        assertThat(script).contains("$watch", "Exit(0)");
        assertThat(NativePathDialogAdapter.decoded(adapter.command(PathKind.YAML_FILE, "t", null).orElseThrow()
            .arguments().getLast())).contains("OpenFileDialog", "*.yaml;*.yml");
        assertThat(NativePathDialogAdapter.decoded(adapter.command(PathKind.PROGRAM, "t", null).orElseThrow()
            .arguments().getLast())).contains("OpenFileDialog", "*.exe");
        assertThat(adapter.available()).isTrue();
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("passes a script with quotation marks to PowerShell unchanged, so that its C# part compiles")
    void shouldKeepTheQuotationMarksOfTheScript() throws Exception {
        final String script = String.join("\n", "$ErrorActionPreference = 'Stop'",
            "Add-Type -TypeDefinition @'",
            "using System; using System.Runtime.InteropServices;",
            "public static class QuoteCheck { [DllImport(\"user32.dll\")] public static extern IntPtr GetDesktopWindow(); }",
            "'@",
            "[Console]::Out.Write('compiled')");
        final Process process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
            "-EncodedCommand", NativePathDialogAdapter.encoded(script)).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        process.getOutputStream().close();

        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertThat(process.waitFor(2, TimeUnit.MINUTES)).isTrue();
        assertThat(output).endsWith("compiled");
    }

    @Test
    @DisplayName("prefers pwsh to the older PowerShell on Windows")
    void shouldPreferPwsh() {
        assertThat(adapter("Windows 11", Map.of(), "pwsh", "powershell").command(PathKind.DIRECTORY, "t", null)
            .orElseThrow().arguments().getFirst()).endsWith("pwsh");
    }

    @Test
    @DisplayName("uses osascript on macOS with title and start as arguments")
    void shouldUseOsascriptOnMac() {
        final NativePathDialogAdapter.Dialog dialog = adapter("Mac OS X", Map.of(), "osascript")
            .command(PathKind.YAML_FILE, "Workspace", START).orElseThrow();

        assertThat(dialog.arguments()).contains("on run argv", "end run");
        assertThat(String.join(" ", dialog.arguments())).contains("choose file", "default location");
        assertThat(dialog.arguments().subList(dialog.arguments().size() - 2, dialog.arguments().size()))
            .containsExactly("Workspace", START.toString());
    }

    @Test
    @DisplayName("needs a screen on Linux and takes zenity or else kdialog")
    void shouldNeedScreenOnLinux() {
        assertThat(adapter("Linux", Map.of(), "zenity").available()).isFalse();
        assertThat(adapter("Linux", Map.of("DISPLAY", ":0"), "zenity").command(PathKind.DIRECTORY, "t", START)
            .orElseThrow().arguments()).contains("--file-selection", "--directory", "--title=t");
        assertThat(adapter("Linux", Map.of("WAYLAND_DISPLAY", "wayland-0"), "kdialog")
            .command(PathKind.YAML_FILE, "t", null).orElseThrow().arguments()).contains("--getopenfilename", ".");
        assertThat(adapter("Linux", Map.of("DISPLAY", ":0")).available()).isFalse();
        assertThat(adapter("Windows 11", Map.of()).available()).isFalse();
    }

    @Test
    @DisplayName("reads the chosen path and nothing after cancel")
    void shouldReadChosenPath() {
        assertThat(NativePathDialogAdapter.chosen("\uFEFFC:\\Projekte\\shop\r\n")).contains(Path.of("C:\\Projekte\\shop"));
        assertThat(NativePathDialogAdapter.chosen("/home/me/shop/\n")).contains(Path.of("/home/me/shop"));
        assertThat(NativePathDialogAdapter.chosen("  \n")).isEmpty();
        assertThat(adapter("Linux", Map.of()).choose(PathKind.DIRECTORY, "t", null)).isEmpty();
    }

    private static NativePathDialogAdapter adapter(final String os, final Map<String, String> environment,
            final String... programs) {
        final Set<String> known = Set.of(programs);
        final Function<String, Optional<Path>> find = name -> known.contains(name)
            ? Optional.of(Path.of("/usr/bin", name)) : Optional.empty();
        return new NativePathDialogAdapter(os, environment, find);
    }

    @Test
    @DisplayName("knows the kinds of the port")
    void shouldKnowKinds() {
        assertThat(List.of(PathKind.values())).containsExactly(PathKind.DIRECTORY, PathKind.YAML_FILE, PathKind.PROGRAM);
    }
}
