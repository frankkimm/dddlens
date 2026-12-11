package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.ArrayList;
import java.util.List;

/**
 * Outcome of a correction: why it is not allowed, or the change of the file as excerpt with the lines around it.
 *
 * @param file        path of the configuration file
 * @param fingerprint fingerprint of the file the change is based on, or of the file after saving
 * @param rejection   reason why the correction is not allowed, e.g. {@code CODE_ROLE}; {@code null} if allowed
 * @param field       the input the rejection is about; {@code null} if none
 * @param excerpt     the changed lines with up to three lines before and after; empty if rejected
 * @param saved       {@code true} if the file was written
 */
public record CorrectionResult(String file, String fingerprint, String rejection, String field,
        List<ExcerptLine> excerpt, boolean saved) {

    /** Lines of context shown before and after a change. */
    private static final int CONTEXT = 3;

    /**
     * Copies the excerpt.
     *
     * @param file        any
     * @param fingerprint any
     * @param rejection   any
     * @param field       any
     * @param excerpt     {@code null} becomes empty
     * @param saved       any
     */
    public CorrectionResult {
        excerpt = excerpt == null ? List.of() : List.copyOf(excerpt);
    }

    /**
     * A line of the excerpt.
     *
     * @param number number of the line in the file before ({@code REMOVED}) or after the change; counted from 1
     * @param text   the line without line break
     * @param kind   {@code CONTEXT}, {@code ADDED}, {@code REMOVED} or {@code GAP} for unchanged lines left out
     *               between two changes
     */
    public record ExcerptLine(int number, String text, String kind) {
    }

    /**
     * Compares the text before and after a change line by line: every changed place with up to three unchanged
     * lines before and after it; unchanged lines between two places are left out.
     *
     * @param before the text before
     * @param after  the text after
     * @return the excerpt; empty if nothing changed
     */
    public static List<ExcerptLine> excerpt(final String before, final String after) {
        final List<String> old = before.lines().toList();
        final List<String> now = after.lines().toList();
        final List<ExcerptLine> all = diff(old, now);
        final boolean[] shown = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            if (!"CONTEXT".equals(all.get(i).kind())) {
                for (int j = Math.max(0, i - CONTEXT); j <= Math.min(all.size() - 1, i + CONTEXT); j++) {
                    shown[j] = true;
                }
            }
        }
        final List<ExcerptLine> lines = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (shown[i]) {
                if (!lines.isEmpty() && !shown[i - 1]) {
                    lines.add(new ExcerptLine(all.get(i).number(), "…", "GAP"));
                }
                lines.add(all.get(i));
            }
        }
        return lines;
    }

    /**
     * All lines of both texts in order, marked as unchanged, removed or added, from their longest common sequence.
     */
    private static List<ExcerptLine> diff(final List<String> old, final List<String> now) {
        final int[][] common = new int[old.size() + 1][now.size() + 1];
        for (int i = old.size() - 1; i >= 0; i--) {
            for (int j = now.size() - 1; j >= 0; j--) {
                common[i][j] = old.get(i).equals(now.get(j)) ? common[i + 1][j + 1] + 1
                    : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        final List<ExcerptLine> lines = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < old.size() || j < now.size()) {
            if (i < old.size() && j < now.size() && old.get(i).equals(now.get(j))) {
                lines.add(new ExcerptLine(j + 1, now.get(j), "CONTEXT"));
                i++;
                j++;
            } else if (i < old.size() && (j == now.size() || common[i + 1][j] >= common[i][j + 1])) {
                lines.add(new ExcerptLine(i + 1, old.get(i), "REMOVED"));
                i++;
            } else {
                lines.add(new ExcerptLine(j + 1, now.get(j), "ADDED"));
                j++;
            }
        }
        return lines;
    }
}
