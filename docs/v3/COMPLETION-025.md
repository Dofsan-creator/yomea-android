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

## État vérifié de la branche (17 décembre 2026)

- Base de travail : 80 fichiers modifiés et CI debug réussie au commit c0df0abfabbbba18ed6d832bf6afa27233f6e7bf, exécution 50097672974. Cette CI exécute les tests unitaires et assemble les tests instrumentés, mais ne les exécute pas sur un appareil.
- Optimisations ajoutées au commit c79a3fba75a5f964248811ec4c7bcb107bd9ed0f : cache mémoire Explorer LRU de 8 entrées sur appareil déclaré low-RAM, 24 autrement (limites initiales à mesurer), écriture temporaire unique et nettoyage des fichiers JSON seulement, vidage des caches de contenu sur onLowMemory. Trois tests unitaires du LRU. Ne touche pas aux favoris, téléchargements ou historiques.
- Le service communautaire hérité est bloqué par son client HTTP dédié ; les deux interrupteurs CommunitySettings retournent false ; SourceScoreSyncWorker ne réalise aucune requête et annule sa planification. Suppression du préchauffage du client, refus de créer une identité lors d'une requête authentifiée désactivée, masquage de la télémétrie dans Confidentialité et dans la recherche des réglages.
- Le dépôt des releases Android et la sélection des APK sont propres à Yomea. Les crédits upstream et LICENSE sont conservés. Le serveur de synchronisation choisi par l'utilisateur et les services de suivi tiers restent distincts de la communauté désactivée. Sentry est conditionné à une DSN configurée ; aucune garantie de capture réseau n'est fournie par une lecture statique.
- Le mécanisme de parsers reste épinglé à a02e9af9702ed6e32ca8616a12dbc045e2ccf166. Le contrôle de compatibilité, la signature et le retour au bundle intégré sont présents. Disponibilité réelle des sources et installation de bundle sur appareil non vérifiées ici. Ne pas annoncer que toutes les sources fonctionnent.

## Protocole de validation sur appareil

Avant de remplacer la 0.2.4 : sauvegarde ZIP vérifiée, puis relevé de référence sur le même téléphone. Après installation de la candidate signée (code 17), répéter les mêmes actions, même réseau, luminosité, source et chapitre. Ne pas désinstaller la version précédente ni effacer ses données. Noter les résultats observés, pas des estimations.

| Parcours | Critère de réussite |
| --- | --- |
| Réglages | Ouvrir chaque sous-page accessible, modifier puis rétablir une valeur, revenir, rechercher, vérifier persistance après redémarrage. |
| Lecteur manga | Appui long, chaque mode, signet, sauvegarde, rotation verrouillée/déverrouillée, double page, minuteur, correction couleur, paramètres avancés. |
| Explorer | Actualiser Pour vous et Top, changer de filtre pendant une requête, quitter/revenir, tester mode avion et reprise. Le bouton doit redevenir utilisable, le cache rester disponible. Résultats identiques possibles : ne pas simuler une nouveauté. |
| Lecteur texte | Ouvrir un livre disponible, changer police et thème, rechercher, surligner, ajouter une note, ouvrir dictionnaire et voix si disponibles. |
| Dialogues | Favoris, catégories, téléchargements, filtres, tris, sources alternatives, dossiers, erreurs, confirmations, protection, widgets, mises à jour. |
| Données | Sauvegarde, import, lecture hors connexion, conservation des historiques et favoris. |
| Sources | Échantillon de sources activées FR/EN et formats manga/manhwa/roman disponibles ; catalogue, recherche, fiche, chapitre, images ; tester une source indisponible et un bundle valide/invalide. |
| Apparence | Thèmes jour/nuit, portrait/paysage, 320/390/768 dp, police agrandie, TalkBack, réduction des animations. |
| Confidentialité | Pas de bouton communautaire actif ni de sollicitation de dons ; vérifier en réseau instrumenté l'absence de trafic hérité, hors services explicitement activés. |

## Mesures de performance reproductibles (Windows + ADB)

Sans réinitialiser les statistiques globales de la batterie ni effacer les données, exécuter à l'état comparable :
```powershell
cd D:\YomeaBuild
$adb = ".\sdk\platform-tools\adb.exe"
& $adb devices
& $adb shell dumpsys package com.dofsan.yomea | Select-String "versionName=|versionCode="
& $adb shell dumpsys meminfo com.dofsan.yomea
& $adb shell dumpsys gfxinfo com.dofsan.yomea
& $adb shell dumpsys batterystats com.dofsan.yomea
```
Noter PSS au repos après 60 secondes, après 10 minutes de lecture et après retour à l'accueil ; comparer les images lentes sur un parcours identique et les statistiques batterie sur une durée identique. Pour le démarrage à froid, seulement après avoir arrêté tout téléchargement et enregistré la lecture, utiliser `adb shell am start -W -S -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p com.dofsan.yomea` cinq fois et relever la médiane de TotalTime si disponible. Ne pas partager de journal brut contenant des URL, noms de comptes ou informations privées. Une amélioration n'est validée qu'après mesure ; une régression notable doit être expliquée et corrigée avant publication.

Le registre d'acceptation reste ouvert jusqu'aux vérifications réelles. Aucun workflow de distribution 0.2.5 ni tag public n'est activé par cette étape.
