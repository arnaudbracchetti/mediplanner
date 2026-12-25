# Rappels Android qui sonnent à coup sûr

Recherche pour l'issue #80. Question : que faut-il, sur le Galaxy S25 (One UI, Android 15/16, bientôt 17), pour qu'un rappel de prise sonne à l'heure à coup sûr, appli fermée et téléphone en veille, avec l'escalade du PRD (PRI-7 à PRI-9) et une distribution hors Play Store (ADR 0002) ?

Sources lues le 21/12/2026, surtout developer.android.com, source.android.com et developer.samsung.com. L'appli vise `minSdk = 35` et `targetSdk = 37` (Android 17) : les changements "pour les applis qui ciblent Android 17" s'appliqueront dès que le téléphone tournera sous Android 17.

## En bref

- **Alarmes exactes** : déclarer `USE_EXACT_ALARM`. Accordée d'office, non révocable par l'utilisateur, et elle garde l'appli dans un seau de veille actif. `SCHEDULE_EXACT_ALARM` marche aussi mais n'est **pas** accordée d'office depuis Android 14 (cible 33+) : l'utilisateur doit l'activer et peut la retirer. Hors Play Store, rien ne bloque `USE_EXACT_ALARM` ; sur le Play Store il faudrait une déclaration (risque déjà noté dans l'ADR 0002).
- **Programmation** : `setAlarmClock()` pour l'heure prévue et pour l'alarme à 30 min (le système sort de Doze pour elles, jamais décalées), `setExactAndAllowWhileIdle()` acceptable pour les relances de 15 min (limite : une par 9 min et par appli en Doze). Toutes demandent la permission d'alarme exacte.
- **Plein écran** : `USE_FULL_SCREEN_INTENT` est accordée par défaut à l'installation sur Android 14+ ; seul le Play Store la retire. Hors Play Store elle devrait donc être active, mais l'utilisateur peut la couper : vérifier `canUseFullScreenIntent()` et sinon ouvrir `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`. Le plein écran n'apparaît que téléphone verrouillé ou écran éteint ; en cours d'usage, c'est une notification flottante.
- **Sonner malgré silencieux et Ne pas déranger** : jouer la sonnerie soi-même avec `AudioAttributes.USAGE_ALARM`, depuis un service de premier plan démarré par l'alarme. Les alarmes forment une catégorie à part dans Ne pas déranger, autorisée ou non par l'utilisateur ; l'accès Ne pas déranger (`ACCESS_NOTIFICATION_POLICY`) n'est pas nécessaire. À partir d'Android 17 (cible 37), l'audio en arrière-plan exige un service de premier plan, et la dérogation prévue vise justement "permission d'alarme exacte + `USAGE_ALARM`".
- **Batterie et Samsung** : les alarmes exactes passent Doze sans exemption. Le vrai risque est Samsung : une appli "en veille" (après environ 3 jours sans usage) voit ses alarmes, jobs et services de premier plan restreints, une appli "en veille profonde" (environ 16 jours) ne fait plus rien. **Action utilisateur indispensable** : mettre mediplanner en batterie "Sans restriction", ce qui exclut la liste "Applis jamais en veille" (constaté sur le S25, section 4).
- **Reprogrammation** : les alarmes disparaissent à l'extinction et à l'arrêt forcé (Android 15 annule toutes les `PendingIntent`). Reposer tout sur `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` (déjà fait pour le stock bas). Après un redémarrage, `BOOT_COMPLETED` n'arrive qu'au premier déverrouillage, sauf récepteur `directBootAware` sur `LOCKED_BOOT_COMPLETED`.
- **Écran verrouillé** : une action de notification qui envoie un broadcast s'exécute sans déverrouiller, sauf si on demande `setAuthenticationRequired(true)`. La doc dit qu'avec `false` "l'OS décide" : à vérifier sur le S25.
- **Android 16** : rien de nouveau sur les alarmes, le plein écran ou Ne pas déranger dans les pages de changements de comportement. Le changement qui compte vient avec **Android 17** (audio en arrière-plan).

## 1. Alarmes exactes : SCHEDULE_EXACT_ALARM, USE_EXACT_ALARM, setAlarmClock

### Les deux permissions

