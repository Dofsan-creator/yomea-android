# Yomea Amethyst — identité 2026

Version de référence : prototype.html et captures/ (390 × 844 px). Cette version remplace les directions Jade et Champagne. Ne pas fusionner les trois thèmes.

## Identité
Une bibliothèque éditoriale nocturne : noir profond, violet royal, lavande, titres d'œuvres en serif et interface en sans-serif. Pas de dégradés partout, ni d'effets néon agressifs. Les illustrations SVG sont fictives et intégrées au prototype ; en production utiliser les couvertures légitimement disponibles.

| Jeton | Sombre | Clair |
|---|---|---|
| Background | #0B0A10 | #F5F2FA |
| Surface | #171421 | #FFFFFF |
| Surface élevée | #211A2E | #EEE7F8 |
| Texte | #F5F1FF | #211733 |
| Texte secondaire | #B4AAC5 | #625772 |
| Accent | #AB91FF | #6840B7 |
| Action | #7950E8 | #6C43D4 |
| Contour | #342B42 | #D9CDE7 |

Typographie : sans-serif système, graisse 400–750, titre d'accueil 30–54 px selon largeur ; titre de couverture serif système. Android : équivalents sp, tenir compte de fontScale. Unités d'espacement 4/8/12/16/22/24/32 ; surfaces 14–26 dp ; cibles tactiles Android au moins 48 dp. Conserver un contraste WCAG AA et distinguer les états par texte et icône en plus de la couleur.

## Navigation et signatures
- **Index Amethyst** : capsule flottante à cinq accès : Accueil, Explorer, Index violet, Nouveautés et Collection. Badge des nouveautés non consultées, sans confondre consultation et progression de lecture. L'index s'ouvre en grille de destinations avec intitulés, la recherche est accessible dans Explorer ; téléchargements et profil dans l’en-tête. Adapter à une colonne latérale sur tablette si plus ergonomique. Retour système cohérent, fermer d'abord la feuille, puis revenir à l'écran précédent. Préserver la position et le filtre de chaque écran.
- **Scène de reprise** : grande composition cinématographique, couverture en arrière-plan, titre sérif, progression et un seul appel principal. Si aucune lecture, présenter l'importation et la recherche.
- **Le Fil** : nouveautés et historique organisés en frise chronologique, pas d'onglets clonés. Date, œuvre, chapitre, état et action contextualisée.
- **Pupitre de lecture** : pleine page noire, commandes au toucher, progression accessible et modes de lecture. Pas d'effet de flou sur les pages. Le geste de retour et les zones tactiles doivent rester paramétrables.
- **Atelier hors ligne** : compteurs, file de téléchargement, état précis, pause, reprise, erreurs et stockage. Le prototype simule ces états.
- **Source Engine** : état vérifié ou inconnu, langue, activation et contrôle des sources autorisées. Ne pas présenter des tests fictifs comme des tests réels.

## Motion
Entrée d'écran 180–260 ms, ouverture de l'index 220 ms, transitions de progression 150–200 ms. Utiliser une continuité couverture→fiche→lecteur si l'architecture le permet (proposition à implémenter, non représentée dans le prototype). Limiter le flou à l'index et au pupitre ; fallback opaque et réduction des animations. Haptique discrète et désactivable, aucun son obligatoire. Sur appareils modestes éviter de rasteriser les couvertures et les animations à chaque défilement.

## Écrans et parcours
Les 13 vues sont représentées dans prototype.html et captures/. L'utilisateur doit pouvoir passer de la recherche à la fiche, lire ou ajouter, gérer la file hors ligne, reprendre, retrouver l'historique, consulter les réglages, importer une sauvegarde. Pour la version Android compléter états vides, chargement, erreur, permissions, absence de réseau, migration entre sources, téléchargements multiples, tri et filtres, contrôle parental si pertinent, textes longs, localisation et accessibilité. Ne pas masquer une fonction héritée sans équivalent.

## V2 — Navigation et nouveautés (prioritaire sur toute consigne antérieure)
- Capsule flottante fixe au-dessus de la zone système : Accueil, Explorer, Index, Nouveautés, Collection. Préserver les accès directs, les insets et cibles de 48 dp ; masquer dans le lecteur. Index violet, flou discret avec fallback opaque.
- Nouveautés : chapitres des œuvres suivies, groupés par date, compteur de nouveautés non consultées, filtre Tout/Non consultés, actualisation manuelle, marquage consulté distinct de la progression, lecture et téléchargement direct autorisé. Éviter les doublons, conserver les états et notifications. Afficher la dernière vérification réelle, les erreurs et les états hors connexion ; aucun succès fictif en Android.
- Les mises à jour de l’application et des extensions restent distinctes dans les réglages et le gestionnaire de sources.
- Ne pas reprendre la disposition de Redo : conserver uniquement les fonctionnalités et les données.


## V3 — spécification prioritaire de navigation Liquid Glass
- Cette section remplace les anciennes consignes de navigation. Cinq cellules égales, dans cet ordre : Accueil, Explorer, Index, Nouveautés, Collection. Index exactement au centre géométrique.
- Capsule flottante de référence 282 × 58 px CSS (cible Android ~282 × 58 dp), icônes 22 dp, zone tactile individuelle ≥ 48 × 48 dp, aucun libellé visuel permanent. Libellés TalkBack et infobulles accessibles. Badge numérique discret sur Nouveautés, pas de badge décoratif.
- Effet inspiré du Liquid Glass : transparence réelle sur le contenu, flou d’arrière-plan, saturation, reflets de bord, ombre fine. Ne pas confondre flou du contenu de la capsule et flou de l’arrière-plan. En Android, adapter à la technologie de rendu disponible, privilégier une solution performante et prévoir un fond opaque lisible si flou indisponible ou désactivé. Pas de promesse de réfraction optique native : la maquette simule l’esthétique en CSS.
- Index violet circulaire 42 dp (zone tactile 48 dp) ; les quatre autres icônes sont sans fond permanent, sauf sélection discrète.
- L’en-tête contient les raccourcis Téléchargements et Profil. L’Index affiche uniquement Historique, Extensions, Statistiques, Réglages et Importer Redo. Aucune répétition des accès permanents.
- Masquer la barre dans le lecteur. Vérifier le centrage à 320/390/768 dp, le thème clair/sombre, les insets, TalkBack et la fluidité sur un appareil modeste.
