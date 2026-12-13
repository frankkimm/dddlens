package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Puts the processes of an application together: groups its models into versions and binds the steps to the code of
 * the applications it knows.
 */
public final class ProcessAssembly {

    private ProcessAssembly() {
    }

    /**
     * Assembles the processes of one application on its own.
     *
     * @param application name of the application
     * @param models      models read
     * @param code        what its code does with processes
     * @param findings    collects the findings
     * @return the processes of the application
     */
    public static ProcessFacts assemble(final String application, final List<ProcessModel> models,
            final ProcessCode code, final List<Finding> findings) {
        if (models.isEmpty() && code.empty()) {
            return ProcessFacts.NONE;
        }
        final List<ProcessEntry> entries = ProcessVersions.group(application, models, code.deployments(), findings);
        final ProcessBinding.Applied applied = new ProcessBinding.Applied(application, entries, code);
        final List<StepBinding> bindings = ProcessBinding.bind(applied, List.of(applied), findings);
        return new ProcessFacts(models, code, entries, bindings);
    }

    /**
     * Binds the processes of an application again against the code of all applications of a workspace.
     *
     * @param application name of the application
     * @param facts       its processes
     * @param all         the processes and code of all applications
     * @return the processes with the bindings across the workspace and the findings that follow from them
     */
    public static Rebound rebind(final String application, final ProcessFacts facts,
            final List<ProcessBinding.Applied> all) {
        final List<Finding> findings = new ArrayList<>();
        final ProcessBinding.Applied applied = new ProcessBinding.Applied(application, facts.entries(), facts.code());
        final List<StepBinding> bindings = ProcessBinding.bind(applied, all, findings);
        return new Rebound(facts.rebound(bindings, calledElsewhere(application, facts, all)), findings);
    }

    /**
     * Binds the processes of every application again against the code of all applications of a workspace.
     *
     * @param processes the processes by application; applications without processes may be left out
     * @return per application with processes its processes bound across the workspace, in the given order
     */
    public static Map<String, Rebound> acrossWorkspace(final Map<String, ProcessFacts> processes) {
        final List<ProcessBinding.Applied> all = new ArrayList<>();
        processes.forEach((name, facts) -> {
            if (!facts.empty()) {
                all.add(new ProcessBinding.Applied(name, facts.entries(), facts.code()));
            }
        });
        final Map<String, Rebound> rebound = new LinkedHashMap<>();
        processes.forEach((name, facts) -> {
            if (!facts.empty()) {
                rebound.put(name, rebind(name, facts, all));
            }
        });
        return rebound;
    }

    /** The processes the call activities of an application start that only another application holds. */
    private static List<ProcessFacts.CalledProcess> calledElsewhere(final String application,
            final ProcessFacts facts, final List<ProcessBinding.Applied> all) {
        final Set<String> own = new HashSet<>();
        facts.entries().forEach(entry -> entry.versions().forEach(version -> own.add(version.process().id())));
        final Map<String, ProcessFacts.CalledProcess> called = new TreeMap<>();
        facts.entries().forEach(entry -> entry.versions().forEach(version -> version.process().elements().stream()
            .filter(element -> element.kind() == ElementKind.CALL_ACTIVITY && element.calledProcess() != null
                && !element.calledProcess().startsWith("=") && !own.contains(element.calledProcess()))
            .forEach(element -> all.stream().filter(other -> !other.name().equals(application))
                .flatMap(other -> other.entries().stream().filter(candidate -> candidate.versions().stream()
                    .anyMatch(held -> held.process().id().equals(element.calledProcess())))
                    .map(candidate -> new ProcessFacts.CalledProcess(element.calledProcess(), other.name(),
                        candidate.key())))
                .findFirst().ifPresent(found -> called.putIfAbsent(found.process(), found)))));
        return new ArrayList<>(called.values());
    }

    /**
     * Processes bound again across a workspace.
     *
     * @param facts    the processes with the new bindings
     * @param findings the findings of the binding
     */
    public record Rebound(ProcessFacts facts, List<Finding> findings) {

        /**
         * Copies the findings.
         *
         * @param facts    processes
         * @param findings findings; {@code null} becomes empty
         */
        public Rebound {
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }
}
