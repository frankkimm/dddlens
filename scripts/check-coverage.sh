#!/usr/bin/env bash
# Checks the line coverage of every published module against a minimum, using the coverage report that
# dddlens-acceptance-tests aggregates from the unit and acceptance tests of all modules.
#
# JaCoCo has no check goal for aggregated reports; many adapter classes are exercised end to end by the acceptance
# tests only. Run after the build:
#   mvn verify && scripts/check-coverage.sh [minimum percent, default 80]
#
# The published modules are the dddlens dependencies of dddlens-acceptance-tests outside the scope test. The check
# fails if the report is missing or empty and if one of these modules is missing from it, so that a build without
# coverage (e.g. -Pfast) never passes as "ok".
# COVERAGE_REPORT and COVERAGE_POM override the paths, for scripts/test-check-coverage.sh.
set -euo pipefail

minimum="${1:-80}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
report="${COVERAGE_REPORT:-${root}/dddlens-acceptance-tests/target/site/jacoco-aggregate/jacoco.csv}"
pom="${COVERAGE_POM:-${root}/dddlens-acceptance-tests/pom.xml}"

if [[ ! -s "${report}" ]] || [[ "$(wc -l < "${report}")" -lt 2 ]]; then
    echo "No or empty aggregated coverage report at ${report}. Run 'mvn verify' without -Pfast first." >&2
    exit 1
fi

# Published modules: <dependency> blocks of dddlens modules without <scope>test</scope>
expected="$(awk '
    /<dependency>/ { artifact = ""; scope = "" }
    /<artifactId>dddlens-[^<]*<\/artifactId>/ {
        artifact = $0; sub(/.*<artifactId>/, "", artifact); sub(/<\/artifactId>.*/, "", artifact)
    }
    /<scope>/ { scope = $0; sub(/.*<scope>/, "", scope); sub(/<\/scope>.*/, "", scope) }
    /<\/dependency>/ { if (artifact != "" && scope != "test") print artifact }
' "${pom}" | sort -u)"

if [[ -z "${expected}" ]]; then
    echo "No published modules found in ${pom}." >&2
    exit 1
fi

# Columns: GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,LINE_MISSED,
# LINE_COVERED,...; the group is "<aggregating module>/<module>".
awk -F, -v minimum="${minimum}" -v expected="${expected}" '
    BEGIN { n = split(expected, list, "\n"); for (i = 1; i <= n; i++) wanted[list[i]] = 1 }
    NR > 1 {
        module = $1; sub(/^.*\//, "", module)
        missed[module] += $8; covered[module] += $9; seen[module] = 1
    }
    END {
        failed = 0
        for (module in wanted) {
            if (!(module in seen)) {
                printf "%-32s   missing from the report  MISSING\n", module
                failed = 1
            }
        }
        for (module in missed) {
            total = missed[module] + covered[module]
            percent = total == 0 ? 100 : 100 * covered[module] / total
            status = percent + 0.0001 >= minimum ? "ok" : "BELOW MINIMUM"
            if (status != "ok") failed = 1
            printf "%-32s %5.1f %% line coverage  %s\n", module, percent, status
        }
        exit failed
    }' "${report}" | sort
status=${PIPESTATUS[0]}
if [[ ${status} -ne 0 ]]; then
    echo "At least one module is missing or below ${minimum} % line coverage." >&2
fi
exit "${status}"
