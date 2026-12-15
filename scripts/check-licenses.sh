#!/usr/bin/env bash
# Checks the licenses of the libraries the published modules bundle or depend on against allowed-licenses.txt.
#
# Usage: scripts/check-licenses.sh
#
# Builds the third-party lists of the modules in scripts/release-modules.txt (license-maven-plugin, without test,
# provided and system scope and without dddlens itself) and fails if a library has none of the allowed licenses.
# Different spellings of a license are merged by scripts/license-merges.txt. Run after mvn install. The offline archive
# and the container image hold only these modules and their libraries, so the check covers them as well.
set -euo pipefail

root="$(git rev-parse --show-toplevel)"
cd "$root"

modules="$(grep -vE '^\s*(#|$)' scripts/release-modules.txt | tr -d '\r' | paste -sd, -)"
mvn -B -ntp -q org.codehaus.mojo:license-maven-plugin:2.2.0:add-third-party -pl "$modules" \
  -Dlicense.excludedScopes=test,provided,system -Dlicense.excludedGroups='^de\.kimmlingen\.dddlens' \
  -Dlicense.outputDirectory=target/license -Dlicense.thirdPartyFilename=THIRD-PARTY.txt

lists=()
for module in ${modules//,/ }; do
  lists+=("$module/target/license/THIRD-PARTY.txt")
done
node scripts/check-licenses.js allowed-licenses.txt scripts/license-merges.txt "${lists[@]}"
