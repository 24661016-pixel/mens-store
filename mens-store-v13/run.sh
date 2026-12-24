#!/usr/bin/env bash
set -euo pipefail
repo="$(git rev-parse --show-toplevel)"
ref="$(git -C "$repo" rev-parse --verify 'FETCH_HEAD^{commit}')"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
git -C "$repo" archive "$ref" -- mens-store-v13 | tar -xf - -C "$tmp"
app="$repo/mens-store"
if [[ -f "$repo/pom.xml" && ! -f "$app/pom.xml" ]]; then app="$repo"; fi
if [[ ! -f "$app/pom.xml" || ! -f "$app/compose.yaml" ]]; then
    echo "Không tìm thấy ứng dụng đã giải nén trong $app" >&2
    exit 1
fi
python3 "$tmp/mens-store-v13/install.py" "$app" --deploy

