package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Site;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Value;
import de.kimmlingen.dddlens.adapter.out.java.api.CallSite;
import de.kimmlingen.dddlens.adapter.out.java.api.Creation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The code of an application for the Java technologies, read from class files with Byte Buddy and ASM.
 */
final class BytecodeCode implements JavaCode {

    private final CodeTypes code;
    private final CallSiteCache calls;
    private final String basePackage;
    private final List<Path> entries;
    private final List<JavaType> types;
    private final Function<JavaField, Optional<String>> configured;
    private final Set<String> serializers;

    /**
     * Creates the code.
     *
     * @param code        own types and class path
     * @param calls       calls and constants of the classes
     * @param basePackage base package of the own types
     * @param entries     analysed entries
     * @param configured  configuration value of a field, as the technologies read it
     * @param serializers calls that serialise their first argument, as {@code internalOwner#method}
     */
    BytecodeCode(final CodeTypes code, final CallSiteCache calls, final String basePackage, final List<Path> entries,
            final Function<JavaField, Optional<String>> configured, final Set<String> serializers) {
        this.configured = configured;
        this.serializers = Set.copyOf(serializers);
        this.code = code;
        this.calls = calls;
        this.basePackage = basePackage == null ? "" : basePackage;
        this.entries = List.copyOf(entries);
        this.types = code.types().values().stream().map(type -> BytecodeModel.type(type, code)).toList();
    }

    @Override
    public List<JavaType> types() {
        return types;
    }

    @Override
    public Optional<JavaType> find(final String name) {
        return code.find(name).map(type -> BytecodeModel.type(type, code));
    }

    @Override
    public Optional<JavaType> describe(final String name) {
        return code.describe(name).map(type -> BytecodeModel.type(type, code));
    }

    @Override
    public boolean own(final String name) {
        return basePackage.isEmpty() || name.startsWith(basePackage + ".");
    }

    @Override
    public Set<String> missingTypes(final String type) {
        return code.missingTypes(type);
    }

    @Override
    public Set<String> allSupertypes(final JavaType type) {
        try {
            return code.allSupertypes(BytecodeModel.description(type));
        } catch (final IllegalStateException e) {
            return Set.of();
        }
    }

    @Override
    public List<CallSite> calls(final JavaType type) {
        return calls.sites(type.name()).stream().map(BytecodeCode::site).toList();
    }

    @Override
    public List<Creation> creations(final JavaType type) {
        return calls.creations(type.name()).stream().map(creation -> new Creation(creation.method(),
            creation.factory(), argument(creation.argument()), creation.condition() == null ? null
                : new Creation.Condition(creation.condition().field(), creation.condition().constant(),
                    creation.condition().equal()))).toList();
    }

    @Override
    public List<JavaCode.ReturnValue> returns(final JavaType type) {
        return calls.returns(type.name()).stream().map(found -> new JavaCode.ReturnValue(found.method(),
            argument(found.value()))).toList();
    }

    @Override
    public Optional<String> constant(final String field) {
        return calls.constant(field);
    }

    @Override
    public Optional<String> configuredValue(final JavaField field) {
        return configured.apply(field);
    }

    @Override
    public Optional<byte[]> classFile(final JavaType type) {
        return code.classFile(type.name());
    }

    @Override
    public boolean classFileContains(final JavaType type, final String search) {
        final Optional<byte[]> classFile = code.classFile(type.name());
        return classFile.isPresent() && Pattern.compile(search)
            .matcher(new String(classFile.get(), StandardCharsets.ISO_8859_1)).find();
    }

    @Override
    public List<Path> entries() {
        return entries;
    }

    /**
     * Returns the own types and class path behind the code, for the readers of this package.
     *
     * @return the types
     */
    CodeTypes codeTypes() {
        return code;
    }

    private static CallSite site(final Site site) {
        return new CallSite(site.method(), site.owner(), site.name(),
            site.arguments().stream().map(BytecodeCode::argument).toList(),
            site.receiver() == null ? null : argument(site.receiver()), site.line());
    }

    @Override
    public boolean serializes(final CallSite site) {
        return serializers.contains(site.owner() + "#" + site.name());
    }

    private static CallSite.Argument argument(final Value value) {
        return new CallSite.Argument(value.text(), value.field(), value.type() == null || value.type().startsWith("[")
            ? null : value.type().replace('/', '.'), value.call() == null ? null : value.call().replace('/', '.'),
            value.parameter());
    }
}
