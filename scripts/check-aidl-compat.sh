#!/usr/bin/env bash
# The Binder interfaces in android/aidl only ever grow at the end. Binder numbers a method by its place in the interface,
# so a plugin built against one release and a host built against another call the wrong method when a method was
# removed, moved or changed in between, and no version number can warn an app that is already installed. Adding methods
# at the end, and adding new interfaces, is fine. To replace an interface, add a new one beside it.
#
# The comparison is droidtop-platforms' tools/library_specs.py (the same tool OniiDroid's library-specs job runs);
# set LIBRARY_SPECS to its path. CI takes it from the droidtop-platforms commit the aidl job pins.
set -euo pipefail
cd "$(dirname "$0")/.."
tool="${LIBRARY_SPECS:?set LIBRARY_SPECS to droidtop-platforms/tools/library_specs.py}"
last="$(git describe --tags --abbrev=0 --match 'v[0-9]*' HEAD 2>/dev/null || true)"
[ -n "$last" ] || { echo "nothing released yet; nothing to compare"; exit 0; }
out="$(python3 "$tool" diff --library . --from "$last" --to HEAD)"
echo "$out"
aidl_breaks="$(printf '%s\n' "$out" | grep -E '^- BREAKING .*\.aidl\)$' || true)"
if [ -n "$aidl_breaks" ]; then
    echo "An AIDL interface lost, moved or changed a method since $last; Binder interfaces may only grow at the end:" >&2
    echo "$aidl_breaks" >&2
    exit 1
fi
echo "AIDL interfaces since $last: only additions"
