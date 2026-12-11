package de.kimmlingen.dddlens.application.error;

/**
 * Failure of a dddlens run that is not a finding about the analysed application, e.g. an invalid configuration or
 * an unreadable class file.
 */
public class DddlensException extends RuntimeException {

    private final String code;

    /**
     * Creates the exception.
     *
     * @param code    error code, e.g. {@code DDDLENS-001}
     * @param message message
     */
    public DddlensException(final String code, final String message) {
        super(code + " " + message);
        this.code = code;
    }

    /**
     * Creates the exception with a cause.
     *
     * @param code    error code
     * @param message message
     * @param cause   cause
     */
    public DddlensException(final String code, final String message, final Throwable cause) {
        super(code + " " + message, cause);
        this.code = code;
    }

    /**
     * Returns the error code.
     *
     * @return the code
     */
    public String code() {
        return code;
    }

    /** Error code: configuration file invalid. */
    public static final String INVALID_CONFIGURATION = "DDDLENS-001";
    /** Error code: class input unreadable. */
    public static final String UNREADABLE_CLASSES = "DDDLENS-002";
    /** Error code: output cannot be written. */
    public static final String OUTPUT_FAILED = "DDDLENS-003";
    /** Error code: workspace file invalid. */
    public static final String INVALID_WORKSPACE = "DDDLENS-004";
    /** Error code: artifacts cannot be resolved. */
    public static final String UNRESOLVABLE_ARTIFACTS = "DDDLENS-005";
    /** Error code: build failed or exceeded its time limit. */
    public static final String BUILD_FAILED = "DDDLENS-006";
    /** Error code: a declared relationship names a client or interface that does not exist. */
    public static final String UNKNOWN_REFERENCE = "DDDLENS-007";
    /** Error code: input of a comparison invalid, e.g. a missing or invalid export or an unknown state. */
    public static final String INVALID_INPUT = "DDDLENS-008";
    /** Error code: a renderer of images cannot be provided or started. */
    public static final String RENDERER_UNAVAILABLE = "DDDLENS-009";
    /** Error code: a file that is never overwritten exists already, e.g. a configuration. */
    public static final String FILE_EXISTS = "DDDLENS-010";
    /** Error code: a project directory holds no usable Maven or Gradle project, e.g. neither a POM nor a Gradle
     *  build, no module of an analysed artifact or a parent POM that cannot be resolved. */
    public static final String INVALID_PROJECT = "DDDLENS-011";
    /** Error code: compiled classes are requested, but a module has none. */
    public static final String CLASSES_MISSING = "DDDLENS-012";
    /** Error code: the sources cannot be compiled at all, e.g. the compiler process does not start. */
    public static final String COMPILATION_FAILED = "DDDLENS-013";
    /** Error code: a repository cannot be fetched, e.g. git is missing, the address or state is unknown, or the
     *  copy is missing without fetching. */
    public static final String FETCH_FAILED = "DDDLENS-014";
    /** Error code: the copy of a repository has local changes and is left as it is. */
    public static final String CHECKOUT_MODIFIED = "DDDLENS-015";
    /** Error code: a file changed since it was read, so a change based on the old content is not written. */
    public static final String FILE_CHANGED = "DDDLENS-016";
}
