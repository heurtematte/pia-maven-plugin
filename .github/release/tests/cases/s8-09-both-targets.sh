#!/usr/bin/env bash
# Story 8, scenario 9: one run publishes a version on both targets, and the files are the same.
source "$(dirname "$0")/../lib/case.sh"

say "A run with both targets"
release v1.0.0 "$BOTH"
succeeded check build verify release record packages
maven sign pack upload
requests "$UPLOAD" 1
requests "$PUBLICATION" 1
requests "$STORED" 24
uploads 1.0.0 PUBLISHED
github_release 1.0.0 immutable
same_everywhere 1.0.0 packages
