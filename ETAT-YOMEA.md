# Yomea · état vérifiable au 17 décembre 2026

Synthèse partageable du journal local. Le [dossier de reprise](CONTEXTE-YOMEA.md) relie cette synthèse au code et aux rapports. Les preuves privées restent sur le poste de développement.

## Historique court

| Version | Évolution |
|---|---|
| 0.1.2 | Audit français V2 et registre des anciens identifiants |
| [0.1.3](https://github.com/Dofsan-creator/yomea-android/commit/37fefefe6abc4142e773ea5565a32c16f2717c2f) | Identité visuelle, navigation et verrous de téléchargement |
| [0.1.4](https://github.com/Dofsan-creator/yomea-android/commit/fd549eae817caa3f9c934811233becc9440eeca3) | Accueil et Index V3 |
| [0.1.5](https://github.com/Dofsan-creator/yomea-android/commit/faa3f8321bacc614abfba647d6bdf0e1e5015af5) | Accueil indépendant, fil de lecture, Explorer et suppression du bouton flottant redondant |

## Observations du 16 décembre sur la 0.1.5

Compilation locale avec les parseurs du projet voisin. Dernière compilation corrective en 2 min 52 s. APK debug installé en mise à jour sur TECNO CH6i. Empreinte SHA-256 de cet artefact local uniquement, 9D1874E69274BE347E05D3D1FA31C311BA7F22E8C0BF4C4863A284C19547BC86. La clé de développement et le binaire restent locaux.

| Essai | Résultat | Portée |
|---|---|---|
| Tests unitaires Android | 1 079 réussis sur 1 095, 16 ignorés | Aucun échec dans la suite exécutée |
| YomeaAppearanceTest | 4 réussis | Gonflage des vues à 320, 360, 390 et 768 dp, police à 130 % sur 360 dp |
| ParsersBundleDeviceTest et SignedParserBundleTest | 2 + 1 réussis | Registre embarqué et scénario signé de test |
| OfflineArchiveTest et OfflineResumeTest | 3 + 1 réussis | Archives et interruption TCP locale. Une page tronquée est rejetée, puis les quatre pages des deux chapitres sont relues |
| Accueil et fil | Observés sur téléphone | Trois titres visibles sans doublon de reprise. Journal et Nouveautés accessibles. Retour depuis Nouveautés à revérifier |
| Explorer | Grille observée | Certaines couvertures étaient encore en attente |
| Rendu au repos | Après correction, aucune nouvelle image sur trois fenêtres d’environ deux secondes | Avant correction, 127 images en 2,125 s après défilement. Cette mesure courte ne permet pas de conclure sur le blocage signalé |
| Démarrage à froid | 7,308 s sur un essai | Refaire plusieurs mesures et isoler les coûts de démarrage |

Les 11 tests instrumentés regroupent les cinq classes ci-dessus. Le rapport HTML V3 concerne uniquement la maquette. Un essai distinct antérieur PepperOfflineTest a relu et décodé 5 puis 7 pages de deux épisodes de [Pepper&Carrot de David Revoy](https://www.peppercarrot.com/fr/), sous CC BY 4.0, dans une archive CBZ sans client réseau. Il ne couvre pas toute la file WorkManager.

## Reproduire sur un environnement de test

JDK 17, SDK Android 37, deux clones voisins selon le [README](README.md). Vérifier le projet sélectionné dans settings.gradle si un ancien dossier kotatsu-parsers-redo-master est également présent. Le mode --offline nécessite des dépendances déjà téléchargées. La propriété yomeaBundleTest est réservée au banc de test.

~~~sh
cd yomea-android
./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency kotatsu-parsers-redo -PparsersVersion=1797365500
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest -PyomeaBundleTest --continue --max-workers=2 -PparsersVersion=1797365500 --no-daemon
cd ../yomea-parsers
./gradlew test --tests '*FrenchSourcesTest' --tests '*PepperCarrotFrTest' --tests '*LireScan*UtilsTest' --tests '*ParsersBundleTest' checkParsersBundle -PparsersVersion=1797365500
~~~

Sous Windows utiliser gradlew.bat. Contrôler la substitution par un projet local dans dependencyInsight. Lire les XML sous app/build/test-results/testDebugUnitTest et build/test-results/test dans leurs dépôts respectifs. Compiler les tests instrumentés ne les exécute pas. Sur un appareil de test isolé avec les deux APK installés, vérifier le runner avec adb shell pm list instrumentation, puis sélectionner les cinq classes du tableau dans Android Studio. Le [contrôle visuel](verification/Accueil-Yomea.ps1) exige une interface française en portrait et plusieurs lectures locales.

## Travail restant par chantier

1. Sources. Reprendre les contrôles individuels autorisés via [l’index français](docs/audit/index-fr.md). Distinguer une réponse réseau, une liste de chapitres et une lecture complète.
2. Extensions. Finaliser la distribution signée indépendante et tester une vraie mise à jour, le rejet d’une signature invalide et le retour à la dernière version valide en environnement de livraison.
3. Téléchargements. Le fonctionnement a été confirmé par l’utilisateur. Documenter séparément le redémarrage du téléphone en mode avion, le manque de place, l’annulation, le Wi-Fi uniquement et la reprise dans la file Android.
4. Stabilité. Rejouer de longues sessions, le retour au premier plan, les rotations et les changements d’onglet. Le blocage antérieur reste à surveiller.
5. Design actif. Comparer Collection puis les autres écrans à la [matrice V3](DESIGN-YOMEA.md). Contrôler les deux thèmes, les grandes polices, TalkBack, la réduction des animations, les erreurs et les états vides.
6. Import. Migration confirmée par l’utilisateur. Compléter les cas de réimport, ZIP endommagé, source absente, annulation et restauration transactionnelle. Étudier les fichiers de chapitres séparément.
7. Sobriété. Mesurer trafic, cache et batterie sur appareil modeste. Vérifier les appels hérités et le consentement.
8. Livraison. Recompiler depuis les deux clones propres, contrôler la signature de production, les licences, la coexistence et la mise à jour sans perte de données.
