#!/usr/bin/env bash
# Copies the Skin Journal web app into the Android assets, swapping the
# Google Fonts link for the bundled offline fonts.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="${1:-$here/web/index.html}"
dst="$here/app/src/main/assets/index.html"
grep -v 'fonts.googleapis.com' "$src" \
  | sed 's#<title>Skin Journal</title>#<title>Skin Journal</title>\n<link rel="stylesheet" href="fonts/fonts.css">#' > "$dst"
echo "Synced $src -> $dst"
