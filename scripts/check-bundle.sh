#!/usr/bin/env bash
# Counts the files of the bundle for Maven Central and measures it; stops above the limits.
#
# Usage: scripts/check-bundle.sh <bundle or repository> [--max-files <n>] [--max-mb <n>] [--unsigned]
#
#   <bundle>         a zip the central-publishing-maven-plugin built, as it is uploaded
#   <repository>     a local Maven repository the release modules were installed into, e.g.
#                      mvn -Prelease,ui -DskipTests -Dgpg.skip -pl <modules> -am install -Dmaven.repo.local=<folder>
#                    (the plugin builds no bundle without uploading it). Counted are the files of
#                    de/kimmlingen/dddlens except dddlens-test-support and dddlens-image, which are never uploaded,
#                    each with the signature and the checksums MD5 and SHA-1 the bundle will add
#   --max-files <n>  most files the bundle may hold (default 520, or MAX_BUNDLE_FILES)
#   --max-mb <n>     most megabytes it may have (default 250, or MAX_BUNDLE_MB)
#   --unsigned       the zip was built without signatures (-Dgpg.skip): one signature per published file is counted in
#
# The limits are those of the quota of the account on Maven Central.
set -euo pipefail

bundle=""
max_files="${MAX_BUNDLE_FILES:-520}"
max_mb="${MAX_BUNDLE_MB:-250}"
unsigned=false
while [[ $# -gt 0 ]]; do
  case "$1" in
    --max-files) max_files="${2:?--max-files needs a number}"; shift 2 ;;
    --max-mb) max_mb="${2:?--max-mb needs a number}"; shift 2 ;;
    --unsigned) unsigned=true; shift ;;
    -*) echo "Unknown option: $1" >&2; exit 2 ;;
    *) bundle="$1"; shift ;;
  esac
done
[[ -n "$bundle" && -e "$bundle" ]] || { echo "check-bundle: no bundle or repository ${bundle:-given}" >&2; exit 2; }

# a signature is about 0.5 kB, the checksums 32 and 40 bytes
signature=500
checksums=72
if [[ -d "$bundle" ]]; then
  [[ -d "$bundle/de/kimmlingen/dddlens" ]] || { echo "check-bundle: no artifacts of dddlens in $bundle" >&2; exit 2; }
  names="$(cd "$bundle" && find de/kimmlingen/dddlens -type f ! -name 'maven-metadata*' ! -name '_remote.repositories' \
    ! -name '*.lastUpdated' ! -name '*.asc' ! -name '*.md5' ! -name '*.sha1' ! -name '*.sha256' ! -name '*.sha512' \
    | grep -vE '^de/kimmlingen/dddlens/(dddlens-test-support|dddlens-image)/' | sort || true)"
  published="$(printf '%s\n' "$names" | grep -c . || true)"
  bytes=0
  while IFS= read -r name; do
    [[ -n "$name" ]] && bytes=$(( bytes + $(wc -c < "$bundle/$name" | tr -d ' ') ))
  done <<< "$names"
  files=$(( published * 4 ))
  bytes=$(( bytes + published * (signature + checksums) ))
  echo "repository $bundle: $published published files, with signatures and checksums $files files"
else
  names="$(unzip -Z1 "$bundle" | grep -v '/$' || true)"
  files="$(printf '%s\n' "$names" | grep -c . || true)"
  # the size of the files unpacked: the last line of the listing of unzip
  bytes="$(unzip -l "$bundle" | tail -1 | awk '{print $1}')"
  if [[ "$unsigned" == true ]]; then
    published="$(printf '%s\n' "$names" | grep -vcE '\.(asc|md5|sha1|sha256|sha512)$' || true)"
    files=$(( files + published ))
    bytes=$(( bytes + published * signature ))
    echo "without signatures: $published signatures counted in"
  fi
fi
mb() { awk -v b="$1" 'BEGIN { printf "%.1f", b / 1000000 }'; }
echo "bundle: $files files, $(mb "$bytes") MB"
printf '%s\n' "$names" | sed -E 's/.*\.(asc|md5|sha1|sha256|sha512)$/\1/; t; s/.*\.//' | sort | uniq -c \
  | awk '{ printf "  %5d .%s\n", $1, $2 }'

failed=0
if (( files > max_files )); then
  echo "check-bundle: $files files, more than $max_files" >&2
  failed=1
fi
if awk -v b="$bytes" -v m="$max_mb" 'BEGIN { exit !(b > m * 1000000) }'; then
  echo "check-bundle: $(mb "$bytes") MB, more than $max_mb MB" >&2
  failed=1
fi
(( failed == 0 )) || exit 1
echo "within $max_files files and $max_mb MB"
