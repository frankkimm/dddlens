package de.kimmlingen.dddlens.adapter.out.java.api;

/**
 * Declaration of a declared client.
 *
 * @param name name of the partner system; {@code null} if not declared
 * @param url  address; {@code null} if not declared
 * @param path path of all operations; {@code null} if not declared
 */
public record DeclaredClient(String name, String url, String path) {
}
