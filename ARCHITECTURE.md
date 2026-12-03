# MappMrules — Mimari Tasarım

Sürüm taslağı: 0.2 (yalnızca inceleme; Gradle/APK derlemesi yok)  
Hedef platform: Android 8.0+ (minSdk 26), **targetSdk / compileSdk 36**  
Dil ve arayüz: Kotlin, Jetpack Compose, Material 3  
Uygulama adı / paket: **MappMrules** / `com.notifyguard.app`

Bu belge, kullanıcı onayından *önce* paylaşılan güncel mimari taslaktır. Gradle/APK derlemesi, 5 ikonlu arayüz önizlemeleri ve buradaki teknik sınırlamalar netleşmeden başlamaz.

---

## 1. Yığın ve kutu araç zinciri

| Katman | Seçim |
|---|---|
| Dil | Kotlin 2.x |
| UI | Jetpack Compose + Material 3 (koyu antrasit tema, özel renk jetonları) |
| Yerel veri | Room (kural tablosu) + DataStore Preferences (onboarding, Shizuku tercihi, dinleyici / asistan durumu) |
| Bildirim yakalama | `NotificationListenerService` (iptal ve yedek yol) |
| Sızıntısız şekil | `NotificationAssistantService` (`NotifyAssistantService`) + `AlertPlayer` |
| Ayrıcalıklı işlem | Shizuku SDK (`dev.rikka.shizuku:api` / `provider`), **ADB kabuk UID 2000, rootsuz** |
| Eşzamanlılık | Kotlin Coroutines + `ConcurrentHashMap` bellek önbelleği |

Araç zinciri: Android SDK (compileSdk / targetSdk 36, build-tools 37) ve JDK 17+ (derleme JDK 21 ile de çalışır). `JAVA_HOME` ve `ANDROID_HOME` ortam değişkenlerini kendi kurulumuna göre ayarla.

---

## 2. Paket yapısı

```
com.notifyguard.app
├── data/
│   ├── model/          # AppRule, AlertMode, FreezeMode, FilterTab
│   ├── local/          # Room Entity / Dao / AppDatabase
│   ├── prefs/          # DataStore (onboarding, listener, assistant, shizuku)
│   └── repo/           # RuleRepository — Room yazımı + anlık cache senkronu
├── service/
│   ├── NotifyGuardListenerService  # NotificationListenerService
│   ├── NotifyAssistantService      # NotificationAssistantService
│   ├── RuleCache                   # ConcurrentHashMap, I/O yok
│   └── AlertPlayer                 # Ringtone / VibrationEffect
├── shizuku/
│   ├── ShizukuState                # yüklü / çalışıyor / yetkili / hazır
│   ├── ShizukuBinderFactory        # SystemServiceHelper + ShizukuBinderWrapper
│   ├── AssistantRegistrar          # cmd notification allow_assistant
│   ├── PackageController           # pm suspend / disable-user --user 0
│   └── NetworkController           # cmd connectivity chain 3
├── ui/
│   ├── theme/                      # Anthracite renkler, tipografi, şekiller
│   ├── components/                 # AppRow, IconToggle, FilterChip, StatusBadge
│   └── screens/                    # MainListScreen, Onboarding, ShizukuGuide
│       └── sheets/                 # SnoozeSheet, AlertModeSheet, FreezeSheet
└── MainActivity
```

Tek yönlü veri akışı: `UI → RuleRepository → (Room/DataStore + RuleCache) ← NotifyGuardListenerService / NotifyAssistantService`. Servisler UI’yi tanımaz; yalnızca önbelleği, `AlertPlayer` ve Shizuku denetleyicilerini kullanır.

---

## 3. Veri modeli, sıralama ve kapsam

```kotlin
data class AppRule(
    val packageName: String,              // PK
    val permanentMute: Boolean = false,
    val muteUntilEpochMs: Long? = null,   // null = süreli sessiz yok
    val alertMode: AlertMode = AlertMode.PASS_THROUGH,
    val freezeMode: FreezeMode = FreezeMode.NONE,
    val internetBlocked: Boolean = false
)

enum class AlertMode { PASS_THROUGH, SOUND, VIBRATE, SILENT }
enum class FreezeMode { NONE, SUSPENDED, HIDDEN }
```

Alanlar **birbirinden bağımsızdır**. Aynı uygulamada örneğin `Titreşimli` + `İnternet Kesili`, veya `Süreli Sessiz` + `İnternet Kesili`, veya `Donduruldu` + `İnternet Kesili` aynı anda aktif olabilir. Bir alanın değişmesi diğerini sıfırlamaz (kullanıcı bilinçli olarak kapatmadıkça).