| | `USE_EXACT_ALARM` | `SCHEDULE_EXACT_ALARM` |
|---|---|---|
| Disponible | cible API 33+ | cible API 31+ |
| Octroi | "Granted automatically" | "Granted by the user" |
| Révocation | "Cannot be revoked by the user" | révocable par l'utilisateur **et par le système** |
| Seau de veille | "always stay in the WORKING_SET or lower standby bucket" | même garantie seulement pour les applis qui ciblent 33 et moins |
| Usage prévu | appli dont c'est la fonction principale | fonction secondaire |
| Play Store | politique dédiée, audit, risque de retrait | pas de restriction particulière |

Sources : [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule), [Manifest.permission](https://developer.android.com/reference/android/Manifest.permission) (entrées `USE_EXACT_ALARM` et `SCHEDULE_EXACT_ALARM`).

Points précis :

- `SCHEDULE_EXACT_ALARM` "is not pre-granted to fresh installs of apps targeting Android 13 (API level 33) and higher". Après une restauration de sauvegarde sur Android 14, elle est refusée.
- Quand `SCHEDULE_EXACT_ALARM` est retirée, "your app stops, and all future exact alarms are canceled". Quand elle est accordée, l'appli reçoit `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` et doit tout reprogrammer. Vérification : `AlarmManager.canScheduleExactAlarms()`. Demande : intent `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` (écran "Alarmes et rappels").
- `USE_EXACT_ALARM` : "Keep in mind that this is a powerful permission and app stores may enforce policies to audit and review the use of this permission". Une seule des deux doit être demandée sur un appareil.
- Sans l'une des deux, toute alarme exacte lève une `SecurityException` (cible 31+).

**Hors Play Store** : aucune source ne restreint `USE_EXACT_ALARM` en dehors des politiques de store. Elle est déclarée dans le manifeste et active dès l'installation, sans écran à montrer. Je n'ai pas trouvé de mention d'un comportement Samsung particulier pour cette permission.

**Recommandation** : `USE_EXACT_ALARM`. Les rappels de prise sont la fonction principale, et elle évite une permission que l'utilisateur ou le système peut retirer en silence. Pour un éventuel passage au Play Store, il faudrait déclarer l'usage, sans certitude que des rappels de médicaments soient acceptés : c'est le risque déjà acté par l'ADR 0002. Repli possible : `SCHEDULE_EXACT_ALARM` avec un écran d'explication et le récepteur de changement d'état.

### Les méthodes de programmation

D'après [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule) et [Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby) :

- `setExact()` : reportée à la fenêtre de maintenance pendant Doze. **À éviter.**
- `setExactAndAllowWhileIdle()` : se déclenche en Doze, mais "Neither `setAndAllowWhileIdle()` nor `setExactAndAllowWhileIdle()` can fire alarms more than once per nine minutes, per app". La page des limites parle de 7 alarmes "while-idle" par heure, écran éteint et Doze actif ([Power management limits](https://developer.android.com/topic/performance/power/power-details)).
- `setAlarmClock()` : "the system never adjusts their delivery time. The system identifies these alarms as the most critical ones and leaves low-power modes if necessary". En Doze : "continue to fire normally. The system exits Doze shortly before those alarms fire". Contrepartie : ces alarmes sont "highly visible to users" (icône réveil, prochaine alarme affichée par le système).
- Les alarmes exactes "aren't affected by foreground service launch restrictions" : l'alarme peut démarrer un service de premier plan.
- Types d'horloge : `RTC_WAKEUP` pour une heure murale. L'existant (`RappelsStockBas`) utilise `setAndAllowWhileIdle`, inexacte, ce qui suffit au stock bas mais pas aux prises (livraison "within one hour" hors économies d'énergie, plus tard en Doze).

**Recommandation** : `setAlarmClock()` pour l'heure prévue et pour l'alarme à 30 min (et pour l'alarme directe de PRI-8). Pour les relances de 15 min, `setExactAndAllowWhileIdle()` tient dans la limite de 9 min tant qu'on ne pose qu'une alarme à la fois par moment (regrouper les prises d'un même moment, ce qui est déjà la logique de PRI-2). Si plusieurs moments se chevauchent, poser une seule alarme pour la prochaine échéance, toutes prises confondues. Plus simple encore : `setAlarmClock()` partout, au prix de l'icône réveil permanente. Choix d'interface à trancher.

**Action utilisateur** : aucune avec `USE_EXACT_ALARM`. Avec `SCHEDULE_EXACT_ALARM` : activer "Alarmes et rappels" pour mediplanner, via `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`.

## 2. Notification plein écran : USE_FULL_SCREEN_INTENT

D'après [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14#fsi), [Full-screen intent limits (AOSP)](https://source.android.com/docs/core/permissions/fsi-limits) et [NotificationManager.canUseFullScreenIntent](https://developer.android.com/reference/android/app/NotificationManager#canUseFullScreenIntent()) :

- Pour les applis qui ciblent 34+, la permission est réservée en principe aux applis "that provide calling and alarms only". **C'est le Play Store qui applique la règle** : "The Google Play Store revokes default `USE_FULL_SCREEN_INTENT` permissions for any apps that don't fit this profile."
- Côté plateforme : "For all apps being installed on Android 14, the USE_FULL_SCREEN_INTENT permission is enabled by default". Les stores tiers fixent l'état initial via `PackageInstaller.SessionParams`. La page AOSP ne parle pas de l'installation d'un APK à la main. J'en déduis que la permission est active après une installation hors Play Store, **mais ce n'est pas écrit** : l'installateur utilisé (gestionnaire de fichiers Samsung, `adb install`) pourrait en décider autrement. D'où la vérification au lancement.
- "Users can turn this permission on and off" : réglage "Accès spécial des applis" > "Notifications plein écran" (libellé AOSP "Manage full screen intents", libellé One UI exact non vérifié).
- Refusée, "notification will show up as an expanded heads up notification on lockscreen". La validation AOSP décrit une notification flottante pendant 60 s.
- Même accordée, le plein écran ne s'affiche que téléphone verrouillé ou écran éteint : "If your notification includes a full-screen intent to display an activity when the device is locked, the system UI displays a heads-up notification instead while the user actively uses the device" ([Time-sensitive notifications](https://developer.android.com/develop/ui/views/notifications/time-sensitive)).
- Ne pas déranger peut aussi bloquer le plein écran des notifications filtrées (`SUPPRESSED_EFFECT_FULL_SCREEN_INTENT`, [NotificationManager.Policy](https://developer.android.com/reference/android/app/NotificationManager.Policy)). D'où l'intérêt de la catégorie alarme (section 3).

À prévoir côté code (connu, non revérifié dans cette recherche) : une activité dédiée avec `setShowWhenLocked(true)` et `setTurnScreenOn(true)`, notification de catégorie `CATEGORY_ALARM` sur un canal `IMPORTANCE_HIGH`.

**Action utilisateur** : normalement aucune. À chaque ouverture de l'appli (ou à l'écran de réglages des rappels), si `canUseFullScreenIntent()` renvoie `false`, expliquer et ouvrir `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`.

## 3. Sonner malgré le mode silencieux et Ne pas déranger

### Ce qui est documenté

- Ne pas déranger range les alarmes dans une catégorie à part, `PRIORITY_CATEGORY_ALARMS` ("Alarms are prioritized"), distincte des rappels (`PRIORITY_CATEGORY_REMINDERS`) et des événements ([NotificationManager.Policy](https://developer.android.com/reference/android/app/NotificationManager.Policy)). L'aide Google confirme que l'utilisateur peut "Block or allow alarms" dans ses modes ([aide Android](https://support.google.com/android/answer/9069335)). Elle ne dit pas si les alarmes sont autorisées par défaut.
- `NotificationChannel.setBypassDnd(true)` ne vaut que pour le mode "Prioritaire", demande l'accès Ne pas déranger (`isNotificationPolicyAccessGranted()`, intent `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`), et seulement si l'utilisateur n'a pas déjà modifié le canal ([NotificationChannel](https://developer.android.com/reference/android/app/NotificationChannel#setBypassDnd(boolean))). Le son, les attributs audio et l'importance d'un canal ne se changent plus après sa création : créer d'emblée un canal "alarme" séparé.
- **Android 17** ([Background audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio)) : toute appli qui joue du son sans activité visible doit faire tourner un service de premier plan autre que `shortService`. Pour une appli qui cible 37, ce service doit en plus avoir les capacités "while-in-use", "However, the requirement for WIU capabilities is waived if the app has been granted the exact alarm permission, and it is making changes to audio streams that have the `USAGE_ALARM` attribute." Sinon la lecture est coupée **sans erreur**.
- Démarrer ce service depuis l'arrière-plan est permis quand "Your app invokes an exact alarm to complete an action that the user requests" ([Restrictions FGS](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)). Type possible : `systemExempted`, ouvert aux "Apps holding `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` permission", ou `mediaPlayback` ([types de FGS](https://developer.android.com/develop/background-work/services/fgs/service-types)).

### Ce que j'en tire

Pour l'alarme à 30 min (et PRI-8) : l'alarme exacte déclenche un récepteur, qui démarre un service de premier plan (`systemExempted` ou `mediaPlayback`). Ce service affiche la notification plein écran et joue la sonnerie en boucle avec `USAGE_ALARM` jusqu'à une action de l'utilisateur ou une limite de durée. Le son passe ainsi par le flux alarme, que Ne pas déranger traite comme une alarme, et le plein écran ne porte pas seul la sonnerie (il n'est pas visible si l'écran est en cours d'usage).

Pour les notifications de 0 et 15 min : canal ordinaire `IMPORTANCE_HIGH`. Elles restent muettes en silencieux et en Ne pas déranger, ce qui correspond au PRD. **Ne pas demander l'accès Ne pas déranger** : il ne sert à rien pour le flux alarme.

### Ce que je ne sais pas

- Que le mode silencieux (sonnerie) ne coupe pas le flux alarme : c'est le comportement connu d'Android, mais je n'ai pas trouvé de phrase de référence qui l'affirme. À tester sur le S25.
- Si One UI autorise les alarmes par défaut dans Ne pas déranger, et si l'utilisateur peut les y bloquer : non trouvé dans une source Samsung. Si l'utilisateur bloque les alarmes dans ses modes, rien ne sonnera, et c'est voulu par le système.
- Le volume du flux alarme est réglé par l'utilisateur ; s'il est à zéro, la sonnerie sera muette. L'appli peut lire ce volume (`AudioManager.getStreamVolume(STREAM_ALARM)`) et prévenir. Je n'ai pas vérifié si Android 17 autorise une appli à le relever elle-même.

**Action utilisateur** : aucune permission. À montrer à l'utilisateur : garder les alarmes autorisées dans Ne pas déranger et un volume d'alarme non nul.

## 4. Optimisation de batterie et Samsung

### Android de base

- Doze reporte jobs, WorkManager, alarmes ordinaires et ignore les wake locks ; les alarmes `setAlarmClock` et "AllowWhileIdle" passent ([Doze](https://developer.android.com/training/monitoring-device-state/doze-standby)).
- L'exemption d'optimisation de batterie n'aide pas les alarmes en Doze ("its regular `AlarmManager` alarms don't fire"), mais elle autorise à démarrer un service de premier plan depuis l'arrière-plan ([Restrictions FGS](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)).
- Si l'utilisateur met l'appli en batterie "Restreinte", "Alarms : Execution is restricted". En "Sans restriction", "No execution limits" ([Power management limits](https://developer.android.com/topic/performance/power/power-details)).
- Seau "Restricted" : "One alarm per day". Les détenteurs de `USE_EXACT_ALARM` restent dans "WORKING_SET or lower" (10 alarmes par heure au plus en Working set).
- Demander l'exemption : `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (dialogue direct, permission normale `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), ou `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (liste). Le Play Store interdit le dialogue direct sauf si la fonction principale est atteinte : sans objet hors Play Store. Vérification : `PowerManager.isIgnoringBatteryOptimizations()`.

### Samsung

D'après [Samsung, App management](https://developer.samsung.com/mobile/app-management.html) et le [support Samsung](https://www.samsung.com/us/support/answer/ANS00088422/) :

- **Applis en veille** : applis d'arrière-plan "that have not been used for about 3 days and causing poor system health". "Features such as Job, Alarm, and Foreground-service are restricted", selon les règles du seau Restricted d'Android, soit **une alarme par jour**.
- **Applis en veille profonde** : non utilisées depuis "currently set to 16 days", "only become active when the user opens them", "can't perform any activities, including notifications".
- **Applis jamais en veille** : exclusion de ces mécanismes. Chemin : Paramètres > Batterie (ou Maintenance de l'appareil > Batterie) > Limites d'utilisation en arrière-plan.
- Samsung fournit un intent pour ouvrir ces listes : action `com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY`, paquet `com.samsung.android.lool`, extra `activity_type` (0 en veille, 1 veille profonde, 2 jamais en veille).
- Depuis One UI 6 : "foreground services of apps targeting Android 14 will be guaranteed to work as intended".
- [dontkillmyapp.com/samsung](https://dontkillmyapp.com/samsung) (source secondaire, mise à jour la plus récente en 07/2024, rien sur One UI 7 ou 8) ajoute que Samsung peut remettre une appli en veille après une mise à jour du système.

Le risque concret : un utilisateur qui ne fait que répondre aux notifications sans ouvrir l'appli pendant 3 jours. Je ne sais pas si une action sur une notification compte comme "usage" pour Samsung. Android compte une notification vue comme activité pour App Standby, mais pas forcément Samsung.

**Constaté sur le S25 (One UI 9, Android 17, le 25/12/2026)** : "Sans restriction" et "Applis jamais en veille" s'excluent.

- En batterie "Sans restriction", l'écran d'ajout de "Applis jamais en veille" ne propose pas mediplanner ; en "Optimisé", il le propose.
- Une fois l'appli ajoutée à la liste, la repasser en "Sans restriction" l'en retire.
- En "Sans restriction", l'écran d'ajout de "Applications en veille" ne la propose pas non plus, et Android la classe dans le seau "exempted" (`am get-standby-bucket` : 5).

J'en déduis que Samsung laisse de côté les applis "Sans restriction" pour sa mise en veille, **mais ce n'est écrit nulle part** : seul le test 11 de `docs/tests-manuels.md` (3 jours sans ouvrir l'appli) le dira. Le même masquage est décrit par des utilisateurs sur la [communauté Samsung](https://us.community.samsung.com/t5/Legacy-S-Phones/Stopping-Apps-from-Deep-Sleep/m-p/2566427).

**Action utilisateur indispensable** (contrôlée à chaque retour dans l'appli) : batterie de l'appli "Sans restriction" : `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, vérifié par `isIgnoringBatteryOptimizations()`.

Pas d'API connue pour lire les listes de Samsung. Choix retenu (#107) : on n'en demande aucune, mais une alarme arrivée plus de 10 min en retard fait contrôler "Applications en veille" (`activity_type` 0).

## 5. Reprogrammation

- "By default, all alarms are canceled when a device shuts down" : reposer sur `BOOT_COMPLETED` (permission `RECEIVE_BOOT_COMPLETED`), qui "only works if the app has already been launched by the user at least once" ([Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule)).
- **Arrêt forcé** (Android 15+) : "the system also cancels all pending intents when the app enters the stopped state". L'appli reçoit `BOOT_COMPLETED` quand l'utilisateur la relance ([Android 15, tous](https://developer.android.com/about/versions/15/behavior-changes-all#enhanced-stop-states)). Aucun rappel ne sonnera entre-temps. Choix retenu (spec #93) : l'arrêt forcé n'est ni détecté ni expliqué, rien n'est dit à l'utilisateur.
- **Mise à jour de l'appli** : `MY_PACKAGE_REPLACED`. Je n'ai pas trouvé de doc qui dise si les alarmes survivent à une mise à jour ; reposer tout est sans risque, et c'est déjà fait pour le stock bas.
- **Heure et fuseau** : `TIME_SET` (`ACTION_TIME_CHANGED`) et `TIMEZONE_CHANGED`. Une alarme `RTC_WAKEUP` vise un instant absolu : une prise à 8h00 "murale" (ADR 0010) doit être recalculée après un changement de fuseau. Ces diffusions permettent aussi de démarrer un service de premier plan.
- **Permission** : avec `SCHEDULE_EXACT_ALARM`, ajouter `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. Inutile avec `USE_EXACT_ALARM`.
- **Avant le premier déverrouillage** ([Direct Boot](https://developer.android.com/privacy-and-security/direct-boot)) : `BOOT_COMPLETED` n'arrive qu'après le déverrouillage. Les alarmes ne sont donc pas reposées tant que le téléphone redémarré n'a pas été déverrouillé. Pour couvrir ce cas, il faut un récepteur `android:directBootAware="true"` sur `LOCKED_BOOT_COMPLETED` et un calendrier des prochaines alarmes copié dans le stockage chiffré par appareil (`createDeviceProtectedStorageContext()`). La base actuelle est en stockage chiffré par identifiant, inaccessible avant déverrouillage. Choix retenu (spec #93) : le trou est accepté, sans récepteur `LOCKED_BOOT_COMPLETED` et sans rien dire à l'utilisateur. Au déverrouillage, l'escalade reprend à l'étape que l'horloge a atteinte.
- Le récepteur existant `RecepteurRappelStockBas` écoute déjà `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` : même schéma pour les prises.

**Action utilisateur** : ouvrir l'appli une fois après l'installation. Après un arrêt forcé, les rappels ne reviennent qu'à la prochaine ouverture de l'appli ; on ne l'explique pas.

## 6. Actions de notification depuis l'écran verrouillé (PRI-9)

- `Notification.Action.Builder.setAuthenticationRequired(boolean)` (API 31) : à `true`, l'OS demande le déverrouillage avant d'envoyer la `PendingIntent`. À `false`, "the OS will decide whether authentication should be required" ([Notification.Action.Builder](https://developer.android.com/reference/android/app/Notification.Action.Builder#setAuthenticationRequired(boolean))). La doc ne garantit donc pas l'absence de déverrouillage : **à tester sur le S25**.
- Les actions doivent viser un `BroadcastReceiver` (ou un service), pas une activité : depuis Android 12, une appli ne peut plus lancer d'activité depuis un récepteur ou un service en réponse à une action de notification (même page). Un bouton "Pris" qui enregistre la prise dans un récepteur colle à ce modèle (PRI-9 et réponse Q2 : les prises sont enregistrées).
- Le contenu de la notification sur l'écran verrouillé dépend du réglage utilisateur "masquer le contenu". Prévoir `setPublicVersion()` ou une visibilité publique si le texte n'est pas sensible.
- L'activité plein écran affichée au-dessus du verrouillage (`showWhenLocked`) peut porter ses propres boutons sans déverrouillage. La question de savoir si cet écran est le même que l'écran de prise fait l'objet d'un ticket à part (réponse Q1).

**Action utilisateur** : aucune permission. Réglage One UI à vérifier : les notifications de mediplanner doivent être visibles sur l'écran verrouillé.

## 7. Android 16 et 17

- **Android 16** ([tous](https://developer.android.com/about/versions/16/behavior-changes-all), [cible 36](https://developer.android.com/about/versions/16/behavior-changes-16)) : rien sur `AlarmManager`, le plein écran ou Ne pas déranger. Les quotas de JobScheduler et WorkManager se durcissent : raison de plus pour ne pas confier les rappels à WorkManager.
- **Android 17** ([cible 37](https://developer.android.com/about/versions/17/behavior-changes-17)) :
  - audio en arrière-plan (section 3), le changement qui compte pour la sonnerie ;
  - durcissement du lancement d'activités en arrière-plan : `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` à abandonner au profit de modes plus fins. Sans effet sur une notification plein écran, à ma connaissance, mais à garder en tête si on lance une activité depuis une `PendingIntent`.
- Android 15 : arrêt forcé qui annule les `PendingIntent` (section 5) ; impossible de lancer un service `mediaPlayback` depuis `BOOT_COMPLETED` (sans effet ici : la sonnerie part d'une alarme, pas du démarrage).

## 8. Récapitulatif des actions utilisateur

| Point | Accordé d'office ? | Action utilisateur | Comment la demander | Vérification |
|---|---|---|---|---|
| Notifications (`POST_NOTIFICATIONS`) | non | accepter | dialogue d'exécution | `areNotificationsEnabled()` |
| Alarmes exactes (`USE_EXACT_ALARM`) | oui | aucune | - | `canScheduleExactAlarms()` |
| Alarmes exactes (`SCHEDULE_EXACT_ALARM`, repli) | non | activer "Alarmes et rappels" | `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` | `canScheduleExactAlarms()` |
| Plein écran (`USE_FULL_SCREEN_INTENT`) | oui hors Play Store (déduit, non écrit) | rien, sauf si coupé | `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` | `canUseFullScreenIntent()` |
| Batterie "Sans restriction" | non | accepter | `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | `isIgnoringBatteryOptimizations()` |
| Samsung "Applis jamais en veille" | - | **ne pas demander** : incompatible avec "Sans restriction" | - | - |
| Alarmes dans Ne pas déranger, volume d'alarme | réglages système | ne pas bloquer, volume non nul | texte d'aide | volume lisible, Ne pas déranger non |
| Accès Ne pas déranger | non | **ne pas demander** | - | - |
| Démarrage | - | ouvrir l'appli une fois | - | - |

## 9. À tester sur le S25

Ce que la doc ne tranche pas, à vérifier par un test (skill `deployer-telephone`) :

1. `canUseFullScreenIntent()` après une installation de l'APK hors Play Store.
2. Sonnerie `USAGE_ALARM` en mode silencieux, en Ne pas déranger avec les réglages par défaut de One UI, écran verrouillé, appli fermée et téléphone immobile depuis plus d'une heure (`adb shell dumpsys deviceidle force-idle` pour forcer Doze).
3. Action "Pris" depuis l'écran verrouillé sans déverrouiller, avec `setAuthenticationRequired(false)`.
4. Comportement en seau "Restricted" et en veille Samsung : `adb shell am set-standby-bucket <paquet> restricted`, puis appli placée à la main dans "Applis en veille".
5. Reprogrammation après redémarrage, mise à jour par `adb install -r`, changement de fuseau.
