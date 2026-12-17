# Yomea · dossier de reprise pour ChatGPT et les développeurs

État du 17 décembre 2026. Application Android de Dofsan Studio, dérivée de Kotatsu Redo, sous GPL-3.0. Version de développement 0.1.5, code 6. Aucune livraison de production attestée ici. Pour une nouvelle session, commencer par ce fichier, vérifier les changements ultérieurs sur les deux branches main puis ouvrir les fichiers du chantier concerné.

| Repère | Référence |
|---|---|
| Code Android documenté | [faa3f83](https://github.com/Dofsan-creator/yomea-android/tree/faa3f8321bacc614abfba647d6bdf0e1e5015af5) |
| Bibliothèque Kotlin de référence | [a02e9af](https://github.com/Dofsan-creator/yomea-parsers/tree/a02e9af9702ed6e32ca8616a12dbc045e2ccf166) |
| Compilation, licence et origines | [README](README.md) · [GPL](LICENSE) · [Crédits](README-UPSTREAM.md) |
| Architecture et tests | [Index des fichiers Kotlin et des tests des deux projets](docs/index-code.csv) · [État et protocole](ETAT-YOMEA.md) |
| Conception | [Matrice native](DESIGN-YOMEA.md) · [Spécification V3](docs/v3/DESIGN-SYSTEM.md) · [HTML original](docs/v3/prototype.html) · [Tests du prototype](docs/v3/TESTS.md) |
| Sources françaises | [Résultats des 108 entrées](docs/audit/sources-fr.csv) · [Méthode initiale](docs/audit/LISEZ-MOI-AUDIT-V2.md) · [Correspondance avec le code](docs/audit/index-fr.md) |

## Décisions qui guident la prochaine modification

1. Un chantier à la fois. Le chantier actif est la refonte native V3. Après Accueil et Explorer, la prochaine étape proposée est Collection, avec les favoris, les catégories et les fichiers locaux. Vérifier les changements plus récents avant de choisir.
2. Yomea est la seule marque visible. Dans l’Index et le profil, utiliser « Importer » et « Sauvegarder ». La copie historique du prototype conserve des intitulés et contenus fictifs dépassés. Ces décisions prévalent sur les textes du prototype. Conserver les mentions légales et la filiation GPL.
3. Préserver les anciens identifiants de source, manga et chapitre. La langue principale guide le classement. Masquer une entrée inutilisable dans le catalogue tout en gardant la possibilité de restaurer les références. Un délai dépassé ou une erreur d’accès ne confirme aucune fermeture.
4. Garder les extensions intégrées utilisables hors ligne, les mises à jour signées, le téléchargement individuel et multiple, la reprise, les signets, le mode privé, l’historique et la progression. Ne jamais contourner les restrictions d’un fournisseur. Isoler les tests avec des données synthétiques ou autorisées.
5. Documenter les résultats écran par écran, la version, les tests ignorés et les limites. Ne joindre ni sauvegardes réelles, ni captures de bibliothèque personnelle, ni secrets de signature. Les documents techniques sont une photographie datée. Le code et les résultats reproductibles permettent de réévaluer les conclusions.

## Où intervenir

Dans [le code Android](app/src/main/kotlin/org/koitharu/kotatsu), le namespace historique reste org.koitharu.kotatsu. L’identifiant installé est com.dofsan.yomea en production et com.dofsan.yomea.debug pour les essais. Ne pas renommer mécaniquement les packages.

| Parcours | Fichiers ou répertoires à ouvrir | Invariant à contrôler |
|---|---|---|
| Démarrage et capsule | main/ui/MainActivity.kt, MainNavigationDelegate.kt, MainViewModel.kt | Retour système, onglet actif et compteur de consultation |
| Accueil | main/ui/YomeaHomeFragment.kt, res/layout/fragment_yomea_home.xml | La carte ouvre la fiche. La reprise ouvre le bon titre. Aucun doublon ni titre privé |
| Explorer | discover/ui/DiscoverFragment.kt, DiscoverViewModel.kt, search, filter | Recherche multisource, genres, formats, recommandations et appui long |
| Collection | favourites, local, history, bookmarks | Catégories, titres absents du réseau, historique et signets |
| Lecture | details, reader, image | Modes RTL, LTR et vertical, page et défilement restaurés |
| Hors connexion | download, local/data/output/DownloadIntegrity.kt | Rejeter une page tronquée et rouvrir les archives sans réseau |
| Sauvegardes | backups/ui/restore/RestoreDialogFragment.kt, backups/ui/backup/BackupService.kt | Le ZIP de métadonnées est distinct des fichiers de chapitres |
| Extensions | core/parser/bundle, settings.gradle, [format du bundle](https://github.com/Dofsan-creator/yomea-parsers/blob/main/docs/BUNDLE.md) | Vérifier la signature et conserver la dernière version valide |
| Fournisseurs | [parseurs](https://github.com/Dofsan-creator/yomea-parsers/tree/main/src/main/kotlin/org/koitharu/kotatsu/parsers), api, kotatsu-parsers-ksp | Conserver les identifiants générés et tester les anciens liens |

## Utiliser les données de l’audit

Le CSV utilise UTF-8 et le séparateur point-virgule. Chercher par id_source. Les chemins fichier reprennent le nom du dossier d’origine. L’index français donne les chemins GitHub. Les champs portant la mention « précédent » décrivent des observations antérieures. Les statuts locaux indiquent les essais de la campagne V2. La révision github_revision est celle de la comparaison amont. Un examen limité de demandes de fusion ne démontre pas l’absence de correctif.

Sur 108 entrées, 15 sont P1, 34 P2, 45 P3 et 14 hors périmètre. Le rapport classe 47 entrées comme masquées et 61 selon les filtres. Aucune fermeture confirmée. Les 108 contrôles HTTP locaux sont indiqués NON_TESTE. Neuf parcours antérieurs ont atteint au moins une liste partielle de chapitres et sept ont livré des liens de pages. Aucun des 94 dossiers dans le périmètre n’a de validation complète dans ce CSV. Pepper&Carrot est un cas libre supplémentaire, distinct des 108.

Pour reprendre, traiter chaque source autorisée dans l’ordre P1, P2, P3. Dater séparément DNS, HTTP, redirection, annonce de fermeture, correction amont, catalogue, pagination, recherche, fiche, chapitres, image décodée, téléchargement autorisé et relecture hors ligne. Conserver la preuve et l’erreur exacte sans cookies ni données de compte. Une étape non exécutée reste non testée.

## Exemple de demande dans une nouvelle conversation

> Ouvre Dofsan-creator/yomea-android sur main et lis CONTEXTE-YOMEA.md, ETAT-YOMEA.md et DESIGN-YOMEA.md. Vérifie les changements postérieurs aux révisions citées. Consulte Dofsan-creator/yomea-parsers si nécessaire. Reprends le chantier actif, préserve les parcours existants et distingue ce que tu as vérifié de ce qui reste à tester. Si un fichier est inaccessible, indique lequel.
