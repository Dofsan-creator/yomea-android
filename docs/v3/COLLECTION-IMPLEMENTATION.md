# Collection V3 — première étape native

Référence : prototype.html, fonction library(), et DESIGN-SYSTEM.md.

- En-tête éditorial existant « Vos univers » et capsule V3 conservés.
- Catégories sous forme de pastilles sélectionnables, sans supprimer les menus de gestion.
- Compteur total des favoris distincts, observé dans Room. Il ne représente pas le nombre filtré de la catégorie active.
- Accès aux téléchargements via la liste locale existante (écran séparé pour préserver sa recherche, son tri et la gestion des fichiers).
- Typographie sérif des titres de grille de favoris, sans imposer la grille à ceux qui préfèrent les listes.
- Retrait du préchargement forcé ViewPager2 ; détachement du médiateur et de l'adaptateur à la destruction de la vue.

Limites : cette première étape ne reproduit pas encore un filtre unifié Tout/Favoris/Téléchargés dans la même grille. Les captures du prototype ne sont pas dans le dépôt. La compilation CI et la comparaison sur appareil doivent être validées. Les assertions de gonflage et de dimensions ne remplacent pas des tests instrumentés exécutés sur un téléphone.