### 3.a Varsayılan: `PASS_THROUGH`

Kuralı olmayan (veya tüm alanları varsayılan değerde olan) uygulamalara dokunulmaz. Sistem bildirimi, sesi, titreşimi ve ağ erişimi olduğu gibi kalır. Dinleyici ve asistan bu paketler için erken `return` yapar.

### 3.b Aktif kural ve sıralama

Bir kural “aktif” sayılır:

```kotlin
fun AppRule.hasActiveRule(now: Long): Boolean =
    permanentMute ||
    (muteUntilEpochMs != null && muteUntilEpochMs > now) ||
    alertMode != AlertMode.PASS_THROUGH ||
    freezeMode != FreezeMode.NONE ||
    internetBlocked
```

Liste sıralaması: **önce aktif kurallı uygulamalar (A→Z), ardından kuralsızlar (A→Z)**. Karşılaştırma `Locale("tr")` ile yapılır. Süzgeç (Tümü / Sessizde / Süreli Sessiz / İnternet Kesili / Gizli) bu sıranın üstüne uygulanır.

- **Sessizde:** `permanentMute == true`
- **Süreli Sessiz:** `muteUntilEpochMs > now`
- **İnternet Kesili:** `internetBlocked == true`
- **Gizli:** `freezeMode == HIDDEN`  
  (`SUSPENDED` olanlar “Tümü” içinde görünür; v1’de ayrı “Donduruldu” süzgeci yoktur, gerekirse eklenebilir.)

### 3.c Ortak karar yardımcıları (`RuleCache`)

Disk I/O’suz, her iki servisin de kullandığı tek karar yolu:

```kotlin
fun AppRule.isSnoozed(now: Long) =
    muteUntilEpochMs != null && muteUntilEpochMs > now

// Dondur / gizle ek güvence: pm komutuna ek olarak bildirim de susturulur.
fun AppRule.isEffectivelyMuted(now: Long) =
    permanentMute || isSnoozed(now) || freezeMode != FreezeMode.NONE
```

`freezeMode != NONE` (`SUSPENDED` veya `HIDDEN`) iken, `pm suspend` / `pm disable-user` çağrısına **ek olarak** `RuleCache`, `NotifyGuardListenerService` ve `NotifyAssistantService` o paketin bildirimlerini susturulmuş kabul eder. Amaç: askıya alma tam oturana kadar, yeniden başlatma sonrası veya üretici farklılıklarında sızıntı/kalıntı bildirimi bırakmamak.

Süreli sessizin dolması: `muteUntilEpochMs <= now` ise kural “aktif süreli sessiz” sayılmaz. Kısa bir `Handler` / coroutine tiki hem rozeti günceller hem süresi dolan damgayı Room’da temizler. Karar yolu her zaman `now` ile hesaplandığı için işlevsel gecikme yoktur.

Room tek kaynaktır. Repository her yazımda `RuleCache.put()` ile bellek önbelleğini *anında* günceller (write-through). Servisler asla DAO/DataStore okumaz.

---

## 4. Beş satır denetimi

Her uygulama satırında sağda, aynı **32×32 dp** kutuda, aynı **1,75 dp** stroke ikon ailesiyle beş simetrik düğme durur (8 dp yarıçap, 1 dp sınır, 4 dp aralık; toplam 176 dp). Üstteki beşli gösterge ile **aynı ızgaraya** otururlar:

1. Zil kapalı — Kalıcı sustur  
2. Saat — Süreli sessize al  
3. Hoparlör / titreşim / sessiz — Bildirim şekli  
4. Kar tanesi / göz kapalı — Dondur veya gizle (tek düğme → alt sayfa)  
5. Wi-Fi kapalı — İnternet kesme  

### 4.a Kalıcı / süreli susturma — `NotificationListenerService` + `RuleCache`

Amaç: seçilen paketten gelen bildirimleri kullanıcıya hiç göstermemek (kalıcı veya süre dolana kadar).

Akış:

1. Kullanıcı zili kapatır veya süre seçer → `RuleRepository` hem Room’a yazar hem `RuleCache`’i anında günceller.
2. `NotifyGuardListenerService.onNotificationPosted(sbn)`:
   - `val rule = RuleCache.get(sbn.packageName)` — yalnızca bellek, disk yok.
   - `rule.isEffectivelyMuted(now)` ise `cancelNotification(sbn.key)` çağrılır.
