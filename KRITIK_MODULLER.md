# KRITIK_MODULLER.md — Claude Sonnet 5.5'e yazdırılacak kritik modüller

> Bu dosya hem kullanıcı hem proje yapay zekası (YZ) içindir.
> Neden: Bu modüllerdeki hatalar **sessizdir**. Kod derlenir, ekranda sayı çıkar ama sayı yanlıştır. Bu yüzden bunlar en dikkatli modele yazdırılır, sonra testlerle doğrulanır.
> Kural: `AGENTS.md` §8.

## Kullanım (kullanıcı için)
1. IDE'deki YZ "Bu bir kritik modül, M# promptunu Claude'a ver" dediğinde, claude.ai'de **Claude Sonnet 5.5** seçili yeni bir sohbet aç.
2. Aşağıdaki **ORTAK BAŞLIK** + ilgili **M# promptunu** yapıştır.
3. Sohbete `AGENTS.md` ve `PROJECT_SPEC.md` dosyalarını ekle (ek olarak istenen dosyalar prompt içinde yazar).
4. Claude'un cevabını (kod + testler + varsayımlar + doğrulama adımları) IDE'deki YZ'ye yapıştır ve "bunu entegre et, testleri çalıştır, `PROGRESS.md`'ye yaz" de.
5. Claude'un "telefonda şunu doğrula" dediği adımları **sen** yap. YZ'nin "doğru" demesi yetmez.

---

## ORTAK BAŞLIK (her prompta ekle)

```
Sen kıdemli bir Android/Kotlin ve bilgisayarlı görü mühendisisin. Ekteki AGENTS.md ve PROJECT_SPEC.md dosyalarındaki kurallara aynen uy. Özellikle: sahte/mock/rastgele veri yok, varsayım yapma (emin olmadığın bir noktayı açıkça söyle ve sor), çalıştıramadığın şeyi "test edildi" diye sunma.

Çıktı olarak şunları ver:
1. Kod (Kotlin, yorumlar İngilizce, kullanıcıya görünen metinler Türkçe).
2. Birim testleri: yalnızca analitik/matematiksel olarak doğruluğu kanıtlanabilir girdilerle (ör. bilinen geometri). Uygulama koduna sahte veri koyma.
3. Yaptığın varsayımlar ve emin olmadığın noktalar listesi.
4. Gerçek telefonda gerçek fotoğrafla benim nasıl doğrulayacağıma dair adım adım kontrol listesi.
5. Bu modülde sessiz hata yapılabilecek yerlerin listesi.
Kodu tek seferde dökme: önce yaklaşımı 5-10 satırda özetle, sonra kodu ver.
```

---

## M1 — Koordinat boru hattı (Faz 2–3)

**Neden kritik:** EXIF yönü, ön kamera aynası, normalize landmark → piksel dönüşümü ve sağ/sol göz eşleşmesi. Biri yanlışsa PD yine "makul" görünen bir sayı verir ama yanlıştır.

```
GÖREV: Android'de CameraX ile çekilen fotoğrafı, MediaPipe Face Landmarker ile işlemek için doğru yönde bir Bitmap'e çeviren ve landmark'ları gerçek piksel koordinatlarına dönüştüren modülü yaz.

Gereksinimler:
- CameraX ImageCapture ile kaydedilen JPEG'in EXIF yönünü doğru uygula (döndürme/ayna). Ön ve arka kamera ayrı ele alınsın.
- Ölçüm kaydedilen gerçek fotoğraf üzerinde yapılacak, önizleme üzerinde değil. Ön kamera önizleme aynasının kaydedilen fotoğrafa nasıl yansıdığını (veya yansımadığını) açıkla ve koda doğru yansıt.
- FaceLandmarker (RunningMode.IMAGE) çıktısındaki normalize (0-1) landmark'ları piksele çevir: x genişlikle, y yükseklikle çarpılacak.
- Iris merkezleri için 468 ve 473 indekslerini kullan. Hangisinin öznenin sağ/sol gözü olduğunu VARSAYMA: gerçek bir görüntüde noktaları çizdirip doğrulamak için bir debug katmanı (overlay) yaz ve benim neye bakarak karar vereceğimi anlat. Sonucu tek bir sabitte tut.
- Tüm koordinatlar, "hangi görüntünün piksel uzayında" olduğu belli olacak şekilde tiplenmiş olsun (ör. ImagePoint(x, y, imageWidth, imageHeight)).
- Büyük fotoğrafta bellek taşmasını önle (gerekirse örnekleme, ama ölçüm hassasiyetini düşürmeden; kararını açıkla).

Doğrulama: 4 yönlü (0/90/180/270 EXIF) bir fotoğrafla benim yapacağım manuel test adımlarını yaz.
```

