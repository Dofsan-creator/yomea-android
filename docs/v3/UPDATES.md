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


## Préparation des candidats (chantier en cours)
La CI ordinaire utilise désormais les parseurs publics épinglés sans token personnel. Le workflow release-candidate.yml compile un vrai APK release non signé, séparé des artefacts debug. Il ne publie rien. La signature est manuelle (workflow_dispatch, sign=true, uniquement main après approbation et protection de l'environnement yomea-android-signing). Les clés ne sont pas accessibles au job de compilation; le job de signature ne clone pas et n'exécute pas le code du projet. Configurer, après validation de la branche :
- Variable de dépôt Android YOMEA_PARSERS_PUBLIC_KEY : clé publique EC, base64 X.509.
- Environnement yomea-android-signing : limiter à main, approbation du propriétaire. Secrets YOMEA_APK_KEYSTORE_B64 (base64 du PKCS12), YOMEA_APK_KEYSTORE_PASSWORD, variable YOMEA_APK_CERT_SHA256 (certificat DER, 64 hex). Le mot de passe de clé doit être celui du keystore PKCS12. Ne pas utiliser ces secrets dans le job de build.
- Le script tools/Initialize-YomeaKeys.ps1 crée localement les clés, sans écraser des clés existantes. Il produit deux fichiers publics distincts. Ne jamais copier les fichiers privés dans le dépôt.
- Avant signature de chaque candidat, vérifier que le versionCode est supérieur au dernier APK publié, qu'aucun tag de version n'existe déjà, et que le certificat est celui du canal officiel. Publier explicitement les artefacts signés seulement après validation et conserver les révisions source.
- La publication automatique des parseurs reste à préparer; les tâches existantes de génération et de signature sont utilisables localement. Aucune réparation de source dans ce chantier.

## Clé publique de Yomea
La clé publique EC générée par le propriétaire le 17 décembre 2026 est enregistrée dans `config/parsers-public-key.txt`. Les builds Yomea font confiance à cette clé et utilisent par défaut le répertoire GitHub Releases des parseurs. `PARSERS_BUNDLE_KEY=none` reste possible pour désactiver les mises à jour dans un build local. La CI release refuse une variable publique divergente. La clé privée reste uniquement chez le propriétaire; aucun secret de signature ni empreinte APK n'a été configuré ici. La distribution effective nécessite des bundles signés et une première version APK signée.

## Certificat APK officiel et maintenance CI
Empreinte SHA-256 du certificat public fournie par le propriétaire : `config/apk-certificate-sha256.txt`. Le candidat de distribution transporte cette empreinte et la signature finale est refusée si son certificat diverge. Une éventuelle variable YOMEA_APK_CERT_SHA256 doit être identique, mais n'est plus indispensable. Les workflows utilisent des actions dont les manifestes déclarent Node.js 24 (checkout v5, setup-java v5, Gradle v5, Android v4, upload-artifact v6, download-artifact v7). Java 17, Gradle 9 et le SDK du projet restent inchangés. Vérification sur CI requise. Les secrets privés restent à configurer.

## Stabilisation du build de distribution
L'exécution 49989841535 a échoué sur OutOfMemoryError (compilation Kotlin debug et release simultanée avec heap 4 Go). Le workflow candidat ne compile plus la variante debug et utilise un seul worker, sans parallélisme, avec heap 7 Go et metaspace 1536 Mo, exclusivement sur le runner CI. Les tests unitaires restent dans le workflow Android CI séparé. La version Gradle/Kotlin et les paramètres locaux ne changent pas. Délai maximal du build porté à 90 min, candidats obsolètes de la branche de travail annulés; main reste protégé. Validation release encore requise. L'échec HTTP 429 des parseurs est distinct et doit être retenté sans modifier les dépendances ni les sources.
