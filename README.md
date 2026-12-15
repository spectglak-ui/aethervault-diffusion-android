# AetherVault Diffusion for Android

<img width="6912" height="1631" alt="Design sans titre (2)" src="https://github.com/user-attachments/assets/c1cee8f7-c600-4f44-8e2b-ec26f45df870" />

**AetherVault Diffusion for Android** est l’application compagnon mobile de [AetherVault Media](https://github.com/spectglak-ui/aethervault-media), le centre multimédia disponible sur **Windows, Linux et macOS**.

Elle permet d’accéder depuis un appareil Android à la fonction **Diffusion** d’AetherVault Media, sans avoir à utiliser le navigateur mobile classique. Il suffit de scanner le QR code affiché par le logiciel ou de saisir manuellement l’adresse de diffusion : l’application ouvre alors le flux dans une interface pensée pour une utilisation sur Android.

## Fonctionnalités

- **Connexion par QR code** : scannez directement le QR code de diffusion affiché dans AetherVault Media.
- **Connexion manuelle** : saisissez l’adresse IP et le port du serveur de diffusion.
- **Mémorisation de l’adresse** : la dernière adresse utilisée est conservée pour faciliter les connexions suivantes.
- **Affichage intégré** : le flux s’ouvre dans une WebView intégrée à l’application.
- **Mode immersif** : les barres système Android sont masquées pendant la diffusion afin de laisser davantage de place au contenu.
- **Lecture multimédia** : prise en charge du mode plein écran vidéo et maintien de l’écran allumé pendant la diffusion.

## Utilisation

1. Lancez **AetherVault Media** sur votre ordinateur (Windows, Linux ou macOS).
2. Activez ou ouvrez la fonction **Diffusion** depuis le logiciel.
3. Sur votre appareil Android, lancez **AetherVault Diffusion**.
4. Choisissez l’une des deux méthodes de connexion :
   - **Scanner un QR code** : autorisez l’accès à l’appareil photo, puis scannez le QR code affiché par AetherVault Media.
   - **Saisir une adresse** : entrez l’adresse de diffusion, puis appuyez sur **Ouvrir**.
5. Une fois connecté, le contenu de la diffusion s’affiche directement dans l’application.

> **Conseil :** si la diffusion est hébergée sur votre réseau local, vérifiez que votre appareil Android peut joindre l’ordinateur. Dans une configuration classique, les deux appareils doivent être connectés au même réseau et le pare-feu de l’ordinateur doit autoriser la connexion.

### Exemple d’adresse

```text
192.168.1.20:8080
```

L’application ajoute automatiquement le préfixe `http://` si aucun protocole (`http://` ou `https://`) n’est indiqué.

## Prérequis

### Pour utiliser l’application

- Un appareil Android sous **Android 7.0 (API 24) ou une version ultérieure**.
- Une version d’AetherVault Media proposant la fonction Diffusion.
- Une connexion réseau permettant à l’appareil Android d’accéder à l’adresse de diffusion.

### Pour compiler le projet

- Android Studio.
- Un environnement **JDK 17**.
- Android SDK avec le niveau d’API 34.
- Une configuration Gradle compatible avec Android Gradle Plugin 8.5.2.

## Compilation depuis les sources

1. Clonez le dépôt :

   ```bash
   git clone https://github.com/spectglak-ui/aethervault-diffusion-android.git
   ```

2. Ouvrez le dossier `aethervault-diffusion-android` dans Android Studio.
3. Configurez le JDK Gradle sur **Java 17**.
4. Synchronisez le projet avec Gradle.
5. Lancez l’application sur un appareil Android ou un émulateur compatible.

Pour générer un APK de débogage depuis Android Studio, utilisez **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

> Le dépôt ne contient actuellement pas de Gradle Wrapper (`gradlew`). La compilation en ligne de commande avec `./gradlew` ou `gradlew.bat` n’est donc pas configurée dans le dépôt à ce stade.

## Technologies

| Technologie | Utilisation |
|---|---|
| Kotlin | Langage principal de l’application |
| Android SDK | Plateforme Android (compile/target API 34, minimum API 24) |
| AndroidX Core et AppCompat | Compatibilité et composants Android |
| Material Components | Composants d’interface |
| Android WebView | Affichage du flux de diffusion |
| ZXing Android Embedded | Lecture des QR codes |
| Java 17 | Cible de compilation JVM |

## Dépôt principal

AetherVault Diffusion pour Android est un projet complémentaire d’AetherVault Media :

- **Application Android :** [spectglak-ui/aethervault-diffusion-android](https://github.com/spectglak-ui/aethervault-diffusion-android)
- **Application de bureau :** [spectglak-ui/aethervault-media](https://github.com/spectglak-ui/aethervault-media)

## Assistance et signalement

Pour signaler un problème, proposer une amélioration ou poser une question concernant l’application Android, utilisez la section [Issues](https://github.com/spectglak-ui/aethervault-diffusion-android/issues) du dépôt.

Pour les problèmes liés au serveur de diffusion ou à l’application de bureau, consultez plutôt le dépôt [AetherVault Media](https://github.com/spectglak-ui/aethervault-media).
