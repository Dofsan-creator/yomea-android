<img src="docs/yomea.png" width="96" alt="Logo de Yomea">

# Yomea pour Android

Lecteur de mangas et de bandes dessinées par **Dofsan Studio**. Yomea conserve la progression et les favoris de Kotatsu Redo, permet la lecture locale des archives et donne la priorité aux sources dans la langue de l’application.

**Version de développement 0.1.2** · Android 6 et plus · Kotlin · GPL-3.0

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

Pour les lectures hors connexion, choisir uniquement les œuvres dont le téléchargement est autorisé. La disponibilité d’une source dépend du fournisseur. L’édition de développement fonctionne avec les parseurs intégrés. La distribution des mises à jour signées reste à configurer.

## Origines

Projet indépendant dérivé de [Kotatsu Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) et de Kotatsu. Voir la [licence](LICENSE), les [crédits d’origine](README-UPSTREAM.md) et les [consignes de contribution](CONTRIBUTING.md). Les contenus restent soumis aux droits de leurs auteurs.
