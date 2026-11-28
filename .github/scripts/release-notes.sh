#!/usr/bin/env bash
# Prints release notes for TAG: the conventional commits since the previous tag, grouped by type.
set -euo pipefail

tag="$1"
previous="$(git describe --tags --abbrev=0 "$tag^" 2>/dev/null || true)"
range="${previous:+$previous..}$tag"

section() {
  local title="$1" types="$2" lines
  lines="$(git log --no-merges --format='%s' "$range" \
    | grep -E "^($types)(\([^)]*\))?!?: " \
    | sed -E 's/^[a-z]+(\([^)]*\))?!?: /- /' || true)"
  if [ -n "$lines" ]; then
    printf '### %s\n\n%s\n\n' "$title" "$lines"
  fi
}

section "Features" "feat"
section "Fixes" "fix"
section "Other changes" "perf|refactor|build|docs"

if [ -n "$previous" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
  echo "**Full changelog:** https://github.com/$GITHUB_REPOSITORY/compare/$previous...$tag"
fi
