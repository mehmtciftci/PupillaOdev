# PROJECT_SPEC.md — Pupilla Mesafesi ve Montaj Yüksekliği Ölçüm Uygulaması

> Bu dosya projenin TEK doğruluk kaynağıdır. Yapay zeka (YZ) bu dosyayı okumadan kod yazmaz.
> Bu dosyayı kullanıcının onayı olmadan DEĞİŞTİRME. Değişiklik gerekiyorsa `PROGRESS.md` içindeki "Açık Sorular" bölümüne yaz ve kullanıcıya sor.
> Kurallar için: `AGENTS.md`. Durum ve kaldığımız yer için: `PROGRESS.md`.

---

## 0. Özet

**Proje adı (çalışma adı):** PupilÖlç

**Ödev başlığı:** Cep Telefonu Kamerası Kullanılarak Yüz Görüntülerinden Pupilla Mesafesi ve Gözlük Camı Montaj Yüksekliğinin Otomatik Belirlenmesine Yönelik Mobil Uygulama Geliştirilmesi

**Amaç:** Telefon kamerasıyla çekilen gerçek bir yüz fotoğrafından:
1. Sağ ve sol pupilla (iris) merkezlerini tespit etmek,
2. Binoküler PD ile sağ/sol monoküler PD'yi milimetre olarak hesaplamak,
3. Gözlük çerçevesi takılıyken sağ/sol cam montaj yüksekliğini milimetre olarak hesaplamak,
4. Sonuçları referans (pupillametre/cetvel) ölçümlerle karşılaştırıp hata istatistiklerini (MAE, RMSE, tekrarlanabilirlik) üretmek.

**Platform:** Android (test cihazı: kullanıcının Android telefonu).
**Dil / araçlar:** Kotlin, Jetpack Compose, CameraX, MediaPipe Tasks Vision (Face Landmarker), Gradle (Kotlin DSL). minSdk 26.
**Veri politikası:** Uygulamada HİÇBİR sahte (mock/fake/rastgele/örnek/sabit kodlanmış) ölçüm verisi bulunmaz. Ekrandaki her sayı gerçek bir kamera görüntüsünden hesaplanır veya kullanıcının gerçekten girdiği bir değerdir.
**Gizlilik:** Tüm işlem cihazda yapılır. İnternete görüntü veya veri gönderilmez. Katılımcı adı tutulmaz, sadece anonim kod.

---

## 1. Ödevin bölümleri ile uygulamanın eşlemesi (hiçbir başlık atlanmamalı)

| Ödev bölümü | Uygulamadaki karşılığı | Faz |
|---|---|---|
| 2.4.1–2.4.3 Dijital görüntü, piksel, ön işleme | Görüntü yakalama, EXIF döndürme, ölçek, gerekirse kontrast/gri tonlama | 2, 3 |
| 2.4.4–2.4.7 Yüz tespiti, işaret noktaları, sınırlayıcı kutu, ilgi bölgesi | MediaPipe Face Landmarker, göz ROI | 3 |
| 2.4.8 Kamera perspektifi, bozulma | Poz (yaw/pitch/roll) kontrolü, mesafe uyarısı | 3, 4 |
| 2.4.9, 2.5.3 Piksel→mm dönüşümü, kalibrasyon | Kredi kartı kalibrasyonu (+ iris çapı yedek yöntemi) | 4 |
| 2.5.1–2.5.2 Pupilla merkezleri, piksel PD | İris merkezi noktaları, öklid mesafesi | 5 |
| 2.5.5 Monoküler PD | Yüz orta hattına dik uzaklık | 5 |
| 2.5.4, 2.5.6 Perspektif etkisi, belirsizlik | Kalite kapıları + belirsizlik bilgisi | 4, 5, 9 |
| 2.6.1–2.6.4 Montaj yüksekliği | Çerçeve alt kenarı işaretleme + pupilla yüksekliği | 6 |
| 2.6.5 Çerçeve eğimi | Çerçeve taban çizgisine dik mesafe | 6 |
| 2.6.6 Takılı/takılmadan yaklaşım | Çerçeve takılı mod (zorunlu), takılmadan mod yalnızca PD için | 5, 6 |
| 2.7.1–2.7.6 Mobil mimari, kamera, kütüphaneler, gerçek zamanlı, UI | Faz 1–3, 7 | 1–3, 7 |
| 2.7.7, 3.13 Veri güvenliği, etik | Rıza ekranı, anonim kod, yerel depolama, silme | 10 |
| 2.8.1–2.8.2 Referans, MAE, RMSE | Referans değer girişi + istatistik ekranı | 8, 9 |
| 2.8.3 Tekrarlanabilirlik | Aynı kişide tekrar ölçümler, SD | 9 |
| 2.8.4 Aydınlatma, yansıma, görüntü kalitesi | Kalite kapıları (parlaklık, bulanıklık) + kayıt alanları | 3, 8 |
| 2.8.5–2.8.6 Yüz yapısı, baş hareketi, kamera konumu | Katılımcı notları, poz verisi kaydı | 8 |
| 4.2 Yüz ve pupilla tespit performansı | Tespit başarı oranı ve ret nedenleri istatistiği | 9 |
| 4.7 Görüntü kalitesi ve çekim koşullarının etkisi | Koşullara (ışık, yansıma, mesafe) göre gruplanmış hata analizi | 9 |
| 3.1–3.3 Tasarım, donanım/yazılım, ortam | `PROGRESS.md` ortam bölümü + README | 0, 11 |
| 3.4 Çekim protokolü | Uygulama içi protokol sayfası + sabit parametre kaydı | 2, 7 |
| 3.12 İstatistik | Faz 9 | 9 |
| 4.x Bulgular | Kullanıcı gerçek ölçüm toplar, uygulama dışa aktarır | 11 |

