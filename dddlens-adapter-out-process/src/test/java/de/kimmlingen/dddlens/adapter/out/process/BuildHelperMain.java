package de.kimmlingen.dddlens.adapter.out.process;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stands in for a build command in tests, independent of the operating system.
 */
public final class BuildHelperMain {

    private BuildHelperMain() {
    }

    /**
     * Behaves according to the first argument.
     * <ul>
     * <li>{@code ok}: two lines on standard output, one on error output, a marker file in the working directory,
     * exit code 0</li>
     * <li>{@code fail}: 30 numbered lines, exit code 1</li>
     * <li>{@code hang}: one line, then waits much longer than any test</li>
     * </ul>
     *
     * @param args the mode
     * @throws Exception never expected
     */
    public static void main(final String[] args) throws Exception {
        switch (args[0]) {
            case "ok" -> {
                System.out.println("[INFO] Building order");
                System.err.println("[WARNING] deprecated API");
                System.out.println("[INFO] BUILD SUCCESS");
                Files.writeString(Path.of("built.marker"), "built");
                System.exit(0);
            }
            case "fail" -> {
                for (int line = 1; line <= 30; line++) {
                    System.out.println("line " + line);
                }
                System.exit(1);
            }
            case "hang" -> {
                System.out.println("waiting");
                System.out.flush();
                Thread.sleep(120_000);
                System.exit(0);
            }
            default -> System.exit(3);
        }
    }
}
