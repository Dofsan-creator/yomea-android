# Yomea 0.2.5 — dernier chantier de refonte

Base publique v0.2.4, code 16, commit 56dd91d5fefbd7ebe88514427896282766f994f6. Ne pas modifier les tags publiés, main ni les parseurs. Branche chatgpt/amethyst-v3-completion ; CI de développement seulement jusqu'à validation explicite.

Le comptage 16/16 des écrans principaux n'est pas une preuve de finalisation. Inventaire vérifié par comparaison des fichiers avec 0.1.8 : 23 ressources de préférences, dont 21 identiques avant ce chantier, et de nombreux dialogues et activités auxiliaires.

## Registre d'acceptation (pas de pourcentages arbitraires)
- [ ] Préférences : toutes les sections accessibles, sous-sections, contrôles personnalisés, recherche, état activé/désactivé, persistance, navigation retour, thèmes et agrandissement.
- [ ] Lecteur manga : appui long, 4 modes, signets, sauvegarde, double page, rotation manuelle/auto, couleur, minuteur, serveur d'images, réglages avancés, chapitre/page.
- [ ] Lecteur texte : options, typographie, thèmes, recherche, surlignage, voix, navigation.
- [ ] Explorer : actualisation réelle, indication d'activité, cache conservé en cas d'erreur, état hors ligne, filtres et onglets, rotation d'écran système séparée.
- [ ] Fenêtres secondaires : favoris/catégories, téléchargement, filtres, tris, genres, choix d'affichage, dossiers, sources alternatives, signets, statistiques d'œuvre, erreurs, confirmations, mises à jour, protection, widgets.
- [ ] Identité et services : audit des surfaces accessibles et liens, aucune réactivation de la communauté Redo, crédits et GPL préservés.
- [ ] Performances : démarrage, mémoire, défilement, lecture, cache, consommation sur appareil réel ; aucune promesse sans mesure.
- [ ] Régression : 23 tests de 0.2.4 plus sous-pages et menus ; installation par-dessus, migration, sauvegardes, permissions, thèmes, 320/390/768 dp, rotation, accessibilité, sources et mises à jour signées.
- [ ] Production : toutes les étapes précédentes documentées et validées avant APK officiel, tag ou publication.

Les moteurs natifs et clés de préférences existants sont conservés. Pas de suppression automatique d'une fonctionnalité ni de changement du schéma de données pour une refonte graphique.