> Not: Ödev bölüm 1.x, 2.1–2.3 (kuramsal/geleneksel yöntemler), 3.1–3.3, 4.9 ve 5.x yazım/kuram bölümleridir; uygulama kodu gerektirmez, kullanıcı yazar. Uygulama bu bölümlere yalnızca gerçek veri ve ortam bilgisi sağlar.

---

## 2. Teknik tasarım kararları

> Dikkat: Bu bölümdeki 2.x numaraları bu dosyanın kendi numaralarıdır. Ödevin bölüm numaralarına atıf yaparken her zaman "Ödev 2.5.3" gibi "Ödev" ön ekini kullan.

### 2.1 Yüz ve iris tespiti
- MediaPipe **Face Landmarker** (478 nokta; iris noktaları dahil). Model dosyası: `face_landmarker.task`, Google'ın resmi model deposundan indirilir (`https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task`) ve `app/src/main/assets/` altına konur. Bu gerçek bir eğitilmiş modeldir, sahte veri değildir.
- Çekilmiş fotoğraf için `RunningMode.IMAGE` (doğruluk), canlı önizleme rehberliği için `RunningMode.LIVE_STREAM`.
- `numFaces = 1`, `outputFacialTransformationMatrixes = true` (poz kontrolü için).
- İris merkez indeksleri (MediaPipe topolojisi): **468** ve **473**. Hangisinin öznenin sağ/sol gözü olduğunu YZ **varsayamaz**; gerçek bir görüntüde noktaları çizdirip doğrulamalı ve bulguyu `PROGRESS.md` karar günlüğüne yazmalıdır.
- İris kontur noktaları (469–472 ve 474–477) iris çapı yedek kalibrasyonu ve doğrulama için kullanılır.

### 2.2 Koordinat dönüşümü (klasik hata noktaları)
- Landmark'lar normalize (0–1) gelir. Piksele çevirirken **x'i genişlikle, y'yi yükseklikle** çarp. Tek ölçekle çarpmak hatalıdır.
- Fotoğrafın EXIF yönü uygulanmadan landmark çalıştırılmamalıdır.
- Ön kamera önizlemesindeki ayna görüntüsü ile kaydedilen fotoğrafın yönü karıştırılmamalıdır. Ölçüm her zaman **kaydedilen gerçek fotoğraf** üzerinde yapılır, önizleme üzerinde değil.

