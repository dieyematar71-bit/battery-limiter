# Limiteur de charge (Android)

Application Android qui surveille la charge de la batterie et déclenche une alarme à **85 %** (réglable de 50 à 100 %). Conçue pour un Tecno Camon 20 (Android 13, HiOS), compatible Android 8.0+.

## Fonctionnement

- Un service au premier plan surveille le niveau pendant que le chargeur est branché.
- À la limite : alarme sonore + vibration + notification « Débranchez le chargeur ». Elle s'arrête au débranchement ou via « Couper l'alarme ».
- Redémarrage automatique de la surveillance après le démarrage du téléphone.

> Android n'autorise pas une application ordinaire à arrêter la charge : l'application alerte pour que vous débranchiez.

## Faible consommation

- Sur batterie, le service n'écoute que le branchement/débranchement.
- Le niveau n'est surveillé que pendant la charge.
- La notification n'est mise à jour que lorsque le pourcentage change.

## Hibernation des applications

Option « Hibernation » : au branchement du chargeur (une fois par branchement), l'application demande au système d'arrêter les processus en arrière-plan des applications installées par l'utilisateur (applications système exclues). Le bouton « Hiberner les applications maintenant » le fait à la demande.

Limites : Android ne permet pas à une application ordinaire de désactiver ou d'hiberner réellement d'autres applications. Seuls les processus d'arrière-plan sont arrêtés ; les applications peuvent se relancer (notifications push, alarmes). L'effet sur la vitesse de charge est modeste. Le bouton « Mode économie d'énergie du système » ouvre le réglage Android correspondant, à activer manuellement.

## Si la surveillance s'arrête (Tecno / HiOS)

HiOS (bouton « poubelle » des applications récentes, « Accélérer » ou « Optimiser » de Phone Master) peut arrêter l'application de force. Dans ce cas, plus rien ne peut tourner tant que l'application n'est pas rouverte.

- Verrouiller l'application dans les applications récentes (cadenas).
- Phone Master : ajouter l'application à la liste blanche / aux applications protégées du nettoyage.
- Paramètres de l'application : batterie « Sans restriction » et démarrage automatique activé.
- Rouvrir l'application relance la surveillance automatiquement ; l'écran indique « Surveillance : active ✔ » ou « arrêtée ✘ ».
- Une tâche de contrôle (toutes les 15 minutes environ) tente aussi de relancer le service, sans garantie.
- Le bouton « Tester l'alarme (8 s) » vérifie le son et les notifications.

## Obtenir l'APK

1. Poussez le contenu de ce dossier sur la branche `main` d'un dépôt GitHub.
2. Onglet **Actions** → « Build APK » (≈ 3-5 min) → téléchargez l'artifact `limiteur-de-charge-apk`.
3. Pour un lien permanent : créez une Release avec un tag `v1.4.0` ; l'APK y est joint automatiquement.

## Installer

Copiez l'APK sur le téléphone, ouvrez-le, autorisez les sources inconnues si demandé, lancez l'application, acceptez les notifications et activez la surveillance.

## Réglages Tecno (HiOS)

- Bouton « Désactiver l'optimisation de batterie » → Autoriser.
- Activer le démarrage automatique / l'activité en arrière-plan de l'application.
- Verrouiller l'application dans les applications récentes.

## Compiler en local

Android Studio (ouvrir le dossier, *Build → Build APK(s)*) ou, avec Gradle 8.7+, JDK 17 et SDK Android 34 : `gradle assembleRelease`. APK : `app/build/outputs/apk/release/app-release.apk`.

## Signature

`keystore/release.jks` (mot de passe `batterylimiter`, alias `release`) est une clé à usage personnel qui permet les mises à jour sans désinstaller. Pour une publication publique, générez votre propre clé.

## Structure

```
app/src/main/java/com/matar/batterylimiter/
  MainActivity.kt   interface
  ChargeService.kt  surveillance + alarme
  Hibernator.kt     arrêt des applications en arrière-plan
  BootReceiver.kt   relance au démarrage
  Prefs.kt          réglages
.github/workflows/build.yml   compilation automatique
```

Licence : MIT
