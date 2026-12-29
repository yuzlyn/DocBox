# DocBox · BoîteDoc

[![API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)](https://android-arsenal.com/api?level=26)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.02.01-blueviolet.svg)](https://developer.android.com/develop/ui/compose)
[![Mochi Compose](https://img.shields.io/badge/Mochi%20Compose-0.6.6-147A82.svg)](https://github.com/feice11/mochi-compose)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

DocBox est un carnet Markdown et une liseuse pour Android, Windows, ChromeOS et Linux. Vos fichiers restent sur votre appareil. Écrivez à l’horizontale ou à la verticale, prévisualisez le texte et exportez vos notes.

[繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [English](README.md)

## Installer une version publiée

| Plateforme | Téléchargement | Installation |
| --- | --- | --- |
| Android 8.0 ou version ultérieure | [DocBox 2.4.12 APK](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-2.4.12.apk) | Ouvrez l’APK et choisissez **Mettre à jour** depuis la version 2.4.11 ou depuis une version de test de DocBox 2.4.12. Conservez l’application déjà installée. |
| Windows x64 | [Programme d’installation de DocBox 0.1.15](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-Setup-0.1.15-x64.exe) | Lancez le programme, puis recherchez **DocBox** dans le menu Démarrer. Le service local, Java et la base H2 sont inclus. |
| ChromeOS / Linux | [DocBox PWA 2.4.12 (.tar.gz)](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz) | Nécessite Bash et Node.js 20 ou une version ultérieure. Suivez les étapes ci-dessous. |

[Notes de version](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.12) · [Sommes de contrôle SHA-256](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt)

La version Android 2.4.12 (code 272) utilise le même certificat de débogage que la version 2.4.11. Sous Windows, le certificat de test autosigné peut déclencher un avertissement concernant un éditeur inconnu. Avant l’installation, comparez le résultat de `Get-FileHash .\DocBox-Setup-0.1.15-x64.exe` au fichier `SHA256SUMS.txt` publié avec la version.

## Nouveautés de la version 2.4.12

- **Dossiers volumineux.** Si l’accès en lecture au dossier est permanent, DocBox crée des liens vers les fichiers MOBI et AZW3 d’origine et affiche les tomes avant de charger les couvertures. Conservez les fichiers et les autorisations. Relancez l’analyse après avoir ajouté des tomes.
- **Bandes dessinées.** Correction de l’ouverture des livres qui contiennent à la fois une version MOBI classique et une version KF8. Les pages composées d’une seule image s’adaptent à l’écran sans déformation. Touchez un bord pour tourner la page.
- **Chargement.** Un indicateur apparaît à l’importation d’un dossier et à l’ouverture d’un livre. Il respecte le réglage de réduction des animations. Les copies déjà importées restent accessibles directement.

<p align="center">
  <img src="docs/screenshots/android-online-search.png" width="21%" alt="Recherche en ligne et bouton Page suivante sur Android">
  <img src="docs/screenshots/windows-library.png" width="70%" alt="Bibliothèque Windows en mode couvertures">
</p>

## ChromeOS et Linux

Sur ChromeOS, activez l’environnement de développement Linux et copiez l’archive dans **Fichiers Linux**. Installez Node.js LTS, puis exécutez ces commandes depuis le dossier contenant l’archive.

```sh
tar -xzf DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.12-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

Pour mettre à jour la PWA, relancez le programme d’installation et actualisez l’onglet d’origine. Lancez `docbox` pour accéder aux sources en ligne via le service local.

Si `~/.local/bin` figure dans votre PATH, lancez `docbox`. ChromeOS ouvre Chrome et Linux ouvre le navigateur par défaut. Le service local écoute sur `127.0.0.1:4477`. Gardez le même profil de navigateur et la même adresse pour retrouver vos notes et vos livres. Exportez les notes importantes avant d’effacer les données du site.

L’éditeur prend en charge l’écriture sur toute la largeur, la numérotation verticale avec retour à la ligne et l’export local en Markdown, TXT, DOCX ou PNG. Pour enregistrer un PDF, choisissez Imprimer.

[Guide](https://github.com/yuzlyn/DocBox/blob/chromeos-port/chromeos/README.md) · [Paramètres](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-tablet.png) · [Panneau de mise en forme](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-format.png)

## Édition sous Windows et sur tablette

Dans l’éditeur, faites un clic droit ou appuyez sur `Maj+F10` pour insérer un lien, un tableau, un bloc de code, une formule ou un horodatage. Pour mettre du texte en forme, sélectionnez-le d’abord. Les deux sens d’écriture permettent un déplacement fluide du curseur et le centrage des caractères dans la grille. Sous Windows, `F11` active la lecture en plein écran. DocBox retrouve votre position à la réouverture d’un livre. **Paramètres → À propos** affiche la version et permet d’ouvrir le projet dans votre navigateur.

Sous Windows, ouvrez **Paramètres → Soutenir l’auteur** et choisissez WeChat Pay ou Alipay pour agrandir le code QR.

Le [code Windows et les instructions de compilation](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-frontend) ainsi que le [service local](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-backend) se trouvent sur la branche `desktop-port`. La suite de ce README présente l’application Android de la branche `main`.

## Fonctionnalités Android

Choisissez un dossier de notes avec le sélecteur du système. Room conserve le contenu des notes, les métadonnées et les brouillons sur l’appareil. Aucun compte ni synchronisation ne sont nécessaires. La recherche de mises à jour et les sources en ligne sont facultatives. Les livres importés individuellement restent dans le répertoire de l’application.

### Écriture

- **Markdown avec aperçu en direct.** Le moteur markdown-it en mode GFM gère les tableaux, listes de tâches, notes de bas de page, `==surlignages==`, `~indices~`, `^exposants^`, listes de définitions et blocs d’attributs. La WebView intégrée assure la coloration syntaxique et le rendu des formules MathJax.
- **HTML intégré.** Les balises `<br>`, `<span style="…">`, `<u>`, `<kbd>` et `<details>` sont rendues comme dans l’aperçu de VS Code. L’aperçu filtre les scripts, les iframes, les gestionnaires d’événements et les adresses `javascript:`. Le texte source reste intact.
- **Enregistrement automatique.** Room conserve un brouillon environ 400 ms après la dernière frappe. Le fichier `.md` est enregistré environ une seconde plus tard, puis à nouveau au passage en arrière-plan. En cas d’arrêt imprévu, DocBox restaure le brouillon au prochain démarrage.
- **Écriture horizontale ou verticale.** À la verticale, le texte se lit de haut en bas et de droite à gauche. Le pas des caractères (1,2 em) et celui des colonnes (1,72 em) sont distincts. La ponctuation fermante reste en fin de colonne. Une ligne répartie sur plusieurs colonnes conserve son numéro.
- **Papier quadrillé ou ligné.** Le guide couvre toute la zone d’écriture. La grille de l’image exportée reprend les dimensions de celle de l’éditeur. À la verticale, même les cases vides restent alignées d’une colonne à l’autre.
- **Deux présentations.** Choisissez une mosaïque ou une liste. Chaque ligne de la liste affiche un extrait et la date. Dans les deux modes, le format d’origine apparaît à la fin du titre.
- **Tri par titre, création ou modification.** Le tri par titre est le réglage par défaut. Il ignore la casse et départage les titres identiques par l’identifiant de la note. La date de création correspond à la première détection du fichier par DocBox et reste identique lors des analyses suivantes.
- **Annuler et rétablir.** Après chaque opération, l’éditeur ramène le curseur dans la zone visible.
- **Plein écran.** Touchez le bouton à droite de la barre inférieure pour masquer la barre du haut. Touchez-le à nouveau ou utilisez Retour pour la rétablir.

### Ouverture et importation de fichiers

- **TXT et livres numériques.** Importez un livre depuis la bibliothèque ou choisissez DocBox dans le menu **Ouvrir avec** d’une autre application. DocBox lit les fichiers TXT par sections, sans conversion en Markdown. Les encodages pris en charge sont UTF-8, GB18030 et UTF-16 avec indicateur d’ordre des octets (BOM).
- **PDF.** Le moteur PDF intégré à Android affiche la mise en page originale. Les anciennes notes issues d’un PDF permettent toujours d’ouvrir le fichier source si le lien est valide.
- **Word.** Ouvrez un fichier `.docx`, modifiez le texte des paragraphes et des cellules de tableau, puis enregistrez une copie au format `.docx`. L’ancien format `.doc` et la modification de la mise en page ne sont pas pris en charge.
- **Markdown et HTML.** DocBox importe les fichiers `.md`, `.markdown` et HTML sous forme de notes. La conversion HTML conserve les titres, les listes, les liens et les blocs de code.

### Bibliothèque et liseuse

- **Sources en ligne.** Aucune source n’est préinstallée. Dans **Bibliothèque → ＋ → Ajouter une source**, collez une adresse HTTPS d’abonnement, un catalogue OPDS ou du JSON, ou importez un fichier JSON. Confirmez pour ajouter toutes les entrées compatibles. Dans **Paramètres → Bibliothèque → Gérer les sources**, activez la recherche prioritaire pour inclure une source parmi les 32 sélectionnées par défaut. Vous pouvez rechercher des livres, lire en ligne et télécharger des livres entiers, des volumes, des chapitres ou des bandes dessinées. Consultez le [guide et les exemples](docs/sources/README.md). Dans **Gérer les sources**, choisissez une source, touchez **Connexion**, vérifiez l’adresse, puis touchez **Vérifier dans le navigateur**. **Rechercher dans le navigateur** reprend votre recherche. **Ouvrir l’accueil** ouvre le site sans transmettre les mots-clés. Les connexions au navigateur et à DocBox sont indépendantes.
- La bibliothèque affiche les livres TXT, EPUB, MOBI, AZW3 et FB2 et mémorise la progression pour chacun.
- **BD en PDF.** Dans la bibliothèque, choisissez **＋ → Ajouter un dossier** pour sélectionner une série. Avec un accès permanent au dossier, DocBox lit les PDF sur place. Conservez les originaux et l’autorisation. Ouvrez le dossier pour parcourir les tomes par numéro et actualisez-le pour ajouter les nouveautés. Touchez le centre de la page puis **Mise en page** pour choisir la lecture page par page, le défilement vertical ou horizontal et le sens de lecture. Chaque tome conserve sa page et ses réglages. Dans **Paramètres → Bibliothèque → Réglages de lecture par défaut**, choisissez le mode de lecture et les marges séparément pour les PDF et les livres numériques. Pour les mangas, choisissez **Pages**, activez **De droite à gauche** et réglez la marge sur 0. Les réglages propres à chaque tome sont conservés.
- **Retour à la bibliothèque.** À la fermeture du livre, vous retrouvez votre position dans la liste ou la grille de couvertures.
- La liseuse propose une lecture horizontale ou verticale, par pages ou par défilement. Réglez la taille du texte, l’interligne, les marges et la teinte du papier issue de Monet.
- Les polices et les fonds importés sont aussi disponibles dans la liseuse.
- **Réglages propres à chaque livre.** Les modes horizontal et vertical mémorisent séparément la police, la taille du texte, l’interligne, les marges, le thème et le mode de défilement. Les réglages des autres livres restent inchangés.
- **Recherche hors ligne.** Faites un appui long sur un mot anglais, touchez **Rechercher**, puis choisissez **ANG–CHI**. La première recherche charge le nouveau dictionnaire et conserve vos dictionnaires importés. Certaines entrées proposent des explications en chinois ou des exemples.
- **Dictionnaire anglais–chinois hors ligne.** Le dictionnaire intégré compte 405 538 entrées. Cherchez `bank` pour lire les explications en chinois et les exemples bilingues qui distinguent 銀行 (banque) de 河岸 (rive). Certaines entrées indiquent aussi la forme de base, par exemple `run` pour `ran`.
- **Appui prolongé.** Maintenez le doigt sur un livre pour sélectionner un ou plusieurs titres. La barre supérieure affiche leur nombre et les actions de partage et de suppression. Le partage envoie les fichiers originaux sans les convertir ni créer de copie temporaire. La sélection préalable à la suppression conserve la hauteur des cartes.
- **Présentation.** Alternez entre grille et liste. Si vous masquez les couvertures, DocBox garde leur style pour le prochain affichage.

### Partage et exportation

- Exportez en Markdown ou en texte brut. Choisissez Word (`.docx`) pour conserver le sens d’écriture et les guides modifiables. L’espacement peut varier selon le logiciel utilisé.
- Les PDF et les PNG respectent le sens d’écriture et la grille de la note, y compris à la verticale.
- Les images PNG peuvent inclure une carte de profil. À l’horizontale, l’avatar se place à gauche du pseudonyme, de l’adresse électronique et du profil GitHub, répartis sur trois lignes. À la verticale, l’avatar se trouve au-dessus des trois colonnes. Le panneau de partage mémorise la position de la carte, les champs choisis et la visibilité de l’avatar. Les longues notes verticales se prolongent vers la gauche.
- Markdown et texte brut affichent la carte sur trois lignes. Le PDF reprend les informations sans l’avatar.

### Statistiques de lecture

- La durée de lecture, les livres lus et les fichiers modifiés sont comptabilisés sur l’appareil.
- Une carte d’activité annuelle accompagne les classements des livres et des fichiers.
- La page affiche votre pseudonyme et votre avatar. Désactivez chaque catégorie séparément dans les paramètres ou coupez toutes les statistiques pour arrêter l’enregistrement.

### Apparence

- Mochi Compose propose les couleurs du fond d’écran avec Monet, une couleur de base personnalisée ou les palettes Catppuccin (Latte, Frappé, Macchiato et Mocha). Le mode sombre et la forme des cartes sont réglables.
- Importez des polices `.ttf` ou `.otf` et choisissez séparément celles de l’éditeur et de la liseuse. Vous pouvez supprimer les polices importées.
- Pour le fond des notes, choisissez Monet, une couleur unie ou une image. Vous pouvez importer plusieurs images et imposer un texte clair ou sombre.
- Quatre langues sont disponibles : 繁體中文, 简体中文, English et Français. Changez de langue à tout moment ou suivez celle du système. Ce choix s’applique aussi aux messages d’erreur.
- La rubrique **Aide** affiche ce README hors ligne dans la langue de l’application. Les liens en haut de la page permettent de changer la langue de l’article sans modifier celle de l’interface.
- En mode paysage dès 840 dp, une barre latérale fixe de 256 dp regroupe la navigation, la recherche, la présentation, le tri et la carte de profil. Elle reste visible dans les paramètres, l’aide, la page de l’auteur et les statistiques. Sur téléphone et en mode portrait, la navigation passe par la barre supérieure et le tiroir. La mosaïque occupe toute la largeur et la liste passe à deux colonnes lorsque l’espace le permet.
- À l’ouverture d’une note, la grille et la barre latérale restent en place et le texte garde sa taille. Sur téléphone, la carte touchée s’agrandit. Sur tablette, l’éditeur glisse dans le volet de droite.
- Les notes et livres de la première page apparaissent en fondu. Les suivants s’affichent directement au défilement. Modifier le tri ramène à la première ligne.
- En mode animations réduites, les lignes des paramètres restent fixes et le curseur se déplace instantanément sans clignoter.
- Six glyphes d’icône sont disponibles dans les paramètres. L’écran de démarrage reprend l’icône, la palette et le mode clair ou sombre en cours.

## Compilation pour Android

Prévoyez un JDK 17 ou plus récent et le SDK Android avec la plateforme 37 et ses outils de compilation.

```bash
git clone https://github.com/yuzlyn/DocBox.git
cd DocBox
./gradlew assembleDebug
```

Lancez `./gradlew check --continue` pour vérifier le formatage, exécuter Android Lint et lancer les tests unitaires. `./gradlew spotlessApply` formate les fichiers Kotlin et Java. Pour la prévisualisation, lancez `npm ci` puis `npm test` dans `preview-engine`. Dans les répertoires de l’interface Windows et de ChromeOS, utilisez `npm run lint` pour vérifier le code et `npm run format:fix` pour le formater.

`./gradlew connectedDebugAndroidTest` lance les tests instrumentés, notamment les tests de rendu qui écrivent des exemples PNG et PDF dans le dossier externe de l’application.

La compilation `./gradlew assembleRelease` utilise le magasin de clés de débogage défini dans `app/build.gradle.kts`. Utilisez votre propre magasin de clés avant toute autre publication.

## Technologies

| Catégorie | Technologie |
|---|---|
| Langage | [Kotlin](https://kotlinlang.org) 2.2.10 |
| Interface | [Jetpack Compose](https://developer.android.com/develop/ui/compose) (BOM 2026.02.01) + [Mochi Compose](https://github.com/feice11/mochi-compose) 0.6.6 |
| Navigation | MochiNavigator + MochiNavHost |
| Architecture | MVVM, `ViewModel` + `StateFlow` |
| Rendu Markdown | [markdown-it](https://github.com/markdown-it/markdown-it) 14 + [highlight.js](https://highlightjs.org) + [MathJax](https://www.mathjax.org), intégrés au moteur de prévisualisation WebView |
| Accès aux fichiers | [Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider) (DocumentFile) 1.0.1 |
| Données locales | [Room](https://developer.android.com/training/data-storage/room) 2.8.5, [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) 1.1.7 |
| Extraction de texte PDF | [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 |
| Affichage PDF | [Android PdfRenderer](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer) |
| Édition Word | [Apache POI for Android](https://github.com/centic9/poi-on-android/releases/tag/5.2.5-4) 5.2.5-4 |
| Couleurs | [material-kolor](https://github.com/jordond/materialkolor) 4.1.1 |
| Compilation | Gradle 9.4.1, AGP 9.2.1, KSP 2.3.16, catalogue de versions |

## Arborescence du projet

```
app/src/main/java/com/yuzlyn/mdeditor/
├── MainActivity.kt              # Point d’entrée, historique de navigation, transitions
├── data/
│   ├── local/                   # Base Room, DAO, entités, migrations
│   ├── repository/              # Notes et règles de fusion
│   ├── settings/                # AppSettings dans DataStore
│   ├── preview/                 # Palette et paramètres de l’aperçu
│   ├── profile/                 # Profil utilisé sur la carte de partage
│   ├── book/                    # Lecture EPUB, MOBI et FB2, état de la liseuse
│   ├── importer/                # Lecteurs DOCX, PDF et HTML
│   ├── export/                  # Export DOCX, PDF et PNG, carte de partage
│   ├── fonts/                   # Importation de polices
│   ├── backgrounds/             # Fonds des notes
│   └── stats/                   # Statistiques de lecture et d’écriture
├── ui/
│   ├── component/               # Éditeur vertical, cellules et guides d’écriture
│   ├── i18n/                    # Textes et aide en quatre langues
│   ├── navigation/              # Destinations NavKey
│   ├── screen/                  # Éditeur, bibliothèque, paramètres, profil et aide
│   ├── reader/                  # Liseuse
│   ├── stats/                   # Statistiques et paramètres associés
│   ├── theme/                   # Couleurs, typographie, espacements et icône
│   └── viewmodel/               # Gestion de l’état des écrans

app/src/test/                    # Tests JVM
app/src/androidTest/             # Tests instrumentés et tests de rendu
preview-engine/                  # Sources du moteur de prévisualisation WebView
icon-samples/                    # Génération d’icônes et exemples
tools/                           # Scripts de création de livres de test
```

## Données et confidentialité

- Les notes sont des fichiers `.md` dans le dossier choisi. Ils restent en place après la désinstallation.
- Les titres, étiquettes, mises en page, brouillons, statistiques et livres importés individuellement sont conservés dans le dossier privé de l’application.
- La vérification manuelle des mises à jour demande à GitHub le numéro de la dernière version. Les sources en ligne utilisent le réseau lors des importations par URL, des actualisations, des recherches, du chargement des couvertures, de la lecture et des téléchargements. Vérifiez l’origine HTTPS affichée avant de saisir vos identifiants. Chaque session de source reste en mémoire. La saisie reste locale. Une recherche en ligne ou un test peut envoyer les mots-clés aux sites choisis.

## Licence

DocBox est un logiciel libre. Vous pouvez le redistribuer ou le modifier selon les termes de la licence publique générale GNU publiée par la Free Software Foundation, version 3 ou, à votre choix, toute version ultérieure.

DocBox est distribué dans l’espoir qu’il sera utile, mais SANS AUCUNE GARANTIE, y compris sans garantie implicite de qualité marchande ou d’adéquation à un usage particulier. Consultez la [licence publique générale GNU](LICENSE) pour plus de renseignements.

Copyright (C) 2025 Yuzlyn.

Les polices, dictionnaires, scripts JavaScript et exemples fournis restent soumis à leurs licences respectives. Consultez les [mentions relatives aux tiers](THIRD_PARTY_NOTICES.md) et les [textes complets](licenses/).

---

<p align="center">
  <sub>Par <a href="https://github.com/yuzlyn">Yuzlyn</a></sub>
</p>