### 2.3 Kalibrasyon (piksel → mm)
- **Birincil yöntem:** Standart banka/kimlik kartı (ISO/IEC 7810 ID-1: 85,60 × 53,98 mm). Kart, yüze/alın hizasına, kamera düzlemine paralel tutulur. Karttan iki uç nokta (sol-sağ kenar) kullanıcı tarafından ekranda dokunarak işaretlenir (v1). Ölçek: `mm_per_px = 85.60 / kart_genişliği_px`.
- **Yedek yöntem:** İris çapı (yatay görünür iris çapı ort. ≈ 11,7 mm). Bireysel değişim nedeniyle hatası daha büyüktür. Sonuçta "yedek kalibrasyon" etiketi ve uyarı gösterilir. Bu sabitin kaynağı tezde kullanılacaksa YZ kaynağı **doğrulatmadan** uydurmaz, "kaynak gerekli" diye işaretler.
- Kartın pupilla düzleminden farklı derinlikte olması bir hata kaynağıdır. Bu, `Sınırlılıklar` bölümüne ve sonuç ekranında bilgi notuna yazılır.
- İsteğe bağlı gelecek iş: otomatik kart tespiti (OpenCV), Camera2 iç parametreleri.

### 2.4 Pupilla mesafesi
- `PD_px = öklid(iris_merkez_sağ, iris_merkez_sol)`; `PD_mm = PD_px × mm_per_px`.
- **Monoküler PD:** Yüz orta hattı, yüz işaret noktalarından (burun köprüsü ve çene/alın noktaları) tanımlanır; hangi indekslerin kullanıldığı karar günlüğüne yazılır. Her pupillanın orta hatta **dik uzaklığı** monoküler PD'dir. Sağ + sol ≈ binoküler PD olmalıdır, fark kalite kontrolü olarak gösterilir.
- Başın roll eğimi, orta hat ve pupilla çizgisi üzerinden hesaba katılır. Yaw/pitch belirlenen eşiği aşarsa çekim reddedilir ve kullanıcıdan tekrar çekmesi istenir. Eşikler `Config` içinde tutulur ve **gerçek ölçümlerle ayarlanır**, başlangıç değerleri `PROGRESS.md`'de "geçici, doğrulanmamış" etiketiyle yazılır.

### 2.5 Montaj yüksekliği
- Kullanıcı çerçeve takılıyken çekilmiş fotoğrafta her iki camın **alt kenarının en alçak noktasını** dokunarak işaretler (v1, manuel referans; otomatik çerçeve tespiti kapsam dışı).
- Çerçeve taban çizgisi iki alt nokta ile tanımlanır (çerçeve eğimi bu şekilde hesaba katılır).
- `Montaj yüksekliği = pupilla merkezinden taban çizgisine dik mesafe (px) × mm_per_px`. Sağ ve sol ayrı hesaplanır.
- Bu değer "boxing" sisteminde cam alt kenarından pupilla merkezine olan yükseklik olarak tanımlanır. Tanım değişirse karar günlüğüne yazılır.

### 2.6 Kalite kapıları (düşük kalitede ölçüm üretme, uydurma)
Aşağıdakilerden biri sağlanmazsa ölçüm sonucu **gösterilmez**, nedeni açıkça yazılır:
- Yüz bulunamadı / birden fazla yüz
- Poz eşiği aşıldı (yaw/pitch/roll)
- Göz kapalı / iris noktaları güvenilir değil
- Görüntü çok karanlık veya bulanık (eşikler gerçek görüntülerle ayarlanır)
- Kalibrasyon yapılmadı

### 2.7 Çekim protokolü (v1)
- **Tek fotoğraf:** Kalibrasyon kartı, yüz ve takılı çerçeve aynı fotoğrafta olur (ölçek ile ölçülen nesneler aynı görüntüde olmalı). Kart, alın/kaş hizasında, pupillaları ve çerçeveyi kapatmayacak şekilde tutulur. *(Kullanıcı onayı bekleyen karar: tek fotoğraf mı, PD için ayrı fotoğraf mı; bkz. `PROGRESS.md` Açık Sorular.)*
- **Kamera göz hizasında** ve yüze karşı paralel tutulur. Kamera göz hizasından yüksek/alçaksa montaj yüksekliğinde paralaks hatası oluşur.
- **Mesafe:** Çekim mesafesi her çekimde aynı tutulur ve kaydedilir. Hangi mesafenin kullanılacağını kullanıcı/danışman belirler, YZ uydurmaz.
- **Derinlik farkı:** Kart, çerçeve ön düzlemi ve pupilla farklı derinliklerdedir; bu ölçek hatası kaynağıdır ve sonuç ekranında bilgi notu olarak gösterilir.
- Aydınlatma yüze eşit ve yansımasız olmalı, gözlük camı yansıması iris noktalarını bozuyorsa çekim tekrarlanır.

