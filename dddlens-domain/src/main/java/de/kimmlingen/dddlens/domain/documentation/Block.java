package de.kimmlingen.dddlens.domain.documentation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A block of a section.
 */
public sealed interface Block permits Block.Paragraph, Block.Table, Block.DiagramRef, Block.BulletList,
    Block.Notice, Block.Steps, Block.Group {

    /**
     * Numbered steps under a heading, e.g. a path from the use cases that start it to a channel. A step is a run of
     * cells read as one line, each with its own link.
     *
     * @param title its heading
     * @param steps the steps in order, each with at least one cell
     */
    record Steps(Text title, List<List<Cell>> steps) implements Block {

        /**
         * Validates the components and copies the steps.
         *
         * @param title heading; required
         * @param steps steps; at least one, none empty
         */
        public Steps {
            Objects.requireNonNull(title, "title");
            steps = steps.stream().map(List::copyOf).toList();
            if (steps.isEmpty() || steps.stream().anyMatch(List::isEmpty)) {
                throw new IllegalArgumentException("Steps have cells");
            }
        }
    }

    /**
     * A paragraph.
     *
     * @param text its text
     */
    record Paragraph(Text text) implements Block {

        /**
         * Validates the text.
         *
         * @param text text; required
         */
        public Paragraph {
            Objects.requireNonNull(text, "text");
        }
    }

    /**
     * A table with a header row.
     *
     * @param columns the headings of the columns
     * @param rows    the rows, each with one cell per column
     */
    record Table(List<Text> columns, List<List<Cell>> rows) implements Block {

        /**
         * Validates that the table has rows and that every row has a cell per column, and copies the lists.
         *
         * @param columns headings; at least one
         * @param rows    rows; at least one
         */
        public Table {
            columns = List.copyOf(columns);
            rows = rows.stream().map(List::copyOf).toList();
            if (columns.isEmpty() || rows.isEmpty()) {
                throw new IllegalArgumentException("A table has columns and rows");
            }
            for (final List<Cell> row : rows) {
                if (row.size() != columns.size()) {
                    throw new IllegalArgumentException("A row has " + row.size() + " cells for "
                        + columns.size() + " columns");
                }
            }
        }

        /**
         * Creates a table, or nothing when it has no rows: an empty table is not shown.
         *
         * @param columns headings
         * @param rows    rows
         * @return the table, empty without rows
         */
        public static Optional<Block> of(final List<Text> columns, final List<List<Cell>> rows) {
            return rows.isEmpty() ? Optional.empty() : Optional.of(new Table(columns, rows));
        }
    }

    /**
     * A diagram of the run, embedded or linked by the format.
     *
     * @param diagramId identifier of the diagram, e.g. {@code domain/aggregate-Order}
     * @param caption   its caption
     */
    record DiagramRef(String diagramId, Text caption) implements Block {

        /**
         * Validates the components.
         *
         * @param diagramId identifier; required
         * @param caption   caption; required
         */
        public DiagramRef {
            Objects.requireNonNull(diagramId, "diagramId");
            Objects.requireNonNull(caption, "caption");
        }
    }

    /**
     * A list.
     *
     * @param items its entries
     */
    record BulletList(List<Cell> items) implements Block {

        /**
         * Validates that the list has entries and copies them.
         *
         * @param items entries; at least one
         */
        public BulletList {
            items = List.copyOf(items);
            if (items.isEmpty()) {
                throw new IllegalArgumentException("A list has entries");
            }
        }
    }

    /**
     * A notice, e.g. that something could not be determined.
     *
     * @param text its text
     */
    record Notice(Text text) implements Block {

        /**
         * Validates the text.
         *
         * @param text text; required
         */
        public Notice {
            Objects.requireNonNull(text, "text");
        }
    }

    /**
     * Blocks under a title that belong together, e.g. the environments of one cluster. Formats that can fold show the
     * group as one that the reader opens and closes; the others show the title above the blocks.
     *
     * @param title  its title
     * @param blocks the blocks in order, none of them a group
     */
    record Group(Text title, List<Block> blocks) implements Block {

        /**
         * Validates the components and copies the blocks.
         *
         * @param title  title; required
         * @param blocks blocks; at least one, no group
         */
        public Group {
            Objects.requireNonNull(title, "title");
            blocks = List.copyOf(blocks);
            if (blocks.isEmpty() || blocks.stream().anyMatch(Group.class::isInstance)) {
                throw new IllegalArgumentException("A group has blocks and no groups");
            }
        }
    }
}