3. `onListenerConnected()` içinde `RuleCache.hydrate()` bir kez çalışır. Bağlantı kopup gelse bile cache sıcak tutulur.
4. `onNotificationRemoved` ek iş yapmaz.

Neden `ConcurrentHashMap`? `onNotificationPosted` sistem bağlayıcısı iş parçacığında gelir; disk I/O, Room sorgusu veya `runBlocking` burada yasaktır. Karar yolu: `get` + zaman damgası / bayrak karşılaştırması + `cancelNotification`.

Kapsam dışı (bilinçli): bildirim *içeriği* kaydedilmez. Dinleyici izni (`BIND_NOTIFICATION_LISTENER_SERVICE` + kullanıcı ayarı) olmadan bu düğmeler işe yaramaz; ilk açılışta sistem ayarına tek dokunuşluk onboarding şarttır.

Android’in `snoozeNotification(key, duration)` API’si yalnızca *o anki* bildirimi erteler, paketin sonraki bildirimlerini durdurmaz. Bu yüzden paket sessizi bizim kuralımızdır.

Süreli sessiz önayarları: **15 dk**, **1 sa**, **4 sa**, **8 sa**, **1 hafta (7 gün)** ve **Özel süre** (gün + saat / dakika girişi). “Süreyi Kaldır” `muteUntilEpochMs = null` yapar. Yeni süre mevcut damganın üzerine yazılır. Kalıcı susturma ayrı bayraktır; süre bitince kalıcı sessiz duruyorsa sessiz devam eder.

Saklanan değer mutlak `muteUntilEpochMs`’dir (göreli süre tutulmaz); saat değişimi ve süreç ölümüne dayanıklıdır. UI rozeti canlıdır (`5 gün 14 sa kaldı`, `48 dk kaldı`).

### 4.b Sızıntısız bildirim şekli — `NotifyAssistantService`

Hedefler: **Sesli**, **Titreşimli**, **Sessiz**, **Sistem Varsayılanı (Dokunma)** (`PASS_THROUGH`).

#### AOSP sınırı (doğrulanmış)

`INotificationManager.updateNotificationChannelForPackage`, `NotificationManagerService` içinde `system` / `SystemUI` kontrolüne takılır. Standart Shizuku (**UID 2000**) ile bu yol `SecurityException` verebilir. Bu yüzden karşı uygulamanın kanalını doğrudan yazmak *birincil yol değildir*.

Ayrıca `NotificationManagerService`, bildirimi kayda aldığında ses ve titreşimi dinleyici geri çağrısından bağımsız başlatır. Yalnızca `onNotificationPosted` + `cancelNotification` görsel bildirimi kaldırır ama **ilk 10–50 ms’lik** (kimi OEM’de daha uzun) ses/titreşim sızıntısını her zaman engelleyemez.

#### Birincil yol: Shizuku yetkili bildirim asistanı

Shizuku üzerinden `cmd notification allow_assistant` ile **`NotifyAssistantService`** (`NotificationAssistantService`) kaydedilir:

1. `onNotificationEnqueued()` bildirim henüz ses/titreşim üretmeden (**< 200 ms**) devreye girer.
2. `isEffectivelyMuted` veya `alertMode != PASS_THROUGH` ise `Adjustment.KEY_IMPORTANCE = IMPORTANCE_LOW` döner; sistemin orijinal ses/titreşimi **sıfır sızıntıyla** bastırılır.
3. Susturulmuş paketlerde dinleyici ayrıca `cancelNotification` ile gölge kaydını kaldırır (`AlertPlayer` çalmaz).
4. Susturulmamış ve şekil seçilmiş paketlerde orijinal bildirim gölgede kalabilir (önem düşük, heads-up/ses yok); seçilen mod `AlertPlayer` ile uygulanır:
   - Sesli: uygulama `Ringtone` / `SoundPool` (kısa, seçilebilir ton).
   - Titreşimli: `Vibrator` / `VibrationEffect.createWaveform(...)`.
   - Sessiz: ek çıktı yok; bildirim sessizce görünür.

#### Yedek yol ve dürüst sınırlama

Cihaz veya ROM `allow_assistant` komutunu kısıtlarsa uygulama otomatik olarak `NotificationListenerService` + `AlertPlayer` yedeğine düşer (olası kısa sızıntı arayüzde belirtilir).

