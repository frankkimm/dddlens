package de.kimmlingen.dddlens.launcher;

/**
 * A main class the tests put into a jar and start like dddlens: records its arguments and its class loader in system
 * properties, since it runs in a class loader of its own; the argument {@code fail} makes it throw.
 */
public final class FakeMain {

    /** System property with the arguments of the last start. */
    static final String ARGS = "launcher.test.args";

    /** System property with the class loader of the last start and its parent. */
    static final String LOADER = "launcher.test.loader";

    private FakeMain() {
    }

    /**
     * Records the start.
     *
     * @param args the arguments
     */
    public static void main(final String[] args) {
        if (args.length > 0 && "fail".equals(args[0])) {
            throw new IllegalStateException("failed on purpose");
        }
        System.setProperty(ARGS, String.join(" ", args));
        final ClassLoader loader = FakeMain.class.getClassLoader();
        System.setProperty(LOADER, loader.getName() + " < " + loader.getParent().getName() + " context "
            + (Thread.currentThread().getContextClassLoader() == loader));
    }
}
