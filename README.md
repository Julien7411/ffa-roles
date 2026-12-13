# FFARoles — plugin FFA avec 20 rôles

Plugin Paper (serveurs 26.1 → 26.3). Il contient :
- 20 rôles issus de plein d'univers (voir `src/main/resources/roles.yml`), avec 2 compétences chacun
- un menu de choix de rôle, des kits, un respawn instantané, une protection de spawn
- des statistiques (kills, morts, série), un classement `/top`, un scoreboard
- 24 types de compétences déjà codés (dash, projectile, soin, piège, téléportation, clones, gel, vol...)

## 1. Obtenir le fichier .jar (sans rien installer)
1. Crée un dépôt GitHub (gratuit) et envoie-y tout le contenu de ce dossier.
2. Va dans l'onglet **Actions** : la compilation se lance toute seule (ou clique sur « Build du plugin » > « Run workflow »).
3. Quand c'est vert, ouvre l'exécution et télécharge **FFARoles** en bas (c'est un zip qui contient le .jar).

Si la compilation échoue : copie-colle l'erreur à Claude, elle se corrige en quelques lignes.
(`gradle.properties` contient la version de Paper et de Java à utiliser.)

## 2. Installer sur le serveur
1. Serveur **Paper** 26.3 (ou 26.1 / 26.2).
2. Mets dans `plugins/` : `FFARoles.jar`, **ViaVersion** et **ViaBackwards** (pour accepter les joueurs de 1.21.11 à 26.3).
3. Lance le serveur, puis en jeu : `/ffa setspawn` à l'endroit de ton arène.

## 3. Jouer
- Barre d'inventaire : slots 1-6 = kit, slot 7 = compétence 1, slot 8 = compétence 2, slot 9 = menu des rôles. Clic droit pour utiliser.
- Commandes : `/role [id]`, `/stats [joueur]`, `/top`, `/ffa setspawn`, `/ffa reload` (admin).

## 4. Créer un nouveau rôle
Ouvre `plugins/FFARoles/roles.yml`, copie un bloc de rôle, change son identifiant et ses valeurs
(vie, kit, 2 compétences parmi les types listés en haut du fichier), puis `/ffa reload`.
Option : `icone: DIAMOND_SWORD` pour choisir l'icône dans le menu.

## 5. Modèles 3D (plus tard)
Ce plugin gère le jeu. Les modèles 3D se font avec Blockbench + ModelEngine/ItemsAdder, qui se brancheront dessus.
