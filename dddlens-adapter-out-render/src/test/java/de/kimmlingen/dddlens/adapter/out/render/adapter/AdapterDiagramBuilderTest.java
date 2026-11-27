package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.EdgeKind;
import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.Node;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AdapterDiagramBuilder with the nomnoml writer")
class AdapterDiagramBuilderTest {

    private final AdapterDiagramBuilder builder = new AdapterDiagramBuilder();

    private final NomnomlWriter writer = new NomnomlWriter();

    @Test
    @DisplayName("writes boxes with fields, labelled edges and qualifies equally named classes")
    void shouldWriteBoxesEdgesAndQualifyDuplicateNames() {
        final AdapterGraph graph = new AdapterGraph();
        graph.add(new Node("x.command.CustomerController", "CustomerController", "CT", "Controller", List.of()));
        graph.add(new Node("x.query.CustomerController", "CustomerController", "CT", "Controller", List.of()));
        graph.add(new Node("x.model.CustomerRequest", "CustomerRequest", "AM", "ApiModel",
            List.of("names: String(]")));
        graph.add(new Node("table:customer_item", "customer_item", "TB", "CollectionTable", List.of()));
        graph.connect("x.command.CustomerController", "x.model.CustomerRequest", EdgeKind.ASSOCIATION, "Request");
        graph.connect("x.model.CustomerRequest", "table:customer_item", EdgeKind.COMPOSITION, "items");
        graph.connect("x.query.CustomerController", "x.model.CustomerRequest", EdgeKind.DEPENDENCY, "mapped by M");
        graph.connect("x.query.CustomerController", "x.model.CustomerRequest", EdgeKind.IMPLEMENTS, null);

        final String nomnoml = write(graph, true, true);

        assertThat(nomnoml).contains("""
            [<CT> command.CustomerController <<Controller>> ]
            [<CT> query.CustomerController <<Controller>> ]
            [<AM> CustomerRequest <<ApiModel>> |
            names: String()
            ]
            [<TB> customer_item <<CollectionTable>> ]
            """);
        assertThat(nomnoml)
            .contains("[<CT>command.CustomerController <<Controller>>]  -[<label> Request] -> "
                + "[<AM>CustomerRequest <<ApiModel>>]")
            .contains("[<AM>CustomerRequest <<ApiModel>>]  +-[<label> items] - "
                + "[<TB>customer_item <<CollectionTable>>]")
            .contains("[<CT>query.CustomerController <<Controller>>]  --[<label> mapped by M] --> "
                + "[<AM>CustomerRequest <<ApiModel>>]")
            .contains("[<AM>CustomerRequest <<ApiModel>>]  <:-- [<CT>query.CustomerController <<Controller>>]")
            .contains("#direction: down")
            .doesNotContain("#.PP:");
    }

    @Test
    @DisplayName("writes fields and methods as separate compartments and styles hexagonal roles only when used")
    void shouldWriteFieldsAndMethodsAsSeparateCompartments() {
        final AdapterGraph graph = new AdapterGraph();
        graph.add(new Node("x.CustomerController", "CustomerController", "CT", "Controller", List.of(),
            List.of("+ Response loadCustomer(String)")));
        graph.add(new Node("x.CustomerQuery", "CustomerQuery", "DC", "Query", List.of("customerId: String")));
        graph.add(new Node("x.CustomerPort", "CustomerPort", "SP", "SecondaryPort", List.of()));

        final String nomnoml = write(graph, true, true);

        assertThat(nomnoml).contains("""
            [<CT> CustomerController <<Controller>> |
            |
            + Response loadCustomer(String)
            ]
            [<DC> CustomerQuery <<Query>> |
            customerId: String
            ]
            """).contains("#.SP:fill=#FFE6CC bold").doesNotContain("#.PP:", "#.APM:");
    }

    @Test
    @DisplayName("styles application models only when the diagram contains one")
    void shouldStyleApplicationModelsWhenUsed() {
        final AdapterGraph graph = new AdapterGraph();
        graph.add(new Node("x.ImportResult", "ImportResult", "APM", "ApplicationModel", List.of("count: int")));

        assertThat(write(graph, true, true)).contains("#.APM:fill=#E1D5E7 bold")
            .contains("[<APM> ImportResult <<ApplicationModel>> |\ncount: int\n]");
    }

    @Test
    @DisplayName("leaves out fields and methods when they are switched off, but keeps the edges")
    void shouldLeaveOutSwitchedOffMembers() {
        final AdapterGraph graph = new AdapterGraph();
        graph.add(new Node("x.OrderAdapter", "OrderAdapter", "AD", "Adapter", List.of("repository: Repo"),
            List.of("+ save(Order)")));
        graph.add(new Node("x.Repo", "Repo", "JR", "JpaRepository", List.of()));
        graph.connect("x.OrderAdapter", "x.Repo", EdgeKind.ASSOCIATION, null);

        assertThat(write(graph, false, true)).contains("[<AD> OrderAdapter <<Adapter>> |\n|\n+ save(Order)\n]");
        assertThat(write(graph, true, false)).contains("[<AD> OrderAdapter <<Adapter>> |\nrepository: Repo\n]");
        assertThat(write(graph, false, false)).contains("[<AD> OrderAdapter <<Adapter>> ]")
            .contains("[<AD>OrderAdapter <<Adapter>>]  -> [<JR>Repo <<JpaRepository>>]");
    }

    private String write(final AdapterGraph graph, final boolean fields, final boolean methods) {
        return writer.write(builder.build(graph, fields, methods));
    }
}
