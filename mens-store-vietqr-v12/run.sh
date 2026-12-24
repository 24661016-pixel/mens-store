#!/usr/bin/env bash
set -euo pipefail
repository="$(git rev-parse --show-toplevel)"
revision="$(git rev-parse --verify 'FETCH_HEAD^{commit}')"
temporary="$(mktemp -d)"
trap 'rm -rf -- "$temporary"' EXIT
git -C "$repository" archive "$revision" -- mens-store-vietqr-v12 | tar -xf - -C "$temporary"
app="$repository/mens-store"
patch="$temporary/mens-store-vietqr-v12"
python3 "$patch/test_install.py" "$app"
python3 "$patch/install.py" "$app" --deploy