**Aynı anda yalnızca bir Bildirim Asistanı aktif olabilir.** Kullanıcıda başka bir asistan (sistem veya üçüncü parti) varsa kaydımız reddedilebilir; bu durumda yedek yol + açık bir uyarı gösterilir. Asistan izni ve dinleyici izni ayrıdır.

### 4.c Dondur / Gizle — tek düğme, alt sayfa

4. ikona basılınca **Dondur veya Gizle** alt sayfası açılır. Shizuku hazır değilse bunun yerine kurulum rehberi açılır. Normal bir uygulama başka bir uygulamayı `PackageManager` ile askıya alamaz veya gizleyemez; bu işlemler Shizuku (UID 2000) ile `pm` üzerinden yürür.

| Seçenek | Komut | Başlatıcı | Veri | Yeniden başlatma | Geri alınır mı? |
|---|---|---|---|---|---|
| **Dondur (önerilen)** | `pm suspend --user 0 <pkg>` / `unsuspend` | İkon kalır, **gri** görünür | Korunur | Kalıcıdır | Evet, temiz |
| **Gizle / Devre Dışı** | `pm disable-user --user 0 <pkg>` / `pm enable` | Başlatıcıdan kalkar | Korunur | Kalıcıdır | Evet |
| **Normal Hale Getir** | `unsuspend` veya `pm enable --user 0` | Eski haline döner | Korunur | — | — |

`pm hide` bazı üreticilerde `MANAGE_USERS` ister veya sistem uygulamalarında kısıtlanır; v1 varsayılanı `disable-user`’dır. `disable-user` da kimi OEM/sistem paketlerinde reddedilebilir — bu durumda arayüzde **net bir hata mesajı** gösterilir, `FreezeMode` geri sarılır. `pm disable` (usersuz) ve `pm uninstall` **kullanılmaz**.

`FreezeMode` Room’da saklanır. Shizuku düşerse kayıt “hedeflenen durum” olarak kalır; yeniden yetki gelince `PackageController.reconcile()` uygulanır.

**Ek güvence (zorunlu kural):** `freezeMode != NONE` ise, `pm` komutuna ek olarak `isEffectivelyMuted == true` olur. Hem asistan (`IMPORTANCE_LOW`) hem dinleyici (`cancelNotification`) o paketin bildirimlerini susturur. “Normal Hale Getir” hem `freezeMode = NONE` yapar hem (başka bir sessiz kuralı yoksa) bu susturmayı kaldırır.

### 4.d İnternet kesme — Shizuku `chain 3` güvenlik duvarı

Root ve VPN **gerekmez**. Android 11+ (13+ üzerinde BPF) yerleşik `connectivity` zincir-3 mekanizması kullanılır, Shizuku `newProcess` / `cmd` ile:

```
cmd connectivity set-chain3-enabled true
cmd connectivity set-package-networking-enabled false <pkg>   # kes
cmd connectivity set-package-networking-enabled true <pkg>    # aç
cmd connectivity get-package-networking-enabled <pkg>         # doğrula
```

5. ikon bir anahtardır: açıkken `internetBlocked = true` yazılır ve komut uygulanır; kapalıyken tersi yapılır. Doğrulama komutu UI durumunu teyit eder. Bu alan diğer kurallardan bağımsızdır.

**Doğrulanmış sınırlama:** Android, `chain 3` BPF kurallarını **cihaz yeniden başlatıldığında temizler**. Bu yüzden:

- `Shizuku.addBinderReceivedListener` tetiklenince, ve
- uygulama ön plana gelince,

veritabanındaki `internetBlocked = true` kuralları otomatik yeniden uygulanır. Kullanıcıya tek satırlık bir durum metni gösterilir (ör. “İnternet kuralları yeniden uygulandı”).

`chain 3` desteklemeyen eski veya özel ROM’larda uygulama açılışında `cmd connectivity` ile yetenek kontrolü yapılır ve **uyumluluk uyarısı** verilir; ikon bu cihazlarda devre dışı bırakılır, diğer dört işlev çalışmaya devam eder.

---

## 5. Servis, yetki ve karar yolu

| Yetki / bileşen | Ne için |
|---|---|
| `BIND_NOTIFICATION_LISTENER_SERVICE` + kullanıcı açması | Yakala, iptal et, yedek şekil yolu |
| `NotificationAssistantService` + `allow_assistant` | Sızıntısız önem ayarı (`onNotificationEnqueued`) |
| `VIBRATE` | `AlertPlayer` titreşim deseni |
| `QUERY_ALL_PACKAGES` (gerekçe ile) | Yüklü uygulama listesi ve ikonlar |
| Shizuku (çalışma anı, UID 2000) | `pm suspend/disable-user`, `allow_assistant`, `cmd connectivity` zincir 3 |

