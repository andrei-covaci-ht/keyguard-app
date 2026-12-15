#!/usr/bin/env bash
# Sets up a release build of this fork from its tag, vX.Y.Z-YYYYMMDD[.N].
#
# Upstream's setup_gradle_properties_release.py expects rYYYYMMDD tags. Without
# these properties Gradle builds the DEV flavor: debug settings and logs, and
# screenshots allowed by default.
set -euo pipefail

tag="${1:?usage: custom_release_properties.sh <tag>}"
if [[ ! "$tag" =~ ^v([0-9]+\.[0-9]+\.[0-9]+)-([0-9]{8})(\.[0-9]+)?$ ]]; then
  echo "Release tag '$tag' must look like vX.Y.Z-YYYYMMDD or vX.Y.Z-YYYYMMDD.N." >&2
  exit 1
fi
version="${BASH_REMATCH[1]}"
date="${BASH_REMATCH[2]}"
# Python, not date(1): GNU and BSD (macOS runners) date take different flags.
if ! python3 -c 'import datetime, sys; datetime.datetime.strptime(sys.argv[1], "%Y%m%d")' "$date" 2>/dev/null; then
  echo "Release tag '$tag' has an invalid date $date." >&2
  exit 1
fi

# The in-app update check compares this version with the release title.
catalog_version=$(sed -n 's/^appVersionName = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
if [[ "$version" != "$catalog_version" ]]; then
  echo "Release tag version $version does not match appVersionName $catalog_version." >&2
  exit 1
fi

ref=$(git rev-parse --short HEAD)
printf '\nversionDate=%s\nversionTag=%s\nversionRef=%s\nbuildkonfig.flavor=release\n' \
  "$date" "$tag" "$ref" >> gradle.properties
echo "Release build $version, date $date, tag $tag, ref $ref."
