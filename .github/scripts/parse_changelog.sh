#!/usr/bin/env bash

set -euo pipefail

VERSION="${1:-}"
CHANGELOG_FILE="${2:-app/src/main/assets/CHANGELOG.md}"
TAG_NAME="${3:-}"
TARGET_SHA="${4:-HEAD}"

if [ -z "$VERSION" ]; then
    echo "Error: version argument required" >&2
    echo "Usage: $0 <version> [changelog_file] [tag_name] [target_sha]" >&2
    exit 1
fi

VERSION="${VERSION#v}"
TAG_NAME="${TAG_NAME:-v${VERSION}}"

if [ ! -f "$CHANGELOG_FILE" ] && [ -f "CHANGELOG.md" ]; then
    CHANGELOG_FILE="CHANGELOG.md"
fi

# 1. Prefer manual curated section (---vX.Y.Z) from CHANGELOG.md (Metrolist style)
if [ -f "$CHANGELOG_FILE" ] && grep -Fxq -- "---v${VERSION}" "$CHANGELOG_FILE"; then
    ENTRY="$(awk -v ver="$VERSION" '
        /^---v/ {
            if (found) exit
            if ($0 == "---v" ver) { found=1; next }
            next
        }
        found { print }
    ' "$CHANGELOG_FILE")"

    if ! grep -q '[^[:space:]]' <<< "$ENTRY"; then
        echo "Error: version '$VERSION' has an empty changelog entry in '$CHANGELOG_FILE'" >&2
        exit 1
    fi

    if grep -qiE '(^|[^[:alnum:]])TODO([^[:alnum:]]|$)' <<< "$ENTRY"; then
        echo "Error: version '$VERSION' in '$CHANGELOG_FILE' still contains a TODO marker" >&2
        exit 1
    fi

    printf '%s\n' "$ENTRY"
    exit 0
fi

echo "No manual ---v${VERSION} entry in '${CHANGELOG_FILE}'; generating changelog automatically..." >&2

# 2. Auto-generate via GitHub Release Notes API when running in GitHub Actions
PREV_TAG="$(git tag --list 'v*' --sort=-v:refname | grep -vxF "$TAG_NAME" | head -n 1 || true)"

if command -v gh >/dev/null 2>&1 && [ -n "${GH_TOKEN:-}" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
    API_ARGS=(
        api --method POST "repos/${GITHUB_REPOSITORY}/releases/generate-notes"
        -f "tag_name=${TAG_NAME}"
        -f "target_commitish=${TARGET_SHA}"
    )
    if [ -n "$PREV_TAG" ]; then
        API_ARGS+=(-f "previous_tag_name=${PREV_TAG}")
    fi
    if GENERATED="$(gh "${API_ARGS[@]}" --jq '.body' 2>/dev/null)" && grep -q '[^[:space:]]' <<< "$GENERATED"; then
        printf '%s\n' "$GENERATED"
        exit 0
    fi
fi

# 3. Fallback: clean git commit log since previous release tag
echo "## What's Changed"
if [ -n "$PREV_TAG" ]; then
    COMMITS="$(git log "${PREV_TAG}..${TARGET_SHA}" --no-merges --pretty=format:'- %s (%h) by %an' -n 50 || true)"
else
    COMMITS="$(git log "${TARGET_SHA}" --no-merges --pretty=format:'- %s (%h) by %an' -n 30 || true)"
fi

if grep -q '[^[:space:]]' <<< "$COMMITS"; then
    printf '%s\n' "$COMMITS"
else
    echo "- Release v${VERSION}"
fi

if [ -n "$PREV_TAG" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
    printf '\n**Full Changelog**: https://github.com/%s/compare/%s...%s\n' \
        "$GITHUB_REPOSITORY" "$PREV_TAG" "$TAG_NAME"
fi