---

## M2 — Geometri çekirdeği: kalibrasyon, PD, montaj yüksekliği (Faz 4–6)

**Neden kritik:** Tezin kalbi. Ölçek, orta hat, monoküler PD ve çerçeve taban çizgisine dik mesafe. Küçük bir formül hatası tüm sonuçları bozar.

```
GÖREV: Tamamen saf (Android'den bağımsız, test edilebilir) Kotlin fonksiyonlarıyla ölçüm çekirdeğini yaz.

Girdi tipleri: görüntü piksel koordinatlarındaki noktalar (Double).
Fonksiyonlar:
1. calibrate(card edge point A, point B) -> mmPerPx, kart genişliği 85.60 mm. Yedek: iris çapı ile kalibrasyon (ortalama 11.7 mm, uyarı etiketiyle; bu sabitin kaynağını doğrulatmadan kesin bilgi gibi sunma).
2. binocularPdMm(rightIris, leftIris, mmPerPx).
3. monocularPdMm(rightIris, leftIris, midlinePointA, midlinePointB, mmPerPx): her iris merkezinin yüz orta hattına DİK uzaklığı. Orta hat noktalarını hangi MediaPipe landmark indekslerinden seçeceğimi gerekçeleriyle öner (burun köprüsü/çene/alın), seçimi sabit ve belgelenmiş yap. Sağ + sol ≈ binoküler PD tutarlılık kontrolünü ve farkı da döndür.
4. fittingHeightMm(irisCenter, frameBottomLeft, frameBottomRight, mmPerPx): çerçeve taban çizgisi iki alt noktadan geçer; yükseklik, iris merkezinden bu çizgiye DİK uzaklıktır (çerçeve eğimi hesaba katılır). Sağ ve sol cam için ayrı ayrı. Hangi alt noktanın hangi cama ait olduğunu net tanımla.
5. Belirsizlik: ölçek hatasının (kart uç noktası ±N piksel) sonuca etkisini hesaplayan bir yardımcı (hata yayılımı), Ödev 2.5.6 için.

Zorunlu:
- Her fonksiyonun KDoc'u birim ve koordinat tanımını (hangi eksen, hangi yön) içersin.
- Birim testleri analitik: ör. iki nokta 100 px, ölçek 0.5 mm/px -> 50 mm; eğik bir taban çizgisi için dik mesafenin elle hesaplanabilir değeri; başın roll eğimi altında monoküler PD toplamının binoküler PD'ye eşitliği; dejenere durumlar (iki nokta aynı, sıfır uzunluklu çizgi) için hata davranışı (değer uydurma, hata/null döndür).
- Hiçbir yerde varsayılan "makul" değer döndürme.

Ek olarak: bu yöntemin fiziksel sınırlılıklarını (kart/çerçeve/pupilla derinlik farkı, kamera paralaksı) 5-8 maddede yaz; tez sınırlılıklar bölümü için kullanılacak.
```

---

## M3 — Poz (yaw/pitch/roll) ve kalite kapıları (Faz 3 ve 5)

**Neden kritik:** `facialTransformationMatrixes` çıktısının eksen ve işaret kuralları kolay karıştırılır. Yanlışsa kalite kapısı ya hep geçer ya hiç geçmez.

```
GÖREV: MediaPipe Face Landmarker'ın facialTransformationMatrixes çıktısından (4x4 matris) yaw, pitch ve roll açılarını derece cinsinden çıkaran bir fonksiyon ve bunu kullanan "kalite kapısı" modülünü yaz.

Gereksinimler:
- Matrisin bellek düzenini (satır/sütun öncelikli) ve koordinat eksen kurallarını (MediaPipe kanonik yüz modeli, eksen yönleri) resmi dokümantasyona dayanarak açıkla. Emin olmadığın bir kural varsa BUNU AÇIKÇA SÖYLE ve kullanıcının gerçek telefonda "başı sağa çevir / yukarı kaldır / yana yatır" diyerek işaretleri doğrulayacağı bir debug ekranı tasarla.
- Euler açı çıkarma sırasını ve gimbal lock durumunu belirt, belgele.
- Kalite kapısı: yüz sayısı, poz eşikleri (yaw/pitch/roll), iris noktası güvenilirliği, parlaklık ve bulanıklık kontrolü. Eşikleri Config'te adlandırılmış sabitler yap ve hepsini "GEÇİCİ, GERÇEK ÖLÇÜMLE AYARLANMALI" diye işaretle; kendin makul sayı uydurup kesin gösterme. Ret nedenleri bir enum olsun (ör. YAW_TOO_LARGE, TOO_DARK, BLURRY...), çünkü Ödev 4.2 için ret nedenlerinin istatistiği tutulacak.
- Bulanıklık için yöntem öner (ör. Laplacian varyansı), gerekçesini ve sınırlarını yaz; OpenCV bağımlılığı eklemeden mümkünse saf Kotlin ile.

Doğrulama: birim testleri bilinen dönüşüm matrisleriyle (analitik olarak üretilmiş) yapılsın.
```

