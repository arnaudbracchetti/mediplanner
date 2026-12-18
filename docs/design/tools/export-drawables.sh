#!/usr/bin/env bash
# Convertit les SVG de docs/design/assets/ utilisés par l'appli en Vector Drawables Android.
# Usage (depuis la racine du dépôt), après `node docs/design/tools/export-assets.mjs` :
#   bash docs/design/tools/export-drawables.sh
# Les fichiers produits dans app/src/main/res/drawable/ ne s'éditent pas à la main.
# Les comprimés ne passent pas par ici : leur couleur change par produit,
# ils sont dessinés dans app/.../ui/dessins/Comprimes.kt.
set -euo pipefail
cd "$(dirname "$0")/../../.."
ASSETS=docs/design/assets
OUT=app/src/main/res/drawable
mkdir -p "$OUT"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
# svg2vectordrawable perd les <circle> et <ellipse> : on les réécrit d'abord en <path>.
cercles_en_chemins() {
  node -e '
    const fs = require("fs");
    const svg = fs.readFileSync(process.argv[1], "utf8").replace(/<(circle|ellipse)\b([^>]*?)\/>/g, (_, tag, attrs) => {
      const get = n => { const m = attrs.match(new RegExp("\\s" + n + "=\"([^\"]*)\"")); return m ? parseFloat(m[1]) : 0; };
      const cx = get("cx"), cy = get("cy");
      const rx = tag === "circle" ? get("r") : get("rx"), ry = tag === "circle" ? get("r") : get("ry");
      const rest = attrs.replace(/\s(cx|cy|r|rx|ry)="[^"]*"/g, "");
      const d = `M${cx - rx} ${cy}a${rx} ${ry} 0 1 0 ${2 * rx} 0a${rx} ${ry} 0 1 0 ${-2 * rx} 0z`;
      return `<path d="${d}"${rest}/>`;
    });
    fs.writeFileSync(process.argv[2], svg);
  ' "$1" "$2"
}
convertir() { # $1 = svg source, $2 = nom du drawable
  cercles_en_chemins "$1" "$TMP/$2.svg"
  npx --yes svg2vectordrawable@2 -i "$TMP/$2.svg" -o "$OUT/$2.xml" >/dev/null
}
for icone in today stock stock-alert pharma histo check chev arrow plus minus doc box settings; do
  convertir "$ASSETS/icones/$icone.svg" "ic_${icone//-/_}"
done
for humeur in attente inquiete contente; do
  convertir "$ASSETS/mascottes/gelule-$humeur.svg" "mascotte_gelule_$humeur"
done
echo "Drawables écrits dans $OUT"
