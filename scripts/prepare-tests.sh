#!/usr/bin/env bash
# Populate Robolectric's local Maven cache before parallel test workers start.
set -euo pipefail
manifest="$(dirname "$0")/robolectric.sha256"
path=org/robolectric/android-all-instrumented
cache="$HOME/.m2/repository/$path"
while read -r digest file; do
  dest="$cache/$file"
  mkdir -p "$(dirname "$dest")"
  if ! echo "$digest  $dest" | sha256sum --check --status 2>/dev/null; then
    for mirror in https://maven-central.storage-download.googleapis.com/maven2 https://repo.maven.apache.org/maven2 https://repo1.maven.org/maven2; do
      if curl --connect-timeout 10 --max-time 120 --fail --silent --show-error --location "$mirror/$path/$file" -o "$dest.partial" &&
          echo "$digest  $dest.partial" | sha256sum --check --status; then
        mv "$dest.partial" "$dest"
        break
      fi
    done
  fi
  echo "$digest  $dest" | sha256sum -c -
  sha512sum "$dest" | cut -d' ' -f1 | tr -d '\n' > "$dest.sha512"
done < "$manifest"
