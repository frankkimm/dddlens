package de.kimmlingen.dddlens.launcher;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts a main class from a class path.
 */
@FunctionalInterface
public interface Starter {

    /**
     * Starts the main class and returns when its {@code main} returns; a server keeps running in its own threads.
     *
     * @param mainClass the fully qualified name of the class
     * @param classpath its jar files
     * @param args      the arguments of {@code main}
     * @throws Exception if the class cannot be loaded or {@code main} throws
     */
    void start(String mainClass, List<Path> classpath, String[] args) throws Exception;

    /**
     * Starts in a class loader of its own whose parent is the platform class loader, so that the resolver of the
     * launcher stays invisible to dddlens; the class loader is the context class loader of the calling thread.
     *
     * @return the starter
     */
    static Starter isolated() {
        return (mainClass, classpath, args) -> {
            final List<URL> urls = new ArrayList<>();
            for (final Path jar : classpath) {
                try {
                    urls.add(jar.toUri().toURL());
                } catch (final MalformedURLException e) {
                    throw new IllegalArgumentException("not a file: " + jar, e);
                }
            }
            final URLClassLoader loader = new URLClassLoader("dddlens", urls.toArray(URL[]::new),
                ClassLoader.getPlatformClassLoader());
            Thread.currentThread().setContextClassLoader(loader);
            final Method main = loader.loadClass(mainClass).getMethod("main", String[].class);
            try {
                main.invoke(null, (Object) args);
            } catch (final InvocationTargetException e) {
                if (e.getCause() instanceof Exception cause) {
                    throw cause;
                }
                throw e;
            }
        };
    }
}
