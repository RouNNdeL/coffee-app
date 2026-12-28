#!/bin/sh
# Puts the app that was just built where the server offers it to the phones.
# server/offer.sh <the server's app folder> "What's new" ["Something else"...]
set -eu
to=$1; shift
from=$(dirname "$(readlink -f "$0")")/../android/app/build/outputs/apk/release
name=coffee-$(sed -n 's/.*"versionName": "\(.*\)".*/\1/p' "$from/output-metadata.json").apk
mkdir -p "$to"
cp "$from/app-release.apk" "$to/.new.apk" && mv "$to/.new.apk" "$to/$name"
printf '%s\n' "$@" > "$to/news.txt"
# last, and at once: from here on the phones see it
sed "s/app-release\.apk/$name/" "$from/output-metadata.json" > "$to/.new.json" && mv "$to/.new.json" "$to/output-metadata.json"
# the version before stays for a phone that's just loading it
ls -t "$to"/coffee-*.apk | tail -n +3 | while read -r old; do rm -- "$old"; done
echo "$name"
