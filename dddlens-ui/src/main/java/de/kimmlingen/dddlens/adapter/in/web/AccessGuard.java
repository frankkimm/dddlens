package de.kimmlingen.dddlens.adapter.in.web;

import io.javalin.http.Context;
import io.javalin.http.ForbiddenResponse;
import io.javalin.http.HandlerType;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Keeps other web pages in the browser of the user from triggering actions of the local server: every writing call
 * must carry the key of this start in a header and, if the browser names an origin, come from the server's own origin.
 * The key is handed out only to pages of the server's own origin.
 */
final class AccessGuard {

    /** Header with the key. */
    static final String HEADER = "X-Dddlens-Key";

    private final String key;

    /**
     * Creates the guard with a new random key.
     */
    AccessGuard() {
        final byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        this.key = HexFormat.of().formatHex(bytes);
    }

    /**
     * Returns the key.
     *
     * @return the key of this start
     */
    String key() {
        return key;
    }

    /**
     * Checks a request before it is handled.
     *
     * @param ctx the request
     * @throws ForbiddenResponse if a writing request lacks the key or comes from another origin
     */
    void check(final Context ctx) {
        final boolean writing = ctx.method() != HandlerType.GET && ctx.method() != HandlerType.HEAD
            && ctx.method() != HandlerType.OPTIONS;
        final boolean session = ctx.path().equals("/api/session");
        if (!writing && !session) {
            return;
        }
        if (!sameOrigin(ctx)) {
            throw new ForbiddenResponse("Requests from other origins are not allowed");
        }
        if (writing && !key.equals(ctx.header(HEADER))) {
            throw new ForbiddenResponse("The key of the session is missing or wrong");
        }
    }

    private static boolean sameOrigin(final Context ctx) {
        final String origin = ctx.header("Origin");
        if (origin == null) {
            return true;
        }
        final String host = ctx.header("Host");
        return host != null && (origin.equals("http://" + host) || origin.equals("https://" + host));
    }
}
