# Yomea 0.2.4 — chantier de finalisation

Base : 0.2.3 (versionCode 15), commit 010016bc8579245a4b8b39fbf06d67af9ae160b3. APK signé publié ; le propriétaire confirme les 12 tests. Le chantier est isolé sur une branche de validation : aucun build release 0.2.4 ni publication avant validation.

- Statistiques : écran éditorial Amethyst, mesures réelles, chapitres explicitement estimés, séries de jours globales, filtres et graphiques accessibles, chargement/erreur/réessai. Conserver le bilan annuel et les détails des œuvres.
- Réglages : catégories existantes, cartes natives et recherche, aucun changement de clés ou de fonctions.
- Import/sauvegarde : titres et périmètre ZIP explicites, nom réel du document, sélection, validation initiale des dépendances favoris/catégories, retour de démarrage et non de succès anticipé. Aucun changement de format.
- Extensions : carte du bundle actif, mise à jour signée manuelle et résultat réel, catalogue et liste existants. Aucun test de disponibilité fictif ni modification des parseurs.

## Validation avant production
CI debug et tests unitaires ; exécuter les tests instrumentés sur appareil à 320/390/768 dp, deux thèmes, texte agrandi, TalkBack, rotation ; comparer au prototype. Vérifier navigation, réglages persistants et recherche ; import ZIP correct/corrompu/annulé et sans catégories, restauration de sélection, sauvegarde locale et réimport ; extensions intégrées/téléchargées, indisponibilité réseau, mise à jour signée ; statistiques vides/chargement/erreur/filtres/lecture et bilan. Rejouer les 12 tests de la 0.2.3 et contrôler la consommation mémoire. La CI ne prouve pas les tests sur téléphone. Version de production et tag à préparer uniquement après ces contrôles. Aucun serveur communautaire réactivé.