---

## 3. Veri modeli

Her ölçüm kaydı (yerel Room veritabanı veya JSON/CSV; YZ seçer ve karar günlüğüne yazar):
- `participant_code` (anonim, ör. K001), `measurement_id`, `timestamp`
- Görüntü dosya yolu (uygulama özel depolaması), görüntü genişlik/yükseklik
- Kalibrasyon yöntemi, `mm_per_px`, kart uç noktaları
- Pupilla merkezleri (px), PD_px
- Hesaplanan: PD_mm, mPD_sağ_mm, mPD_sol_mm, MY_sağ_mm, MY_sol_mm
- Poz: yaw, pitch, roll
- Çekim koşulları: telefon modeli, kamera (ön/arka), tahmini mesafe (kullanıcı girer), ortam ışığı notu, gözlük/yansıma notu
- **Referans değerler** (kullanıcının gerçekten girdiği): ref_PD, ref_mPD_sağ/sol, ref_MY_sağ/sol, referans yöntemi (pupillametre/cetvel/diğer), ölçümü yapan kişi
- Not alanı

CSV dışa aktarımı: tüm kayıtlar tek dosyada, Türkçe ondalık sorunlarına karşı nokta ondalık ve UTF-8.

---

## 4. Fazlar ve kabul kriterleri

Her faz bitmeden sonrakine geçilmez. Faz bitince `PROGRESS.md` güncellenir.

### Faz 0 — Ortam
- Android Studio, SDK, JDK sürümleri kaydedilir; `git init`; telefonda geliştirici seçenekleri ve USB hata ayıklama açılır; `adb devices` ile telefon görünür.
- **Kabul:** Boş proje telefonda açılır.

### Faz 1 — İskelet
- Kotlin + Compose projesi, paket yapısı (`camera/`, `vision/`, `measure/`, `data/`, `ui/`, `analysis/`), `Config` nesnesi.
- **Kabul:** `./gradlew assembleDebug` hatasız; telefonda açılır.

### Faz 2 — Kamera ve fotoğraf yakalama (2.7.2, 3.4)
- CameraX önizleme + fotoğraf çekme; kamera izni; ön/arka kamera seçimi; çekilen fotoğrafın EXIF yönüyle doğru kaydedilmesi.
- **Kabul:** Gerçek fotoğraf çekilir, doğru yönde kaydedilir ve tekrar yüklenebilir.

### Faz 3 — Yüz/iris tespiti (2.4.4–2.4.7, 3.5, 3.6)
- Model yüklenir, çekilmiş fotoğrafta landmark çalışır, iris merkezleri ve göz ROI'si fotoğraf üzerinde çizilir.
- Sol/sağ indeks doğrulaması gerçek görüntüde yapılır (bkz. 2.1).
- **Kabul:** Gerçek bir yüzde iris merkezleri gözün ortasına gözle doğrulanabilir şekilde oturur.

