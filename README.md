<p align="center">
  <img src="docs/logo.png" alt="RoomCraft 3D Logo" width="160" />
</p>

<h1 align="center">RoomCraft 3D</h1>

<p align="center">
  <strong>créé par Hervé D</strong><br/>
  Scanner 3D ARCore • Plans 2D cotés • Navigation & Décoration 3D pour Google Pixel 9 Pro
</p>

## Télécharger l'APK
Rendez-vous dans l'onglet **[Releases](https://github.com/gringo1er-rgb/roomcraft-3d/releases)** pour télécharger directement le dernier APK (`RoomCraft3D-v1.0.1.apk`) sur votre Pixel 9 Pro.

## Fonctionnalités
- **Scanner ARCore guidé** : détection sol/murs + Depth API, assistance d'angles droits 90°, mesures en direct (mètres & m²), placement des portes, fenêtres et calibration de la hauteur sous plafond.
- **Plan 2D interactif & Exports** : cotes automatiques, surface au sol et surface nette de murs à peindre, ajustement précis des longueurs de murs, déplacement des coins et du mobilier, export **PDF A4 coté**, **SVG vectoriel** et **3D `.OBJ`**.
- **Visite & Décoration 3D** :
  - Mode **Orbite (« maison de poupée »)** avec coupe automatique des murs avant.
  - Mode **Visite à pied (1re personne)** avec joystick virtuel et vision 360°.
  - 12 teintes de peintures murales (tous les murs ou mur d'accent), 6 sols procéduraux (parquets, carrelage, béton ciré, tomette, moquette) et 17 meubles 3D paramétriques.
  - Découpes réelles des portes et fenêtres vitrées.
- **2 pièces de démonstration** pré-chargées (*Salon Haussmannien* en L et *Chambre Cosy*).

## Compilation locale
```bash
./gradlew testDebugUnitTest assembleDebug
```
L'APK est généré dans `app/build/outputs/apk/debug/app-debug.apk`.