`onNotificationEnqueued` / `onNotificationPosted` yolu (hedef: bellek içi, I/O’suz):

```
sbn.packageName → RuleCache.get()
  → kural yok / PASS_THROUGH ve hasActiveRule değil?  dokunma; return
  → isEffectivelyMuted?          // kalıcı VEYA süreli VEYA freezeMode != NONE
        Adjustment IMPORTANCE_LOW
        cancelNotification(key)
        return
  → alertMode != PASS_THROUGH?
        Adjustment IMPORTANCE_LOW
        AlertPlayer.play(alertMode)
        return
  → (yalnızca internetBlocked ise bildirime dokunulmaz)
```

Shizuku yoksa veya yetkisizse 4. ve 5. düğmeler ile sızıntısız asistan yolu **Shizuku Kurulum Rehberi** alt sayfasını açar:

1. **Yükleyin** — Play Store veya resmi GitHub sürümünden Shizuku.  
2. **Başlatın** — Kablosuz hata ayıklama ile eşleştirip başlatın (root varsa Shizuku içinden doğrudan).  
3. **Yetki verin** — “Shizuku Yetkisi İste” → `Shizuku.requestPermission()`. Rozet **Shizuku: Hazır** olur.

Dinleyici izni susturma/şekil yedeği için; Shizuku izni dondurma/gizleme, asistan kaydı ve internet kesme için gerekir. Rehber bu ayrımı ve yeniden başlatmada zincir-3 kurallarının otomatik yenileneceğini kısa tutar.

---

## 6. Arayüz ilkeleri (önizleme ile kilitlenenler)

- Zemin `#121316`, üst çubuk `#18191D`, kart `#1E2025`, sınır `#2A2D34`, 12 dp köşe, kartlar arası 6–8 dp.
- Aktif süzgeç: mat çelik mavisi `#2E6B8A`. Aktif ikon vurgusu aynı aileden açık cyan (`#7EC8E8` / sınır `#3A7A99`).
- Cam veya bulanık efekt yok; metin keskin, hizalar simetrik.
- Sağdaki 5 düğme ve üstteki 5’li gösterge **aynı ızgaraya** oturur: 32×32, 8 dp yarıçap, 1 dp sınır, 4 dp aralık, 1,75 dp stroke.
- Süzgeç çipleri tek satır, kırpılmadan: Tümü, Sessizde, Süreli Sessiz, İnternet Kesili, Gizli.
- Kurallı uygulamalar listenin üstünde; kuralsız `PASS_THROUGH` satırları doğal bir ayırıcıyla altta.
- Tema: yalnızca bu antrasit koyu palet (v1).

Ana ekran: arama, süzgeç çipleri, sayaç + Shizuku rozeti, beşli gösterge, satır listesi.  
Alt sayfalar: Süreli Sessize Al, Bildirim Şekli Seç, Dondur veya Gizle, Shizuku Kurulum Rehberi.

---

## 7. Karar durumu ve onay sonrası

Kullanıcı tarafından kilitlenenler: ad/paket, `PASS_THROUGH` varsayılanı, kurallı uygulamaların üste sıralanması, çoklu bağımsız kural, 5 simetrik ikon, süreli sessizde haftalık + özel gün/saat, bildirim şeklinde asistan yolu, dondur/gizle alt sayfası, Shizuku `chain 3` ile internet kesme.

Uygulama içinde açıkça gösterilecek sınırlamalar (gizli tutulmaz):

1. Aynı anda yalnızca bir Bildirim Asistanı aktif olabilir; `allow_assistant` kısıtlanırsa dinleyici yedeğine düşülür.  
2. `chain 3` kuralları yeniden başlatmada silinir ve Shizuku bağlanınca yeniden uygulanır.  
3. Bazı üreticiler `disable-user` / `pm hide` komutunu sistem paketlerinde kısıtlayabilir.  
4. `chain 3` yoksa internet kesme o cihazda sunulmaz.

Derleme ve imzalama, bu önizleme ve mimari onaylandıktan sonra başlar.

Önizlemeler: `previews/preview_1_main_list.png`, `previews/preview_2_sheets.png`.
