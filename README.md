<img src="docs/yomea.png" width="96" alt="Logo de Yomea">

# Yomea pour Android

Lecteur de mangas et de bandes dessinées par **Dofsan Studio**. Yomea conserve la progression et les favoris de Kotatsu Redo, permet la lecture locale des archives et donne la priorité aux sources dans la langue de l’application.

**Version 0.2.8** · [Télécharger](https://github.com/Dofsan-creator/yomea-android/releases/latest) · Android 6 et plus · Kotlin · GPL-3.0

## Reprendre le développement avec ChatGPT

Commencer par le [dossier de reprise](CONTEXTE-YOMEA.md), puis consulter le [bilan des tests](ETAT-YOMEA.md), la [direction visuelle](DESIGN-YOMEA.md) et l’[inventaire initial des sources françaises](docs/audit/index-fr.md). Ces documents datent de la 0.1.5 et décrivent l’historique du projet.

Les index se régénèrent depuis la racine Android avec Python 3.10 ou supérieur et le dépôt yomea-parsers voisin. Exécuter `python verification/index-yomea.py`.

## Nouveautés de la version 0.2.8

- **Hors connexion** : les catalogues, les fiches et les listes de chapitres déjà consultés restent accessibles sans réseau, pour toutes les sources.
- **Recherche** : une seule grille, les titres les plus proches d’abord. Les sources qui demandent une vérification sont signalées en bas de l’écran.
- **Cloudflare** : les sources bloquées sont vérifiées en arrière-plan après une recherche. Yomea ne coche jamais de case à la place du lecteur.
- **Recommandations** : la liste continue au fil du défilement.
- **Lecture sur le site** : les chapitres qu’une source ne laisse lire que sur son site s’ouvrent dans le lecteur.
- **Contenu adulte** : masqué sur les nouvelles installations, avec un filtre 18+ dans la Collection et l’Historique.

L’application et les [parseurs](https://github.com/Dofsan-creator/yomea-parsers) se mettent à jour séparément, depuis « À propos ».

## Compiler

Installer JDK 17 et le SDK Android 37. Les deux projets doivent être voisins. Le build utilise directement les parseurs de Yomea.

```sh
git clone https://github.com/Dofsan-creator/yomea-parsers.git
git clone https://github.com/Dofsan-creator/yomea-android.git
cd yomea-android
./gradlew :app:assembleDebug :app:testDebugUnitTest -PparsersVersion=1797365500
```

Sous Windows, utiliser `gradlew.bat`. L’APK se trouve dans `app/build/outputs/apk/debug/`. La variante de test utilise `com.dofsan.yomea.debug`. Conserver la clé locale de signature pour mettre à jour une installation de développement.

## Bibliothèque et sauvegardes

Avant la migration, exporter une sauvegarde ZIP depuis Redo. Importer une copie dans Yomea et vérifier les catégories et la progression. Les fichiers des chapitres restent distincts du ZIP. Conserver les originaux.

Pour les lectures hors connexion, choisir uniquement les œuvres dont le téléchargement est autorisé. La disponibilité d’une source dépend du fournisseur.

## Origines

Projet indépendant dérivé de [Kotatsu Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) et de Kotatsu. Voir la [licence](LICENSE), les [crédits d’origine](README-UPSTREAM.md) et les [consignes de contribution](CONTRIBUTING.md). Les contenus restent soumis aux droits de leurs auteurs.
