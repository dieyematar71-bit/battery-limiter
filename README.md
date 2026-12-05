# Limiteur de charge (Android)

Application Android pour surveiller la charge de la batterie et alerter à **85 %** (réglable de 50 à 100 %). Conçue pour un Tecno Camon 20 (Android 13, HiOS), compatible Android 8.0+.

## Ce que fait l'application

- **Mode standard (sans root)** : un service au premier plan surveille le niveau. Quand le téléphone est branché et atteint la limite, une alarme sonore + vibration + notification « Débranchez le chargeur » se déclenche. Elle s'arrête au débranchement ou via le bouton « Couper l'alarme ».
- **Mode root (expérimental)** : si le téléphone est rooté, l'application tente de couper la charge via le noyau, puis la rétablit 3 % sous la limite. Les chemins système varient selon les appareils : rien ne garantit leur présence sur le Camon 20. En cas d'échec, l'alarme standard prend le relais.
- Redémarrage automatique de la surveillance après le démarrage du téléphone.

> **Limite d'Android** : sans root, aucune application ne peut interrompre la charge elle-même. C'est pourquoi le mode standard alerte au lieu de couper.

## Obtenir l'APK (sans rien installer sur PC)

1. Créez un dépôt GitHub et poussez-y le contenu de ce dossier (branche `main`).
2. Onglet **Actions** → le workflow « Build APK » se lance automatiquement (≈ 3-5 min).
3. Ouvrez l'exécution terminée → section **Artifacts** → téléchargez `limiteur-de-charge-apk` (zip contenant l'APK).
4. Pour une page de téléchargement permanente : créez un tag `v1.0.0` (`git tag v1.0.0 && git push --tags`) ; l'APK est alors joint à une **Release** GitHub.

## Installer sur le téléphone

1. Copiez `limiteur-de-charge.apk` sur le téléphone.
2. Ouvrez-le ; autorisez « Installer des applications inconnues » pour votre gestionnaire de fichiers/navigateur si demandé.
3. Lancez l'application, acceptez les notifications, activez **Activer la surveillance**.

## Réglages importants sur Tecno (HiOS)

HiOS tue agressivement les applications en arrière-plan. Pour une surveillance fiable :

- Dans l'app : bouton « Désactiver l'optimisation de batterie » → Autoriser.
- Paramètres → Applications → Limiteur de charge → activer le **démarrage automatique** / l'activité en arrière-plan (les noms varient selon la version).
- Verrouillez l'application dans la vue des applications récentes (cadenas).
- Vérifiez aussi si HiOS propose une option de protection de la charge dans Paramètres → Batterie.

## Compiler en local

Avec Android Studio (Hedgehog ou plus récent) : ouvrir le dossier, laisser Gradle se synchroniser, puis *Build → Build APK(s)*. En ligne de commande (Gradle 8.7+, JDK 17, SDK Android 34) :

```
gradle assembleRelease
```

APK produit : `app/build/outputs/apk/release/app-release.apk`.

## Signature

`keystore/release.jks` est une clé à usage personnel (mot de passe `batterylimiter`, alias `release`) incluse pour que tous vos builds soient signés de la même façon et se mettent à jour sans désinstallation. Si vous publiez l'application publiquement, générez votre propre clé et ne la versionnez pas.

## Structure

```
app/src/main/java/com/matar/batterylimiter/
  MainActivity.kt   interface (limite, interrupteurs)
  ChargeService.kt  service de surveillance + alarme
  RootCharger.kt    coupure de charge (mode root)
  BootReceiver.kt   relance au démarrage
  Prefs.kt          réglages
.github/workflows/build.yml   compilation automatique de l'APK
```

## Licence

MIT
