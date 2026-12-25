// Construit l'icône de l'appli à partir de la pastille, le bouton qu'on maintient pour noter une prise :
// le disque tremblé de `Pastille` (Encre.kt), son ombre et la gélule en attente.
// Usage (depuis n'importe où), après `bash docs/design/tools/export-drawables.sh` :
//   node docs/design/tools/export-icone.mjs
// Écrit ic_launcher_premier_plan.xml et ic_launcher_monochrome.xml dans app/src/main/res/drawable/ :
// ils ne s'éditent pas à la main. Le fond jaune est donné par mipmap-anydpi/ic_launcher.xml.
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const res = join(dirname(fileURLToPath(import.meta.url)), '../../../app/src/main/res/drawable');
const ENCRE = '#FF16140F';

// Icône adaptative : 108 de côté, contenu garanti visible dans un cercle de 66 de diamètre.
const COTE = 108;
const DISQUE = 59;
// La pastille de l'accueil : 150 dp, disque de 129 dp, ombre de 5 et 6 dp.
const PASTILLE = 129;
const OMBRE = [5, 6];
// Trait et gélule un peu plus gros que sur l'accueil, pour rester lisibles à la taille d'une icône.
const TRAIT = 1.5;
const GELULE = 58;

/** Le contour `ContourTremble(Coins.Disque, graine = 3)` d'Encre.kt, pour un disque de 129 dp, centré sur 0. */
function contourPastille() {
  const c = PASTILLE, graine = 3, amplitude = 1.2, pas = 5;
  const k = c / 1.01; // rayons ramenés à la taille du côté : en bas, 52 % + 49 % dépassent 100 %
  const [hg, hd, bd, bg] = [.50, .47, .52, .49].map((h, i) => [h * k, [.49, .52, .47, .50][i] * k]);
  // sens et départ d'Android : depuis le haut du bord gauche, dans le sens inverse des aiguilles
  const trace = [];
  const coin = (cx, cy, [rx, ry], debut) => {
    for (let i = 0; i <= 500; i++) {
      const a = debut - (Math.PI / 2) * (i / 500);
      trace.push([cx + rx * Math.cos(a), cy + ry * Math.sin(a)]);
    }
  };
  coin(bg[0], c - bg[1], bg, Math.PI);
  coin(c - bd[0], c - bd[1], bd, Math.PI / 2);
  coin(c - hd[0], hd[1], hd, 0);
  coin(hg[0], hg[1], hg, -Math.PI / 2);
  // le tracé part du bas du coin haut gauche
  trace.unshift([0, hg[1]]);

  const cumul = [0];
  for (let i = 1; i < trace.length; i++) {
    cumul.push(cumul[i - 1] + Math.hypot(trace[i][0] - trace[i - 1][0], trace[i][1] - trace[i - 1][1]));
  }
  const longueur = cumul.at(-1);
  const n = Math.max(16, Math.trunc(longueur / pas));
  const phase1 = (graine * 1.7) % (2 * Math.PI), phase2 = (graine * 2.9 + 1.3) % (2 * Math.PI);
  let j = 1;
  const points = Array.from({ length: n }, (_, i) => {
    const t = i / n;
    while (cumul[j] <= t * longueur) j++;
    const [a, b] = [trace[j - 1], trace[j]];
    const l = cumul[j] - cumul[j - 1], f = (t * longueur - cumul[j - 1]) / l;
    const bruit = (.6 * Math.sin(2 * Math.PI * 3 * t + phase1) + .4 * Math.sin(2 * Math.PI * 7 * t + phase2)) * amplitude;
    return [
      a[0] + (b[0] - a[0]) * f - ((b[1] - a[1]) / l) * bruit - c / 2,
      a[1] + (b[1] - a[1]) * f + ((b[0] - a[0]) / l) * bruit - c / 2,
    ];
  });
  return points;
}

const echelle = DISQUE / PASTILLE;
const ombre = OMBRE.map(o => o * echelle);
// disque et ombre sont centrés ensemble
const centre = ombre.map(o => COTE / 2 - o / 2);
const points = contourPastille();

function chemin([cx, cy]) {
  const ecrire = ([x, y]) => `${(cx + x * echelle).toFixed(2)} ${(cy + y * echelle).toFixed(2)}`;
  const milieu = (a, b) => [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2];
  const n = points.length;
  let d = `M${ecrire(milieu(points[0], points[1]))}`;
  for (let i = 1; i <= n; i++) d += `Q${ecrire(points[i % n])} ${ecrire(milieu(points[i % n], points[(i + 1) % n]))}`;
  return `${d}z`;
}

/** Le contenu d'un drawable existant, de [cote] unités de côté, posé au centre du disque à la taille [taille]. */
function poser(nom, cote, taille) {
  const contenu = readFileSync(join(res, `${nom}.xml`), 'utf8').match(/<vector[^>]*>\n([\s\S]*?)\n<\/vector>/)[1];
  const e = taille / cote;
  return `    <group
        android:scaleX="${e.toFixed(4)}"
        android:scaleY="${e.toFixed(4)}"
        android:translateX="${(centre[0] - taille / 2).toFixed(2)}"
        android:translateY="${(centre[1] - taille / 2).toFixed(2)}">
${contenu.replace(/^/gm, '    ')}
    </group>`;
}

const vecteur = corps => `<!-- Généré par docs/design/tools/export-icone.mjs -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${COTE}dp"
    android:height="${COTE}dp"
    android:viewportWidth="${COTE}"
    android:viewportHeight="${COTE}">
${corps}
</vector>
`;

const disque = chemin(centre);
writeFileSync(join(res, 'ic_launcher_premier_plan.xml'), vecteur(`    <path
        android:fillColor="${ENCRE}"
        android:pathData="${chemin([centre[0] + ombre[0], centre[1] + ombre[1]])}"/>
    <path
        android:fillColor="#FFFFFFFF"
        android:strokeColor="${ENCRE}"
        android:strokeWidth="${TRAIT}"
        android:strokeLineJoin="round"
        android:pathData="${disque}"/>
${poser('mascotte_gelule_attente', 160, GELULE)}`));

// Icônes à thème d'Android : une seule couleur, donc pas d'aplat blanc ni d'ombre.
writeFileSync(join(res, 'ic_launcher_monochrome.xml'), vecteur(`    <path
        android:strokeColor="${ENCRE}"
        android:strokeWidth="3"
        android:strokeLineJoin="round"
        android:pathData="${disque}"/>
${poser('ic_gelule', 24, 42)}`));
console.log(`Icône écrite dans ${res}`);
