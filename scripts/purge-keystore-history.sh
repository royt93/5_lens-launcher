#!/usr/bin/env bash
# SEC-001 step 5 — local history purge. Roy runs this himself; it never pushes.
#
# What it does:
#   1. Refuses to run on a dirty working tree.
#   2. Backs up every branch/tag/remote-ref to a git bundle next to the repo.
#   3. Runs git filter-repo to (a) drop app/keystore.jks from every commit and
#      (b) redact the KS_ALIAS/KS_PW plaintext that's still sitting in old
#      gradle.properties revisions. The expressions hold the real values, so they
#      live outside the repo (PURGE_EXPRESSIONS, default
#      ~/.config/lens-launcher/keystore-history-redact-expressions.txt, one
#      `literal:OLD==>NEW` per line and NO comment or blank lines).
#   4. Fails if a value or the filter-repo REMOVED marker is still in the rewritten tree.
#   5. Re-adds the "origin"/"upstream" remotes filter-repo strips for safety, and
#      stops. It does NOT force-push — that's a separate, coordinated, irreversible
#      step (doc/task/SEC-001_OWNER_CHECKLIST.md step 5 last two boxes).
#
# Usage: scripts/purge-keystore-history.sh --yes-i-have-backed-up-and-notified-everyone
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

if [ "${1:-}" != "--yes-i-have-backed-up-and-notified-everyone" ]; then
    echo "This rewrites local git history (all branches). Read doc/task/SEC-001_OWNER_CHECKLIST.md" >&2
    echo "step 5 first, make sure every other clone owner has been told, then re-run with:" >&2
    echo "  scripts/purge-keystore-history.sh --yes-i-have-backed-up-and-notified-everyone" >&2
    exit 1
fi

if ! command -v git-filter-repo >/dev/null 2>&1; then
    echo "git-filter-repo not found. Install it first: brew install git-filter-repo" >&2
    echo "(or: pip3 install --user git-filter-repo)" >&2
    exit 1
fi

# --replace-text treats every line as an expression: a "#" line would replace each "#" in
# every file with the REMOVED marker.
PURGE_EXPRESSIONS="${PURGE_EXPRESSIONS:-$HOME/.config/lens-launcher/keystore-history-redact-expressions.txt}"
if [ ! -s "$PURGE_EXPRESSIONS" ]; then
    echo "Expressions file missing or empty: $PURGE_EXPRESSIONS" >&2
    exit 1
fi
if grep -qvE '^literal:.+==>.+$' "$PURGE_EXPRESSIONS"; then
    echo "Expressions file must contain only literal:OLD==>NEW lines (no comments, no blank lines)." >&2
    exit 1
fi

if [ -n "$(git status --porcelain)" ]; then
    echo "Working tree is dirty. Commit or stash first." >&2
    exit 1
fi

ORIGIN_URL=$(git remote get-url origin 2>/dev/null || true)
UPSTREAM_URL=$(git remote get-url upstream 2>/dev/null || true)

BUNDLE="../$(basename "$(pwd)")-backup-$(date +%Y%m%d%H%M%S).bundle"
echo "Backing up full history (all refs) to $BUNDLE ..."
git bundle create "$BUNDLE" --all

echo "Running git filter-repo ..."
git filter-repo --force \
    --path app/keystore.jks --invert-paths \
    --replace-text "$PURGE_EXPRESSIONS"

REMOVED_MARKER="***""REMOVED""***"
LEFTOVER_VALUES=$(mktemp)
trap 'rm -f "$LEFTOVER_VALUES"' EXIT
sed -E 's/^literal:(.*)==>.*/\1/' "$PURGE_EXPRESSIONS" | awk 'length($0) >= 8' > "$LEFTOVER_VALUES"
if git grep -q -F -f "$LEFTOVER_VALUES" $(git rev-list --all) -- 2>/dev/null; then
    echo "A redacted value is still in the rewritten history. Do not push." >&2
    exit 1
fi
if git grep -q -F "$REMOVED_MARKER" HEAD --; then
    echo "The REMOVED marker is in the rewritten tree: the expressions file damaged real files. Do not push." >&2
    exit 1
fi
if [ -n "$(git log --all --oneline -- app/keystore.jks)" ]; then
    echo "app/keystore.jks is still in history. Do not push." >&2
    exit 1
fi

# filter-repo drops all remotes as a safety measure; put back what was there.
[ -n "$ORIGIN_URL" ] && git remote add origin "$ORIGIN_URL"
[ -n "$UPSTREAM_URL" ] && git remote add upstream "$UPSTREAM_URL"

cat <<EOF

Done locally. Backup bundle: $BUNDLE

Before you force-push (doc/task/SEC-001_OWNER_CHECKLIST.md step 5, last two boxes):
  - Verify: git log --all --oneline -- app/keystore.jks   (should be empty)
  - Verify: git log --all -p -- gradle.properties | grep -i KS_   (should show only REDACTED)
  - Run gitleaks locally against the rewritten history before trusting it.
  - Force-push is a separate manual step, on every affected branch, only after everyone
    with a clone has been told to re-clone (not fetch/merge) afterwards.
EOF
