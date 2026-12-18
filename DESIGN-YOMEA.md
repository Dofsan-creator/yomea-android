# Yomea · interface V3

Décision du 16 décembre 2026. La marque affichée est uniquement Yomea. Le nom du dossier de référence ne doit apparaître dans aucun texte visible. Cette direction remplace les maquettes antérieures. Le dossier de travail Yomea-Amethyst-V3 contient le prototype, le système graphique, les consignes, les tests HTML et les seize captures de référence. Les données de démonstration restent hors de l’application.

## Principes

- Bibliothèque éditoriale, encre profonde et lavande, palette jour et nuit du système graphique. Titres d’œuvres en sérif et interface en sans-sérif. Conserver la couverture véritable, protéger la lisibilité du texte et utiliser des données locales réelles.
- Capsule de 282 × 58 dp, cinq cellules égales. Accueil, Explorer, Index violet au centre, Nouveautés avec compteur réel, Collection. Cibles de 48 dp minimum. Index réservé à Historique, Extensions, Statistiques, Réglages, Importer et Sauvegarder. Téléchargements et profil dans l’en-tête.
- Effet de verre limité aux commandes. Prévoir un rendu opaque si le flou d’arrière-plan est indisponible. Le lecteur reste sans capsule. Aucun filtre sur la page. Préserver les modes, gestes, signets et réglages de lecture.
- Préserver les identifiants, les extensions, la reprise et les archives. Distinguer la consultation des nouveautés de la progression dans les chapitres.

- Explorer conserve les filtres, la recherche, les épingles, la langue principale et le sélecteur des préréglages de la version 0.2.5. Le bloc de raccourcis en bas est retiré : catalogues OPDS et titre aléatoire dans son menu, stockage local dans l’onglet hors ligne existant de Collection, marque-pages dans le menu Collection. Les suggestions et le bilan restent accessibles après la liste. La grille tient compte de la largeur utile et de la taille du texte.

## Matrice des parcours natifs

| Référence | Point d’entrée Android | Travail visé |
|---|---|---|
| home | MainActivity et YomeaHomeFragment | Scène de reprise, rayon local et fil des lectures |
| discover | DiscoverFragment | Recherche multisource, filtres de genres et de formats, grille puis sélections thématiques |
| library | FavouritesContainerFragment et LocalListFragment | Collections et fichiers locaux |
| detail | Fiche de l’œuvre | Couverture, synopsis et liste de chapitres |
| reader | ReaderActivity et TextReaderActivity | Pupitre immersif et progression précise |
| downloads | DownloadsActivity | Atelier hors ligne et file réelle |
| updates | FeedFragment | Fil daté, consultation, lecture et téléchargement |
| history | HistoryActivity | Journal chronologique |
| profile | AmethystSheet en mode profil | Espace local et accès secondaires |
| sources | AppRouter.openManageSources | Gestion des extensions, état et langues |
| stats | StatsActivity | Bilan local |
| settings | SettingsActivity | Préférences organisées par usage |
| import | OpenDocument et RestoreDialogFragment | Import ZIP avec sélection des éléments et export local via BackupService |

Pour la validation, comparer les captures Android locales avant et après. Vérifier 320, 390 et 768 dp, clair et sombre, grandes polices, TalkBack, animations réduites, hors ligne, erreurs, états vides et retour système. Les captures du téléphone restent privées. Voir ETAT-YOMEA.md pour les preuves obtenues.
