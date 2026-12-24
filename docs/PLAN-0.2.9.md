# Plan de travail — Yomea 0.2.9

Établi le 23 décembre 2026 à partir du cahier des charges révisé, des maquettes, de `consigne.txt` et des points restés
ouverts après la 0.2.8. Les lots se font dans l'ordre. Un lot n'est commencé que lorsque le précédent est vérifié.

## Règles

- Base : `a1077c8` (0.2.8 publiée). Branche : `chatgpt/android-0.2.9`. Pas de reset, clean, push forcé ni rebase.
- L'application actuelle est la référence. Aucune refonte, aucune donnée effacée, identifiants et signature inchangés.
- Un commit par lot. Chaque lot : code, tests unitaires, essai sur l'émulateur, captures avant/après, ligne au journal.
- Ne jamais cocher de case Cloudflare, ne jamais publier ni signer à la place du mainteneur.
- Le dossier `yomea 0.2.9/` (documents du mainteneur) reste local et n'est pas envoyé sur GitHub.

## Lots

| Lot | Contenu | Terminé quand |
|---|---|---|
| 0 | État de départ : branche, commits, captures « avant » (accueil, Mes sources, catalogue, portrait et paysage) | Captures rangées |
| 1 | Fenêtre Cloudflare : un mauvais certificat sur un élément secondaire n'arrête plus la vérification. La connexion fautive reste refusée | Tests : page principale / élément secondaire |
| 2 | Recherche : les résultats d'une source s'ajoutent après la validation du lecteur | Test du modèle, correction si besoin |
| 3 | Mes sources : un seul titre, boutons et navigation gardés, autres doublons vérifiés | Captures portrait et paysage |
| 4 | Paysage : plus de colonne de tri permanente sur téléphone, tri à la demande, colonnes adaptées, état gardé à la rotation. Les tablettes gardent leur colonne | Rotation aller-retour sans perte ni rechargement réseau |
| 5 | Diagnostic : « Signaler sur GitHub » remplace le partage. Formulaire prérempli, rapport nettoyé, copie gardée, rien n'est envoyé seul | Tests : normal, vide, erreur réseau, sans navigateur |
| 6 | Dons, configuration : JSON signé et versionné, images vérifiées, copie intégrée pour le hors connexion, expiration, révocation, refus de toute configuration invalide | Tests : signature fausse, image modifiée, version plus ancienne, expirée, révoquée |
| 7 | Dons, écran : cœur à gauche du téléchargement, page « Soutenir Yomea », trois méthodes, copie, agrandissement, enregistrement, partage | Captures avant/après : seul le cœur change sur l'accueil |
| 8 | Publicité : interface neutre et implémentation vide, éditions décrites. Aucun SDK, requête, permission ni emplacement | Tests : aucune requête, même comportement hors ligne |
| 9 | Contrôle général : tous les tests, APK final, mise à jour par-dessus la 0.2.8 avec données gardées, écrans portrait et paysage | Zéro échec, rapport écrit |
| 10 | Livraison : signature, validation sur téléphone, publication, `main` | Accord du mainteneur |
| 11 | Parseurs, après la livraison et à part : tri automatique des sources des autres langues, rapport seul. MangaHub si le mainteneur signale un échec | Rapport par langue |

## Interventions du mainteneur

Elles sont regroupées au lot 10, sauf blocage réel :

1. Confirmer l'identifiant Binance et les deux adresses, puis faire un petit essai de réception et de retrait.
2. Lancer un script qui signe l'APK (mot de passe) et la configuration des dons.
3. Installer l'APK sur le téléphone et donner l'accord de publication.

## Choix faits par défaut

- Une seule édition publique, avec MangaDex, sans publicité. Numéro interne 22.
- La configuration des dons est lue seulement à l'ouverture de la page, jamais au démarrage.
- Fichier `yomea-22.apk` : la mise à jour intégrée attend ce nom, à la place de `Yomea-0.2.9.apk`.
- Images d'OniSaga : laissées telles quelles, sur décision du mainteneur.
- Audit français : 36 sources gardées, 35 lues. MangaHub reste à confirmer et ne bloque pas la 0.2.9.

## Hors de la 0.2.9 (3.0)

Régie publicitaire, seconde édition, retrait de MangaDex d'une édition, traduction récompensée.

## Journal

| Lot | État | Commit | Résultat |
|---|---|---|---|
| 0 | Fait | 4d33271 | Captures avant et après comparées ; à l'accueil portrait, seul le cœur s'ajoute |
| 1 | Fait | c44b2b1 | Tests ; aucune source vue passer seule |
| 2 | Fait | 8c73415 | Tests ; retour après une vraie vérification à confirmer par le mainteneur |
| 3 | Fait | 86544ca | Vérifié à l'écran, portrait et paysage |
| 4 | Fait | 334cdcf | Accueil, Explorer, catalogue, réglages : rotation sans perte de position |
| 4 bis | Fait | 56567a5 | Lecteur : page en cours (21 %, 21 %, 28 % en tournant) et page du site gardées |
| 5 | Fait | 44106c6 | Rapport complet, bouton visible, navigateur ouvert ; formulaire GitHub non vu connecté |
| 6 | Fait | 152f0af | 10 tests ; QR et adresses concordants |
| 7 | Fait | 5455f13 | Trois méthodes, copie, agrandissement, enregistrement, partage, thème sombre, 320 dp |
| 8 | Fait | 6acd4d5 | Aucune régie, demande ni permission |
| 9 | Fait | | 1401 tests, aucun échec, 16 ignorés |
| 9 bis | Fait | 994e3cf | Recherche tournée en paysage : 7 colonnes au lieu de 3 couvertures étirées |
| 9 ter | Fait | f9ff110 | Webtoon téléchargé lu sans réseau en pleine largeur |
| 10 | Fait | v0.2.9 | Signée et publiée le 24/12/2026 ; paquet de parseurs 1798090587 en ligne |
| 11 | Après la livraison | | |
