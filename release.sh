#!/bin/bash
# Builds, tests and puts the result where installed copies look for it. Usage: ./release.sh [folder of the GitHub repo]
set -e; cd "$(dirname "$0")"; R=${1:-.}
[ -f signing.keystore ] || { echo "signing.keystore is missing. A copy signed with another key can't update installed ones."; exit 1; }
./build.sh
C=$(aapt dump badging clean-launcher.apk | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p"); N=$(aapt dump badging clean-launcher.apk | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
mkdir -p "$R/releases"; cp clean-launcher.apk "$R/releases/sill-$N.apk"
printf '{\n  "code": %s,\n  "name": "%s",\n  "file": "releases/sill-%s.apk",\n  "sha256": "%s"\n}\n' "$C" "$N" "$N" "$(sha256sum clean-launcher.apk | cut -d' ' -f1)" > "$R/latest.json"