### Faz 4 — Kalibrasyon (2.5.3, 3.9)
- Kartın iki ucunu işaretleme arayüzü (büyütme/zoom ile hassas dokunma), `mm_per_px` hesabı, iris çapı yedek yöntemi.
- **Kabul:** Bilinen gerçek bir nesne (ör. cetvelle ölçülmüş 10 cm'lik bir çizgi) fotoğrafta kalibre edilip ölçüldüğünde mm değeri makul farkla geri bulunur. Fark kaydedilir.

### Faz 5 — Pupilla mesafesi (2.5, 3.7)
- Binoküler ve monoküler PD hesabı + kalite kapıları.
- **Kabul:** Hesap fonksiyonları analitik girdilerle birim testten geçer (test verisi yalnızca `test/` içinde, uygulamada gösterilmez). Gerçek fotoğrafta sonuç ekranda görünür.

### Faz 6 — Montaj yüksekliği (2.6, 3.8)
- Çerçeve alt noktası işaretleme, taban çizgisi, dik mesafe hesabı, sağ/sol.
- **Kabul:** Birim testler + gerçek çerçeveli fotoğrafta sonuç.

### Faz 7 — Arayüz (2.7.6, 3.10)
- Ekranlar: Ana ekran → Rıza → Katılımcı kodu → Çekim rehberi → Kamera → Kalibrasyon → İşaretleme → Sonuç → Referans girişi → Kayıtlar → İstatistik/Dışa aktar.
- Türkçe arayüz; hata mesajları anlaşılır.
- **Kabul:** Baştan sona tek akışta gerçek ölçüm alınır.

### Faz 8 — Referans ölçüm ve kayıt (2.8.1, 3.11)
- Referans değerleri kullanıcı girer, kayıtla eşleşir, düzenlenebilir.
- **Kabul:** Kayıt kalıcıdır (uygulama kapatılıp açılınca duruyor).

### Faz 9 — İstatistik (2.8.2–2.8.6, 3.12)
- Ölçüm başına hata (uygulama − referans), MAE, RMSE, ortalama sapma (bias), Bland–Altman verisi, aynı katılımcıda tekrar ölçümlerin SD'si, tolerans içi oranı (eşik kullanıcı tarafından ayarlanır).
- N çok küçükse bunu ekranda belirt.
- **Tespit performansı (Ödev 4.2):** Her çekim denemesi (başarılı ve reddedilen) ret nedeniyle kaydedilir; tespit başarı oranı ve ret nedenlerinin dağılımı gösterilir.
- **Koşul etkisi (Ödev 4.7):** Hata, kayıttaki çekim koşullarına (ışık, yansıma, mesafe, kamera) göre gruplanarak gösterilir.
- **Kabul:** Elle hesaplanmış küçük bir gerçek veri setiyle (kullanıcının girdiği) sonuçlar tutar.

### Faz 10 — Gizlilik ve etik (2.7.7, 3.13)
- Rıza metni (kullanıcı onaylar), anonim kod, veriyi yalnızca uygulamaya özel depolamada tutma (CSV dışa aktarma yalnızca kullanıcının başlattığı kaydet/paylaş penceresiyle yapılır, görüntüler varsayılan olarak dışa aktarılmaz), "tüm verileri sil" ve "tek kaydı sil", internet izni **yok** (manifest'te `INTERNET` olmayacak; model dosyası assets içinde gelir).
- **Kabul:** Manifest kontrol edilir, silme çalışır.

### Faz 11 — Saha çalışması ve teslim (4.x, 5.x)
- **Bu faz kullanıcının işidir, YZ veri üretemez.** Gerçek katılımcılarla çekim yapılır, referans ölçüm girilir, CSV dışa aktarılır.
- YZ yardımı: README, kurulum/kullanım kılavuzu, mimari özeti, sınırlılıklar listesi, ekran görüntüsü listesi, CSV'den tablo/grafik üretme (yalnızca gerçek CSV'den).
- **Kabul:** `README.md` ile projeyi başka biri kurup çalıştırabilir.

---

## 5. Kapsam dışı (v1)
- Otomatik çerçeve/cam tespiti, otomatik kart tespiti, iOS sürümü, bulut/hesap sistemi, yakın PD (near PD) ölçümü, progresif cam kanal uzunluğu.
- Bunlar `5.4 Gelecek Çalışmalar` bölümüne yazılabilir.

## 6. Bilinen sınırlılıklar (ödevin 1.6 ve 4.8 bölümleri için)
- Kart ile pupilla farklı derinlikte olabilir (ölçek hatası).
- Telefon kamerası lens bozulması ve perspektif.
- Yansıyan/renkli cam, ağır makyaj, gölge iris tespitini etkileyebilir.
- Tek model/telefon ile test sonuçları genellenemez.
- Referans ölçümün kendisi de hata içerir (ölçümü yapan kişiye bağlı).

## 7. Kullanıcının yapması gerekenler (YZ yapamaz)
1. Android Studio kurmak, telefonu bağlamak.
2. Gerçek katılımcı bulmak, rıza almak (kurum etik kuralları varsa onları öğrenmek).
3. Referans ölçümü almak (pupillametre veya en azından cetvel; hangi yöntem kullanıldı kaydedilmeli).
4. Çekim protokolüne uyarak fotoğraf çekmek.
5. CSV'yi dışa aktarıp ödevin 4. bölümüne yorumlamak.
6. YZ'nin yazdığı kodu telefonda çalıştırıp sonucu gözle doğrulamak.
