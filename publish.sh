#!/bin/sh
# Builds an update from www/index.html: update/hestia-<version>.zip plus update/version.json.
# Run from the repo root after copying the new index.html into www/, then commit and push.
set -e
USER_NAME=$(sed -n "s#.*raw.githubusercontent.com/\([^/]*\)/hestia.*#\1#p" www/index.html | head -1)
VER=$(sed -n "s/^const APP_VERSION = '\(.*\)';/\1/p" www/index.html)
[ -n "$VER" ] && [ -n "$USER_NAME" ] && [ "$USER_NAME" != "GITHUB_USER" ] || { echo "version or user missing"; exit 1; }
rm -f update/hestia-*.zip
(cd www && zip -q -X "../update/hestia-$VER.zip" index.html)
printf '{ "version": "%s", "url": "https://raw.githubusercontent.com/%s/hestia/main/update/hestia-%s.zip" }\n' "$VER" "$USER_NAME" "$VER" > update/version.json
cat update/version.json
