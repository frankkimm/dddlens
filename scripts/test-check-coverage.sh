#!/usr/bin/env bash
# Tests scripts/check-coverage.sh with small reports: a complete one passes, an empty one, a missing one and one
# without a published module fail.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "${work}"' EXIT

cat > "${work}/pom.xml" <<'EOF'
<project>
    <dependencies>
        <dependency>
            <artifactId>dddlens-domain</artifactId>
        </dependency>
        <dependency>
            <artifactId>dddlens-application</artifactId>
        </dependency>
        <dependency>
            <artifactId>dddlens-test-support</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
EOF

header="GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,LINE_MISSED,LINE_COVERED"
printf '%s\n%s\n%s\n' "${header}" "a/dddlens-domain,p,A,0,10,0,0,1,9" "a/dddlens-application,p,B,0,10,0,0,2,8" \
    > "${work}/complete.csv"
printf '%s\n%s\n' "${header}" "a/dddlens-domain,p,A,0,10,0,0,1,9" > "${work}/without-module.csv"
printf '%s\n' "${header}" > "${work}/header-only.csv"
: > "${work}/empty.csv"

failures=0
expect() {
    local expected="$1" report="$2" actual=0
    COVERAGE_POM="${work}/pom.xml" COVERAGE_REPORT="${report}" "${root}/scripts/check-coverage.sh" 80 \
        > "${work}/out.txt" 2>&1 || actual=$?
    if { [[ "${expected}" == pass ]] && [[ ${actual} -ne 0 ]]; } \
        || { [[ "${expected}" == fail ]] && [[ ${actual} -eq 0 ]]; }; then
        echo "FAILED: expected ${expected} for $(basename "${report}")"
        cat "${work}/out.txt"
        failures=$((failures + 1))
    else
        echo "ok: ${expected} for $(basename "${report}")"
    fi
}

expect pass "${work}/complete.csv"
expect fail "${work}/without-module.csv"
expect fail "${work}/header-only.csv"
expect fail "${work}/empty.csv"
expect fail "${work}/missing.csv"

exit "${failures}"
