#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
name="DocBox-PWA-$(node -p "require('./package.json').version")-ChromeOS-Linux"
output="${1:-$PWD}"
mkdir -p "$output"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
root="$stage/$name"
npm run build
mkdir -p "$root/public"
cp -r dist cli package.json install.sh README.md ../LICENSE ../NOTICE ../THIRD_PARTY_NOTICES.md ../licenses "$root/"
cp -r public/icons "$root/public/"
tar --owner=0 --group=0 -C "$stage" -czf "$output/$name.tar.gz" "$name"
