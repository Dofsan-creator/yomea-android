# Yomea — direction du 17 décembre 2026

Nouvelle application Android native Dofsan Studio, moteurs techniques Redo conservés sous GPL-3.0. Prototype Amethyst V3 et ses 16 captures comme contrat visuel, aucun simple rethème. Données réelles, seule marque Yomea.

## Ordre
1. Démarrage et identité : assistant inédit, composants propres. Le prototype ne couvre pas l'assistant; cinq étapes (bienvenue, thème clair/sombre/système, langues, formats, importation facultative).
2. Accueil, Explorer, Collection, Nouveautés et Index : structures du prototype, pas seulement couleurs.
3. Fiche, lecteur, historique.
4. Téléchargements, profil, statistiques, réglages, importation, sauvegarde.
5. Gestionnaire des extensions et mise à jour indépendante signée.
6. Tests sur appareil, migration, performances, accessibilité, modes clair/sombre.

## Parseurs
Inclure les parseurs actuels dès installation. Conserver leurs identifiants et le commit épinglé. Aucun audit individuel des sites durant la reconstruction. Le mécanisme existant de bundles signés doit rester indépendant de l'APK, avec fallback intégré. URL de production et clé publique Yomea configurées; aucune clé privée dans le dépôt. Distribution 0.1.7 et bundle API2 publiés et validés par le propriétaire sur téléphone le 17 décembre. Tester mise à jour compatible, signature invalide, hors ligne. Réparer les sources après finalisation, sans recompilation APK pour un bundle compatible.

## Validation
Chaque écran : build vert, fonctions réelles, mesures 320/390/768 dp, clair/sombre et texte agrandi, captures comparées au prototype et validation utilisateur. Une compilation seule ne prouve pas la fidélité. Collection compilée mais non validée visuellement. Accueil et Nouveautés encore à reconstruire. Assistant : nouveau parcours plein écran, choix appliqués avant toute restauration, anciennes opérations conservées. Tests sur appareil encore nécessaires. Aucun merge dans main.

## Priorité confirmée
La refonte native Amethyst V3 reste le chantier principal. Le serveur communautaire indépendant Yomea est reporté après la finalisation complète de l'application; ne pas réactiver le serveur Redo. Page À propos : identité Dofsan Studio, liens Yomea, licence et crédits, alertes de versions stables; aucun lien Discord ou traduction Redo présenté comme officiel.
