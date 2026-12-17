# Collection V3 — reconstruction d'après le prototype fourni

Référence visuelle : captures/library.png (390 × 844), prototype.html, fonction library().

- Les trois filtres Tout / Favoris / Téléchargés sont réunis dans la même page. Tout et Favoris utilisent les favoris réels comme dans la maquette ; les catégories personnalisées restent accessibles sur la même rangée et les préférences de visibilité sont conservées pour l'onglet Favoris.
- La page Téléchargés utilise le vrai fragment de fichiers locaux, avec les opérations existantes. Aucun téléchargement fictif.
- Le compteur indique les œuvres affichées (pas un total inventé lorsqu'une liste est paginée).
- Une composition de carte distincte remplace la carte de grille Redo pour Collection : couverture 2:3, rayon 15dp, bandeau sérif, titre et métadonnées réelles. Les indicateurs utiles restent présents.
- Recherche et options sont des commandes compactes plutôt qu'une barre de recherche entière. Elles constituent un écart fonctionnel par rapport à la capture, de même que les données et couvertures réelles.
- L'en-tête partagé reprend des marges de 22dp et un séparateur. Les préférences de mode liste/grille restent disponibles.

La comparaison sur téléphone n'a pas encore été réalisée. Les tests Android de mesures doivent être exécutés sur appareil ; la compilation CI ne les exécute pas. Le flou Liquid Glass réel et les autres écrans sont des chantiers distincts.
