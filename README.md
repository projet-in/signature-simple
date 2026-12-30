# Signature simple (prototype 1.1.0)

Application Android légère pour apposer une **signature électronique simple**
dessinée au doigt sur un PDF, une image ou un texte saisi, puis exporter/partager
le résultat en PDF. Personnes et historique stockés localement, aucun serveur,
aucun compte, aucune donnée envoyée.

## Fonctions
- **Placement libre** : après le tracé, aperçu du document, signature posée au
  doigt à l'endroit exact (glisser), taille réglable (curseur ou +/−), choix de
  la page pour un PDF multi-pages. Sans déplacement : bas de la dernière page.
- **Plusieurs signataires** : « Ajouter un signataire » enchaîne une autre
  personne sur le même document sans exporter ; « Terminer et exporter »
  produit un seul PDF avec toutes les signatures (nom + date/heure chacune).
  Historique local : une entrée par document final, signataires listés.
- Défilement figé pendant le tracé au doigt.

## Limites
- Signature **simple** uniquement : pas une signature qualifiée itsme/eID,
  valeur juridique plus faible. Chacun signe pour lui-même.
- PDF multi-pages : toutes les pages sont reprises, les pages sont rendues en
  image dans le PDF exporté (texte d'origine non sélectionnable).

## Build
`bash scripts/build-apk.sh` (clé propre dans `signing/`, gitignorée,
à sauvegarder, jamais publiée).

## Version web (iPhone / navigateur)
`web/` : mêmes fonctions que l'app Android, dans Safari, ajoutable à l'écran
d'accueil (Partager → Sur l'écran d'accueil). Aucun serveur, données locales
(localStorage), pdf.js embarqué dans `web/vendor/` (pas de CDN), PDF généré
en JS pur. `docs/` est la copie servie par GitHub Pages (source main /docs) :
recopier `web/` vers `docs/` à chaque modification (`cp -r web/. docs/`).
Partage aller-retour : un PDF signé reçu peut être rouvert et signé à son tour.
