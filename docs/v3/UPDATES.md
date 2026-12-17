# Distribution indépendante Yomea

Les deux dépôts sont publics. Aucun token dans l'APK. Ne pas publier les APK debug éphémères des Actions. Canal officiel : package com.dofsan.yomea, build release, même certificat APK permanent. Les builds debug actuels sont un autre package (.debug) : migration initiale par sauvegarde/restauration, sans désinstaller l'ancien avant vérification. Aucun déploiement n'est lancé par ce commit.

## Application
Une release GitHub non brouillon, non prerelease, tag vX.Y.Z, asset yomea-<versionCode>.apk (code Android strictement croissant). GitHub doit renseigner digest sha256 de l'asset. L'application lit l'API Releases publique, compare versionCode, vérifie taille, SHA-256, package et certificat de l'APK, puis propose l'installateur Android. Permission d'installation depuis Yomea et confirmation utilisateur nécessaires. Aucun secret d'accès. La version APK est configurable par -PyomeaVersionCode et -PyomeaVersionName. Exemple premier build release code 7 / 0.1.6, suivant 8 / 0.1.7. Chaque code publié doit être unique et croissant; pas d'asset remplacé sous une ancienne version. Ne pas confondre compilation réussie et mise à jour validée.

## Signature APK
Le propriétaire génère et conserve une clé permanente hors du dépôt (keytool -genkeypair -keystore <chemin-hors-git>/yomea-release.p12 -storetype PKCS12 -alias yomea -keyalg RSA -keysize 3072 -validity 10000). Mot de passe saisi localement, jamais dans le chat ni Git. Garder une sauvegarde hors ligne. Construire :app:assembleRelease avec les parseurs épinglés; signer l'APK aligné avec apksigner (SDK 35.0.0), vérifier avec apksigner verify --print-certs. Publier seulement après approbation et fournir le code source correspondant GPL. La CI debug actuelle ne signe pas les distributions. Une future chaîne de signature CI doit être limitée à un environnement de confiance, séparée des tests non fiables.

## Parseurs
La base actuelle reste intégrée. Le répertoire public prévu est https://github.com/Dofsan-creator/yomea-parsers/releases/download/parsers-bundle . Générer la clé EC propre au projet dans le dépôt local des parseurs avec ./gradlew generateParsersSigningKey -PkeyFile=<chemin-hors-git>/parsers-signing-key.pem (voir docs/BUNDLE.md). Le public X.509 base64 est passé à l'APK via PARSERS_BUNDLE_KEY ou parsers_bundle_key dans local.properties ; le privé reste hors Git ou dans un environnement CI protégé pour la signature. Tant que la clé publique n'est pas fournie, le mécanisme reste désactivé et les parseurs embarqués fonctionnent. Manifeste et bundle compatibles signés sont distribués indépendamment via la release parsers-bundle. Ne pas utiliser les clés ou le serveur Redo. Les mises à jour de contrat API incompatibles exigent une nouvelle APK. L'audit des sources individuelles reste reporté.

## Validation indispensable
1. Première installation signée, sauvegarde et reprise de données.
2. Publication de deux builds avec même package/certificat et codes croissants, téléchargement et installation depuis Yomea sans perte.
3. Rejet d'APK altéré, de mauvais certificat/package/code; état réseau indisponible.
4. Installation de deux bundles signés compatibles, refus d'une signature invalide, fallback intégré et conservation des identifiants.
Aucune publication ou configuration de secrets n'a été effectuée dans ce lot.
