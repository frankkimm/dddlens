package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DomainDiagramBuilder with the nomnoml writer")
class DomainDiagramBuilderTest {

    private static final TypeRef COMMAND = TypeRef.of("com.example.application.ShipCommand");
    private static final TypeRef USE_CASE = TypeRef.of("com.example.application.ShipUseCase");
    private static final TypeRef HANDLER = TypeRef.of("com.example.application.ShipHandler");
    private static final TypeRef CHECK = TypeRef.of("com.example.application.CheckService");
    private static final TypeRef QUICK_CHECK = TypeRef.of("com.example.application.QuickCheck");
    private static final TypeRef FULL_CHECK = TypeRef.of("com.example.application.FullCheck");
    private static final TypeRef SOURCE = TypeRef.of("com.example.application.SourcePort");
    private static final TypeRef RESULT = TypeRef.of("com.example.application.ShipResult");
    private static final TypeRef REPORT = TypeRef.of("com.example.application.ShipReport");
    private static final TypeRef OVERVIEW = TypeRef.of("com.example.application.Overview");
    private static final TypeRef ROW = TypeRef.of("com.example.application.Row");
    private static final TypeRef KIND = TypeRef.of("com.example.application.Kind");
    private static final TypeRef BATCH = TypeRef.of("com.example.domain.Batch");
    private static final TypeRef LINE = TypeRef.of("com.example.domain.Line");
    private static final TypeRef STATUS = TypeRef.of("com.example.domain.Status");
    private static final TypeRef SUMMARY = TypeRef.of("com.example.domain.Summary");
    private static final TypeRef LEFT = TypeRef.of("com.example.domain.Left");
    private static final TypeRef RIGHT = TypeRef.of("com.example.domain.Right");
    private static final TypeRef CHANNEL = TypeRef.of("com.example.domain.Channel");
    private static final TypeRef STRING = TypeRef.of("java.lang.String");
    private static final TypeRef VOID = TypeRef.of("void");

    private final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();

    private final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();

