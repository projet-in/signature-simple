# Signature simple (prototype 1.0.0)

Application Android légère pour apposer une **signature électronique simple**
dessinée au doigt sur un PDF, une image ou un texte saisi, puis exporter/partager
le résultat en PDF. Personnes et historique stockés localement, aucun serveur,
aucun compte, aucune donnée envoyée.

## Limites
- Signature **simple** uniquement : pas une signature qualifiée itsme/eID,
  valeur juridique plus faible. Chacun signe pour lui-même.
- PDF multi-pages : toutes les pages sont reprises, signature sur la dernière
  page en bas à droite ; les pages sont rendues en image dans le PDF exporté
  (texte d'origine non sélectionnable).
- Pas de placement libre de la signature dans ce prototype.

## Build
`bash scripts/build-apk.sh` (clé propre créée dans `signing/`, gitignorée,
à sauvegarder, jamais publiée).
