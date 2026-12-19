#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if ! command -v node >/dev/null; then
  for node in "$HOME"/.config/nvm/versions/node/*/bin/node "$HOME"/.nvm/versions/node/*/bin/node; do
    if [[ -x "$node" ]]; then export PATH="$(dirname "$node"):$PATH"; fi
  done
fi
if ! command -v node >/dev/null || ! node -e 'process.exit(Number(process.versions.node.split(".")[0]) < 20 ? 1 : 0)'; then
  echo "DocBox requires Node.js 20 or newer. Install Node.js LTS and try again." >&2
  exit 1
fi
if [[ -d src && ${1:-} != --built ]]; then
  npm ci
  npm run build
fi
test -s dist/sw.js
node_bin=$(command -v node)
launcher="$HOME/.local/bin/docbox"
service="${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user/docbox-pwa.service"
base="$HOME/.local/share/docbox-chromeos"
mkdir -p "$base" "$(dirname "$launcher")"
runtime=$(mktemp -d "$base/release.XXXXXXXX")
cp -r dist cli package.json "$runtime/"
mkdir -p "$runtime/public"
cp -r public/icons "$runtime/public/"
for file in "$launcher" "$service"; do
  if [[ -f "$file" ]]; then cp -p "$file" "$runtime/$(basename "$file").previous"; fi
done
printf '#!/usr/bin/env bash\nexport PATH=%q:"$PATH"\nexec %q %q "$@"\n' \
  "$(dirname "$node_bin")" "$node_bin" "$runtime/cli/bin.js" > "$runtime/launcher"
install -m 755 "$runtime/launcher" "$launcher"
cd "$runtime"
"$launcher" install --host 127.0.0.1
printf 'Installed %s\n' "$runtime"
