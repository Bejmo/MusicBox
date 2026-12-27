#!/usr/bin/env bash
# Prints the section of CHANGELOG.md for a version, which is the text of its release.
# Usage: release_notes.sh <tag>
set -euo pipefail
version=${1#v}
notes=$(awk -v version="$version" '
    { sub(/\r$/, "") }
    /^## / { inside = ($2 == version); next }
    inside
' "$(dirname "$0")/../CHANGELOG.md")
[[ $notes =~ [^[:space:]] ]] || { echo "CHANGELOG.md has nothing under \"## $version\"" >&2; exit 1; }
printf '%s\n' "$notes"