    @Test
    @DisplayName("frames the domain types around their roots with the enums they reach")
    void shouldFrameDomainRoots() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml)
            .contains("[<AF> Batch <<Model>>|\n// !!! com.example.domain.Batch !!!")
            .contains("[<VO>Batch <<ValueObject>>]  +-[<label> first] - [<VO>Line <<ValueObject>>]")
            .contains("[<VO>Line <<ValueObject>>]  +-[<label> status] - [<V>Status <<Enum>>]")
            .contains("[<V> Status <<Enum>> |\nOPEN\nSHIPPED\n]")
            .as("a shared type stands in the first frame by name, the other frame refers to it with the member")
            .contains("[<AF> Summary <<Model>>|")
            .contains("[<AF> Summary <<Model>>]  --[<label> last Line] --> [<AF> Batch <<Model>>]");
        assertThat(nomnoml.split("// !!! com.example.domain.Line !!!")).hasSize(2);
    }

    @Test
    @DisplayName("leaves out fields and methods when they are switched off, but keeps the relations")
    void shouldLeaveOutMembersWhenSwitchedOff() {
        final String all = render(model(), false);
        final String withoutFields = render(model(), false, false, true);
        final String withoutMembers = render(model(), false, false, false);

        assertThat(all).contains("[<V> Status <<Enum>> |\nOPEN\nSHIPPED\n]").containsPattern("\n\\+ \\S");
        assertThat(withoutFields).contains("[<V> Status <<Enum>> ]").containsPattern("\n\\+ \\S")
            .contains("[<VO>Line <<ValueObject>>]  +-[<label> status] - [<V>Status <<Enum>>]");
        assertThat(withoutMembers).doesNotContainPattern("\n\\+ \\S")
            .contains("[<VO>Batch <<ValueObject>>]  +-[<label> first] - [<VO>Line <<ValueObject>>]");
    }

    @Test
    @DisplayName("frames an enum with a role of its own that no type uses")
    void shouldFrameUnusedEnumWithRole() {
        assertThat(render(model(), false))
            .contains("[<AF> Channel <<Model>>|\n// !!! com.example.domain.Channel !!!\n[<V> Channel <<Enum>> |\n"
                + "MAIL\nPOST\n]\n]");
    }

    @Test
    @DisplayName("gives application models frames of their own that refer to the domain frames")
    void shouldFrameApplicationModelsApart() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml)
            .contains("#.APM:fill=#E1D5E7 bold")
            .contains("[<AF> ShipResult <<Model>>|\n// !!! com.example.application.ShipResult !!!\n"
                + "[<APM> ShipResult <<ApplicationModel>> |")
            .contains("[<APM>ShipResult <<ApplicationModel>>]  +-[<label> report] - "
                + "[<APM>ShipReport <<ApplicationModel>>]")
            .contains("[<AF> ShipResult <<Model>>]  --[<label> lines Line] --> [<AF> Batch <<Model>>]")
            .doesNotContain("[<AF> ShipReport <<Model>>|");
        final String resultFrame = nomnoml.substring(nomnoml.indexOf("[<AF> ShipResult <<Model>>|"));
        assertThat(resultFrame.substring(0, resultFrame.indexOf("\n]\n")))
            .as("application models never hold domain types")
            .doesNotContain("<<ValueObject>>", "<<Enum>>");
    }

    @Test
    @DisplayName("places read models and the enums only they use outside the frames")
    void shouldPlaceReadModelsOutside() {
        final String nomnoml = render(model(), false);
        final String beforeFrames = nomnoml.substring(0, nomnoml.indexOf("[<AF>"));

        assertThat(beforeFrames)
            .contains("[<RM> Overview <<ReadModel>> |", "[<RM> Row <<ReadModel>> |", "[<V> Kind <<Enum>> |");
        assertThat(nomnoml)
            .contains("[<RM>Overview <<ReadModel>>]  +-[<label> rows 0..*] - [<RM>Row <<ReadModel>>]")
            .contains("[<RM>Row <<ReadModel>>]  +-[<label> kind] - [<V>Kind <<Enum>>]")
            .contains("[<RM>Overview <<ReadModel>>]  --[<label> result] --> [<AF> ShipResult <<Model>>]")
            .contains("[<RM>Row <<ReadModel>>]  --[<label> status Status] --> [<AF> Batch <<Model>>]")
            .doesNotContain("[<AF> Overview <<Model>>", "[<AF> Row <<Model>>")
            .as("services lead directly to read models")
            .contains("[<SP>SourcePort <<SecondaryPort>>]  --[<label> <<provides>> SourcePort.overview] --> "
                + "[<RM>Overview <<ReadModel>>]");
    }

    @Test
    @DisplayName("gives types only reachable in a cycle a frame of their own")
    void shouldFrameCycles() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml).contains("[<AF> Left <<Model>>|")
            .contains("[<VO>Left <<ValueObject>>]  +-[<label> right] - [<VO>Right <<ValueObject>>]")
            .contains("[<VO>Right <<ValueObject>>]  +-[<label> left] - [<VO>Left <<ValueObject>>]")
            .doesNotContain("[<AF> Right <<Model>>|");
    }

    @Test
    @DisplayName("merges an interface with its only implementation into one box named after the interface")
    void shouldMergeInterfaceWithOnlyImplementation() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml)
            .contains("[<AS> ShipUseCase <<ApplicationService>> |\n+ ShipResult execute(ShipCommand)\n]")
            .doesNotContain("[<AS> ShipHandler", "ShipHandler <<ApplicationService>>]")
            .contains("[<DC>ShipCommand <<DomainCommand>>]  --[<label> <<is processed by>> ShipHandler.execute] "
                + "--> [<AS>ShipUseCase <<ApplicationService>>]")
            .contains("[<AS>ShipUseCase <<ApplicationService>>]  --[<label> <<provides>> ShipHandler.execute] "
                + "--> [<AF> ShipResult <<Model>>]")
            .as("dependencies of the implementation belong to the merged box")
            .contains("[<AS>ShipUseCase <<ApplicationService>>]  -> [<SP>SourcePort <<SecondaryPort>>]")
            .contains("[<AS>ShipUseCase <<ApplicationService>>]  -> [<DS>CheckService <<DomainService>>]");
    }

    @Test
    @DisplayName("keeps an interface with several implementations apart and draws the implementations")
    void shouldKeepInterfaceWithSeveralImplementations() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml)
            .contains("[<DS> CheckService <<DomainService>> |", "[<DS> QuickCheck <<DomainService>>",
                "[<DS> FullCheck <<DomainService>>")
            .contains("[<DS>QuickCheck <<DomainService>>]  --:> [<DS>CheckService <<DomainService>>]")
            .contains("[<DS>FullCheck <<DomainService>>]  --:> [<DS>CheckService <<DomainService>>]")
            .as("the edges of the interface method are not repeated by the implementations")
            .contains("[<DS>CheckService <<DomainService>>]  --[<label> <<uses>> Line] --> "
                + "[<AF> Batch <<Model>>]")
            .doesNotContain("[<DS>QuickCheck <<DomainService>>]  --[<label> <<uses>>");
    }

    @Test
    @DisplayName("lets ports provide the model members found in their declared return types")
    void shouldLinkPortsToTheModel() {
        final String nomnoml = render(model(), false);

        assertThat(nomnoml)
            .contains("[<SP> SourcePort <<SecondaryPort>> |\n+ Optional<Line> load(String)\n+ Overview overview()\n]")
            .contains("[<SP>SourcePort <<SecondaryPort>>]  --[<label> <<provides>> SourcePort.load Line] --> "
                + "[<AF> Batch <<Model>>]")
            .doesNotContain("SecondaryAdapter", "PrimaryAdapter");
    }

    @Test
    @DisplayName("places the frames on the left with AGGREGATES_LEFT")
    void shouldPlaceFramesLeft() {
        final String nomnoml = render(model(), true);

        assertThat(nomnoml).contains("#direction: right").doesNotContain("#direction:down")
            .contains("[<AF> ShipResult <<Model>>]  <--  [<label> <<provides>> ShipHandler.execute]  --  "
                + "[<AS>ShipUseCase <<ApplicationService>>]")
            .contains("[<VO>Batch <<ValueObject>>]  +-[<label> first] - [<VO>Line <<ValueObject>>]");
    }

    @Test
    @DisplayName("writes type names without packages and arrays without brackets, also in JVM notation")
    void shouldSimplifyTypeNames() {
        assertThat(DomainDiagramBuilder.simplify("java.util.Map<java.lang.String, [B>"))
            .isEqualTo("Map<String, byte...>");
        assertThat(DomainDiagramBuilder.simplify("java.util.List<[Lcom.example.Order$Line;>"))
            .isEqualTo("List<Order.Line...>");
        assertThat(DomainDiagramBuilder.simplify("com.example.Order[]")).isEqualTo("Order...");
        assertThat(DomainDiagramBuilder.simplify("java.util.Optional<com.example.Order>"))
            .isEqualTo("Optional<Order>");
    }

    private ArchitectureModel model() {
        add(COMMAND, TypeKind.RECORD, List.of(field("number", STRING)), List.of(), Role.DOMAIN_COMMAND, null);
        add(USE_CASE, TypeKind.INTERFACE, List.of(),
            List.of(new MethodInfo("execute", List.of(COMMAND), RESULT, List.of())), Role.APPLICATION_SERVICE,
            Role.PRIMARY_PORT);
        add(HANDLER, TypeKind.CLASS, List.of(field("source", SOURCE), field("check", CHECK)),
            List.of(new MethodInfo("execute", List.of(COMMAND), RESULT, List.of())), Role.APPLICATION_SERVICE,
            null, USE_CASE);
        final MethodInfo verify = new MethodInfo("verify", List.of(LINE), VOID, List.of());
        add(CHECK, TypeKind.INTERFACE, List.of(), List.of(verify), Role.DOMAIN_SERVICE, null);
        add(QUICK_CHECK, TypeKind.CLASS, List.of(), List.of(verify), Role.DOMAIN_SERVICE, null, CHECK);
        add(FULL_CHECK, TypeKind.CLASS, List.of(), List.of(verify), Role.DOMAIN_SERVICE, null, CHECK);
        add(SOURCE, TypeKind.INTERFACE, List.of(), List.of(
            new MethodInfo("load", List.of(STRING), TypeRef.of("java.util.Optional"), List.of(),
                "java.util.Optional<com.example.domain.Line>"),
            new MethodInfo("overview", List.of(), OVERVIEW, List.of())), null, Role.SECONDARY_PORT);
        add(RESULT, TypeKind.RECORD, List.of(many("lines", LINE), field("report", REPORT)), List.of(),
            Role.APPLICATION_MODEL, null);
        add(REPORT, TypeKind.RECORD, List.of(field("text", STRING)), List.of(), Role.APPLICATION_MODEL, null);
        add(OVERVIEW, TypeKind.RECORD, List.of(field("result", RESULT), many("rows", ROW)), List.of(),
            Role.READ_MODEL, null);
        add(ROW, TypeKind.RECORD, List.of(field("kind", KIND), field("status", STATUS)), List.of(),
            Role.READ_MODEL, null);
        types.put(KIND, new TypeInfo(KIND, TypeKind.ENUM, null, null, null, null, null, null, List.of("A", "B")));
        add(BATCH, TypeKind.RECORD, List.of(field("first", LINE)), List.of(), Role.VALUE_OBJECT, null);
        add(LINE, TypeKind.RECORD, List.of(field("status", STATUS)), List.of(), Role.VALUE_OBJECT, null);
        types.put(STATUS, new TypeInfo(STATUS, TypeKind.ENUM, null, null, null, null, null, null,
            List.of("OPEN", "SHIPPED")));
        types.put(CHANNEL, new TypeInfo(CHANNEL, TypeKind.ENUM, null, null, null, null, null, null,
            List.of("MAIL", "POST")));
        roles.put(CHANNEL, new ResolvedRoles(resolved(CHANNEL, Role.VALUE_OBJECT), null));
        add(SUMMARY, TypeKind.RECORD, List.of(field("last", LINE)), List.of(), Role.VALUE_OBJECT, null);
        add(LEFT, TypeKind.RECORD, List.of(field("right", RIGHT)), List.of(), Role.VALUE_OBJECT, null);
        add(RIGHT, TypeKind.RECORD, List.of(field("left", LEFT)), List.of(), Role.VALUE_OBJECT, null);
        return new ArchitectureModel(types, roles, null, null, null);
    }

    private void add(final TypeRef type, final TypeKind kind, final List<FieldInfo> fields,
            final List<MethodInfo> methods, final Role ddd, final Role hexagonal, final TypeRef... supertypes) {
        types.put(type, new TypeInfo(type, kind, new TreeSet<>(List.of(supertypes)), null, fields, methods, null,
            null));
        roles.put(type, new ResolvedRoles(resolved(type, ddd), resolved(type, hexagonal)));
    }

    private static FieldInfo field(final String name, final TypeRef type) {
        return new FieldInfo(name, type, Cardinality.ONE);
    }

    private static FieldInfo many(final String name, final TypeRef type) {
        return new FieldInfo(name, type, Cardinality.MANY, "java.util.List<" + type.qualifiedName() + ">");
    }

    private static ResolvedRole resolved(final TypeRef type, final Role role) {
        return role == null ? null
            : new ResolvedRole(new RoleAssignment(type, role, RoleDetails.none(),
                RoleSource.of(RoleSourceKind.YAML_RULE, "test")), List.of());
    }

    private static String render(final ArchitectureModel model, final boolean aggregatesLeft) {
        return render(model, aggregatesLeft, true, true);
    }

    private static String render(final ArchitectureModel model, final boolean aggregatesLeft, final boolean fields,
            final boolean methods) {
        return new NomnomlWriter().write(new DomainDiagramBuilder().picture(model,
            new DomainDiagramBuilder.Options(aggregatesLeft, fields, methods, "")));
    }
}