---

## M4 — Dokunmatik işaretleme ekranı: zoom/pan ve koordinat geri dönüşümü (Faz 4 ve 6)

**Neden kritik:** Kullanıcı zoom yapılmış, kaydırılmış, ekrana sığdırılmış (letterbox) bir fotoğrafa dokunur. Bu dokunuşun gerçek piksel koordinatına doğru dönmemesi klasik sessiz hatadır ve kart/çerçeve işaretlemesini bozar.

```
GÖREV: Jetpack Compose'ta, kaydedilmiş bir fotoğraf üzerinde kullanıcının hassas nokta işaretleyebildiği bir bileşen yaz (kalibrasyon kartı uçları ve çerçeve alt noktaları için).

Gereksinimler:
- Pinch-zoom ve pan desteği; yüksek zoom'da hassas dokunma için büyüteç veya nokta sürükleyerek ince ayar.
- Ekran koordinatı -> görüntünün gerçek piksel koordinatı dönüşümü; ContentScale, letterbox boşlukları, zoom ve pan birlikte hesaba katılsın. Dönüşüm saf bir sınıfta (ör. ViewToImageTransform) olsun ve birim testi olsun (analitik: bilinen ölçek/ötelemeyle).
- İşaretlenen noktalar tekrar çizilirken (ters dönüşüm) aynı yere gelsin; ekran döndürme veya yeniden çizimde kaymasın.
- Noktalar ImagePoint olarak (görüntü genişlik/yükseklik bilgisiyle) döndürülsün (M1 ile aynı tip).
- Nokta sayısı ve sırası dışarıdan verilsin (ör. "kartın sol ucu", "kartın sağ ucu"), kullanıcıya Türkçe yönlendirme göster.

Doğrulama: Fotoğrafta bilinen iki köşeyi farklı zoom seviyelerinde işaretlediğimde kaydedilen piksel koordinatlarının aynı kaldığını gösteren manuel test adımları yaz.
```

---

## M5 — İstatistik modülü (Faz 9)

**Neden kritik:** Formül hatası tezde yanlış sonuç demektir. Tekrarlanabilirlik ve Bland–Altman kolay yanlış yazılır.

```
GÖREV: Uygulamanın kayıtlarından (uygulama değeri, referans değer, katılımcı kodu, çekim koşulları, ret nedeni) istatistik üreten saf Kotlin modülünü yaz.

Hesaplanacaklar (tek ölçüm türü için; PD, mPD sağ/sol, montaj yüksekliği sağ/sol ayrı ayrı):
- Hata = uygulama - referans; MAE; RMSE; ortalama sapma (bias); hata standart sapması.
- Bland-Altman: ortalama fark ve uyum sınırları (bias ± 1.96 SD), noktaların (ortalama, fark) verisi. Örneklem standart sapmasında n-1 kullan ve belirt.
- Tekrarlanabilirlik: aynı katılımcı + aynı koşulda tekrar ölçümlerin katılımcı içi standart sapması (within-subject SD). Formülü ve kaç tekrar gerektiğini açıkla.
- Kullanıcının belirlediği toleransa (mm) göre "tolerans içi oran".
- Tespit başarı oranı ve ret nedeni dağılımı (Ödev 4.2).
- Koşul gruplarına göre aynı istatistikler (Ödev 4.7).
- n çok küçükse (ör. n<2 veya SD tanımsız) değer UYDURMA; "yetersiz veri" döndür.

Zorunlu: Birim testleri elle hesaplanabilir küçük kümelerle (ör. 3-5 sayı) yapılsın ve beklenen sonuçlar test içinde adım adım hesaplanmış olsun. Boş liste, tek eleman, NaN ve eksik referans durumlarını ele al. Her formülü KDoc'ta açıkla ki tezde kullanabileyim. Kullanmak istediğin hazır istatistik kütüphanesi varsa önce sor.
```

---

## Not
Bu beş modülün dışındaki işleri (ekranlar, Room kayıt, CSV dışa aktarma, izinler, `.gitignore` vb.) proje YZ'si kendisi yazabilir. Yine de her faz sonunda `AGENTS.md` §4 doğrulaması yapılır.
