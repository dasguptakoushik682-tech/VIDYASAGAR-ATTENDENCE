#!/usr/bin/env bash
set -euo pipefail

# Automated Vercel build script for VIDYASAGAR ATTENDANCE APP (Flutter Web).
# Executes inside flutter_app/ (or via root vercel.json `cd flutter_app && bash scripts/vercel_build.sh`).

export CI=true
export FLUTTER_SUPPRESS_ANALYTICS=true

LOCAL_BIN="/tmp/vercel-flutter-bin"
mkdir -p "$LOCAL_BIN"

# Ensure `which` exists on minimal Linux build images
if ! command -v which >/dev/null 2>&1; then
  cat <<'EOF' > "$LOCAL_BIN/which"
#!/usr/bin/env bash
command -v "$1"
EOF
  chmod +x "$LOCAL_BIN/which"
  export PATH="$LOCAL_BIN:$PATH"
fi

# Ensure `unzip` exists (minimal Vercel AL2023 containers may omit unzip; Flutter Dart SDK setup requires it)
if ! command -v unzip >/dev/null 2>&1; then
  cat <<'EOF' > "$LOCAL_BIN/unzip"
#!/usr/bin/env bash
python3 - "$@" <<'PY'
import os
import sys
import zipfile

args = sys.argv[1:]
dest = "."
zip_path = None
i = 0
while i < len(args):
    a = args[i]
    if a == "-d" and i + 1 < len(args):
        dest = args[i + 1]
        i += 2
    elif a.startswith("-"):
        i += 1
    else:
        zip_path = a
        i += 1

if not zip_path:
    sys.exit(1)

with zipfile.ZipFile(zip_path, "r") as zf:
    for member in zf.infolist():
        zf.extract(member, dest)
        target = os.path.join(dest, member.filename)
        perm = member.external_attr >> 16
        if perm and os.path.exists(target) and not os.path.isdir(target):
            os.chmod(target, perm)
PY
EOF
  chmod +x "$LOCAL_BIN/unzip"
  export PATH="$LOCAL_BIN:$PATH"
fi

FLUTTER_HOME="${FLUTTER_HOME:-/tmp/flutter}"

if ! command -v flutter >/dev/null 2>&1; then
  if [ ! -x "$FLUTTER_HOME/bin/flutter" ]; then
    echo "==> Installing Flutter stable SDK into $FLUTTER_HOME..."
    rm -rf "$FLUTTER_HOME"
    git clone --depth 1 --branch stable https://github.com/flutter/flutter.git "$FLUTTER_HOME"
  fi
  export PATH="$FLUTTER_HOME/bin:$PATH"
fi

if command -v git >/dev/null 2>&1; then
  git config --global --add safe.directory "$FLUTTER_HOME" >/dev/null 2>&1 || true
fi

echo "==> Verifying Flutter SDK..."
flutter --version
flutter config --enable-web --no-analytics

echo "==> Fetching Dart/Flutter dependencies..."
flutter pub get

BUILD_ARGS=(build web --release)
if [ -n "${WEB_FIREBASE_APP_ID:-}" ]; then
  BUILD_ARGS+=("--dart-define=WEB_FIREBASE_APP_ID=${WEB_FIREBASE_APP_ID}")
fi
if [ -n "${WEB_FIREBASE_API_KEY:-}" ]; then
  BUILD_ARGS+=("--dart-define=WEB_FIREBASE_API_KEY=${WEB_FIREBASE_API_KEY}")
fi

echo "==> Building Flutter Web production bundle..."
flutter "${BUILD_ARGS[@]}"

echo "==> Verifying build/web output artifacts..."
for req in "build/web/index.html" "build/web/main.dart.js" "build/web/manifest.json" "build/web/flutter_bootstrap.js"; do
  if [ ! -f "$req" ]; then
    echo "ERROR: Expected Flutter Web artifact missing: $req" >&2
    exit 1
  fi
done

if [ ! -f "build/web/flutter.js" ]; then
  echo "Notice: build/web/flutter.js not emitted separately (handled by flutter_bootstrap.js)."
fi

if [ ! -d "build/web/assets" ]; then
  echo "ERROR: Expected build/web/assets directory is missing." >&2
  exit 1
fi

echo "==> Flutter Web build ready at $(pwd)/build/web"
ls -la build/web
