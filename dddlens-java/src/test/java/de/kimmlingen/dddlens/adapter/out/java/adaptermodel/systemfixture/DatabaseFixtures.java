package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.springframework.data.repository.CrudRepository;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Types that show the access to a database.
 */
public final class DatabaseFixtures {

    private DatabaseFixtures() {
    }

    /** Persistence type. */
    @Entity
    public static class OrderRow {

        @Id
        private Long id;
    }

    /** Repository of Spring Data. */
    public interface OrderRows extends CrudRepository<OrderRow, Long> {
    }

    /** Mapper of MyBatis by annotation. */
    @Mapper
    public interface AnnotatedMapper {
    }

    /** Mapper of MyBatis with a statement. */
    public interface StatementMapper {

        /**
         * Reads.
         *
         * @return rows
         */
        @Select("select * from orders")
        List<String> all();
    }

    /** Mapper of MyBatis declared in an XML file. */
    public interface XmlMapper {
    }

    /** Repository written with the JDBC support of Spring. */
    public static class JdbcOrders {

        private final NamedParameterJdbcTemplate template;

        /**
         * Creates the repository.
         *
         * @param template the template
         */
        public JdbcOrders(final NamedParameterJdbcTemplate template) {
            this.template = template;
        }
    }
}
