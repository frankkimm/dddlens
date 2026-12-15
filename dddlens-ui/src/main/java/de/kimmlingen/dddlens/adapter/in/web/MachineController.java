package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Action;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Command;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The interface of the settings „This computer“ that need no workspace: the central folder of dddlens with its
 * caches and start scripts, and the local Maven repository.
 */
final class MachineController {

    private final ManageMachineUseCase machine;

    /**
     * Creates the controller.
     *
     * @param machine the use case; {@code null} if the server does not offer it
     */
    MachineController(final ManageMachineUseCase machine) {
        this.machine = machine;
    }

    /**
     * Registers the routes.
     *
     * @param routes the routes of the server
     */
    void register(final RoutesConfig routes) {
        routes.get("/api/query/machine", ctx -> answer(ctx, new Command(Action.SHOW)));
        routes.post("/api/command/machine", ctx -> {
            final MachineRequest request = ctx.bodyAsClass(MachineRequest.class);
            answer(ctx, new Command(Action.CHANGE, request == null ? null : request.mavenRepository(),
                request == null ? null : request.home()));
        });
        routes.post("/api/command/machine/cache/clear", ctx -> answer(ctx, new Command(Action.CLEAR_CACHE)));
        routes.post("/api/command/machine/scripts", ctx -> answer(ctx, new Command(Action.INSTALL_SCRIPTS)));
    }

    private void answer(final Context ctx, final Command command) {
        if (machine == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The settings of this computer are not offered");
        }
        ctx.json(body(machine.execute(command)));
    }

    /**
     * The answer as the interface describes it ({@code MachineView}).
     *
     * @param result the result of the use case
     * @return the body
     */
    static Map<String, Object> body(final ManageMachineUseCase.Result result) {
        final MachineFolder folder = result.folder();
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("home", folder.home().toString());
        body.put("homeOrigin", folder.origin());
        body.put("homeSetting", result.settings().home());
        body.put("cache", folder.cache().toString());
        body.put("cacheBytes", folder.cacheBytes());
        body.put("mavenRepository", result.settings().mavenRepository());
        body.put("mavenRepositoryUsed", folder.mavenRepository().toString());
        body.put("bin", folder.scripts().folder().toString());
        body.put("binOnPath", folder.scripts().onPath());
        body.put("pathHint", folder.scripts().pathHint());
        final List<String> written = folder.scripts().written().stream().map(Path::toString).toList();
        body.put("scriptsWritten", written);
        body.put("scriptsRemoved", folder.scripts().removed().stream().map(Path::toString).toList());
        return body;
    }

    /**
     * New values for the settings of this computer.
     *
     * @param mavenRepository local Maven repository; empty for the one of Maven, {@code null} to leave it
     * @param home            central folder from the next start on; empty for the default, {@code null} to leave it
     */
    record MachineRequest(String mavenRepository, String home) {
    }
}
