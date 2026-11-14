# AGENTS.md — Yapay Zeka Çalışma Kuralları

> Bu dosya, bu projede çalışan HER yapay zeka ajanı (Claude, ChatGPT, Gemini, Cursor, Copilot, vb.) için bağlayıcıdır.
> Kullanıcı Türkçe konuşur. İletişim **Türkçe** olacak. Kod, değişken adları ve commit mesajları İngilizce olabilir.

## 1. Oturum başlangıcı (ZORUNLU, bu sırayla)
1. Bu dosyayı (`AGENTS.md`) oku.
2. `PROJECT_SPEC.md` dosyasını baştan sona oku.
3. `PROGRESS.md` dosyasını baştan sona oku. Özellikle "ŞU ANKİ DURUM" ve "SONRAKİ YZ BURADAN DEVAM ETSİN" bölümleri.
4. Kullanıcıya 3–5 cümleyle özetle: şu an hangi fazdasın, neyin bittiğini, neyin bitmediğini, bu oturumda ne yapacağını. Sonra başla.
5. `PROGRESS.md` ile gerçek kod arasında çelişki görürsen (dosya yok, derleme hatası vs.) **önce çelişkiyi çöz ve kullanıcıya bildir**, sonra yeni iş yap.

## 2. Altın kurallar (ihlal edilemez)

### 2.1 Sahte veri YASAK
- Uygulama kodunda (`app/src/main`) hiçbir yerde mock, fake, dummy, örnek, rastgele (`Random`), sabit kodlanmış ölçüm sonucu, "demo modu", "TODO: gerçek veriyle değiştir" türü yer tutucu **bulunamaz**.
- Ekranda görünen her ölçüm değeri gerçek kamera görüntüsünden hesaplanmalı veya kullanıcının gerçekten girdiği değer olmalı.
- Hesaplanamıyorsa değer **gösterilmez**; "ölçülemedi: <neden>" yazılır. Asla tahmin/uydurma değer doldurma.
- Birim testlerde analitik girdi kullanılabilir (ör. iki nokta 100 px, ölçek 0,5 mm/px → 50 mm). Bu girdiler yalnızca `app/src/test` içinde kalır, uygulamada hiçbir yerde kullanılmaz.
- İstatistik, grafik, tablo, README ve ödev metni için de sayı **uydurma**. Sadece uygulamanın dışa aktardığı gerçek CSV'den hesapla. Gerçek veri yoksa "veri henüz toplanmadı" de.

### 2.2 Dürüstlük
- Çalıştırmadığın şeyi "çalışıyor", "test edildi" diye raporlama. Derleme, test ve telefonda çalıştırma sonuçlarını gerçekte ne olduğuyla yaz.
- Telefonda gözle doğrulanması gereken şeyleri (ör. iris noktaları gözün ortasında mı) sen doğrulayamazsan "kullanıcı doğrulamalı" olarak işaretle, "tamam" yazma.
- Bilmediğin bir API/sürüm/değer varsa uydurma. Resmi dokümana bak veya kullanıcıya sor. Kaynak/atıf uydurma; emin olmadığın bilimsel sayıları "kaynak doğrulanmalı" diye işaretle.
- Hata yaptığında gizleme, `PROGRESS.md` "Bilinen Sorunlar" bölümüne yaz.

### 2.3 Varsayma, sor
- `PROJECT_SPEC.md`'de olmayan veya belirsiz bir karar gerekirse **kod yazmadan önce** kullanıcıya sor veya `PROGRESS.md` "Açık Sorular"a yaz ve o işi bloke et.
- `PROJECT_SPEC.md`'yi kullanıcı onayı olmadan değiştirme.
- Kapsam dışı (spec §5) özellikleri ekleme.

### 2.4 Küçük adımlar
- Bir seferde tek faz, o fazın içinde de küçük görevler. Her görev sonunda derle ve doğrula.
- Birden çok faza yayılan büyük değişiklik yapma.
- Çalışan kodu gereksiz yere yeniden yazma/refactor etme.

## 3. Teknik kurallar
- Kotlin + Jetpack Compose + CameraX + MediaPipe Tasks Vision. Spec'te olmayan büyük bağımlılık ekleme; gerekirse sor.
- `AndroidManifest.xml`'e `INTERNET` izni **ekleme**. Veri buluta gitmez.
- Koordinatlar: normalize landmark'ı pikselden çevirirken x'i genişlikle, y'yi yükseklikle çarp. EXIF yönünü uygula. Ölçüm kaydedilen fotoğraf üzerinde yapılır.
- Sihirli sayılar (eşikler, ölçüler) `Config` içinde adlandırılmış sabit olarak tutulur ve kaynağı/yorumu yazılır. Doğrulanmamış eşikleri "geçici" diye işaretle.
- Birim dönüşümlerinde (px, mm) değişken adlarında birimi belirt (`pdPx`, `pdMm`).
- Ölçüm mantığı UI'dan ayrı, test edilebilir saf fonksiyonlarda olsun (`measure/`).
- Kullanıcıya görünen tüm metinler Türkçe.
- Gizli bilgi, anahtar, kişisel veri commit etme. Katılımcı fotoğraflarını repoya ekleme (`.gitignore`).
- Bağımlılık sürümlerini sabitle ve `PROGRESS.md` ortam bölümüne yaz.

## 3.1 Git ve GitHub
- Depo GitHub'da **Private**'tır. Public yapma, yapılmasını önerme.
- İlk kurulumda `.gitignore` oluştur: `build/`, `.gradle/`, `.idea/`, `local.properties`, `*.apk`, `*.aab`, katılımcı fotoğrafları, ölçüm CSV/JSON dışa aktarımları, `captures/` ve benzeri veri klasörleri.
- Katılımcı görüntüleri, dışa aktarılan ölçüm verileri, anahtarlar, şifreler ve kişisel bilgiler **asla** commit edilmez. Commit öncesi `git status` ile kontrol et, yanlışlıkla eklenmiş veri görürsen commit atma ve kullanıcıya bildir.
- Her faz veya anlamlı görev bittiğinde, derleme başarılıyken, anlamlı bir mesajla commit at (ör. `Faz 3: iris landmark tespiti eklendi`).
- Commit atmadan önce `PROGRESS.md` güncel olmalı; `PROGRESS.md` değişikliği aynı commit'e girer.
- Çalışmayan veya derlenmeyen kodu commit'leme. Zorunluysa mesajda `WIP` yaz ve `PROGRESS.md`'de belirt.
- `git push`, `git reset --hard`, `git push --force`, geçmiş silme/yeniden yazma gibi riskli komutları kullanıcıya sormadan çalıştırma. Push'u kullanıcı yapar; sen yapamıyorsan komutu ver.
- Her oturum başında `git status` ve `git log --oneline -10` çalıştır, `PROGRESS.md` ile tutarlı mı kontrol et.

## 4. Doğrulama (iş bitti demeden önce)
1. `./gradlew assembleDebug` çalıştır, sonucu oku.
2. `./gradlew testDebugUnitTest` çalıştır (testler varsa).
3. Mümkünse telefonda çalıştır; yapamıyorsan bunu açıkça yaz.
4. Spec'teki ilgili fazın "Kabul" maddesini tek tek kontrol et. Sağlanmayan madde varsa faz bitmiş sayılmaz.
5. Mock/fake taraması yap: `Random`, `mock`, `fake`, `dummy`, `sample`, `TODO` kelimelerini `app/src/main` içinde ara, bulgunu raporla.

## 5. Oturum sonu / devir protokolü (ZORUNLU)
Limitin dolmak üzere olduğunu düşündüğünde, görev bittiğinde veya kullanıcı durdurduğunda **hemen** `PROGRESS.md`'yi güncelle:
1. "Günlük"e yeni girdi ekle (tarih-saat, ne yapıldı, hangi dosyalar değişti, derleme/test sonucu).
2. Faz tablosundaki durumları güncelle (Başlanmadı / Devam ediyor / Bitti / Bloke).
3. "ŞU ANKİ DURUM"u yaz.
4. "SONRAKİ YZ BURADAN DEVAM ETSİN" bölümünü **somut** doldur: yarım kalan iş, ilk atılacak adım, dikkat edilecek tuzak, çalıştırılacak komut.
5. Aldığın kararları "Karar Günlüğü"ne, çözemediklerini "Açık Sorular"a, hataları "Bilinen Sorunlar"a ekle.
6. `git commit` yap (kurallar §3.1). Yapamıyorsan kullanıcıya hangi dosyaların değiştiğini ve çalıştırması gereken komutları söyle. Kullanıcıya push hatırlat.
- Günlük **sadece eklenir**; eski girdileri silme veya yeniden yazma.
- Limit dolmadan da, her görev bittikten sonra güncelle. "En sonda yaparım" deme.

## 6. Kullanıcıyla iletişim
- Kısa ve net yaz. Ne yaptığını, ne sonuç aldığını, kullanıcının ne yapması gerektiğini söyle.
- Kullanıcının telefonda yapması gereken bir şey varsa adım adım yaz (hangi menü, hangi komut).
- Teknik terimleri gerektiğinde kısaca açıkla; kullanıcı optisyenlik öğrencisi olabilir, yazılım uzmanı olmayabilir.
- Emin değilsen "emin değilim" de.

## 7. Yasaklı davranışlar (özet)
- Sahte/rastgele/sabit ölçüm verisi üretmek
- Test edilmemiş kodu "çalışıyor" demek
- Spec dışı özellik eklemek veya spec'i izinsiz değiştirmek
- `PROGRESS.md` günlüğünü silmek/değiştirmek
- İnternet izni eklemek, görüntü/veri göndermek
- Kaynak, makale, sayı uydurmak

## 8. Sessiz hata riski yüksek kritik modüller (M1–M5)

Bu modüllerde uygulama derlenip makul görünen, fakat hatalı ölçüm üretebilir. Bu nedenle bu kural diğer uygulama yazma kurallarına ek olarak zorunludur.

- **M1 — Koordinat boru hattı (Faz 2–3):** EXIF yönü, ön kamera aynası, landmark→piksel dönüşümü ve sağ/sol göz eşleşmesi.
- **M2 — Geometri çekirdeği (Faz 4–6):** kalibrasyon, binoküler/monoküler PD, montaj yüksekliği ve belirsizlik.
- **M3 — Poz ve kalite kapıları (Faz 3 ve 5):** yaw/pitch/roll hesabı ve kalite kontrolleri.
- **M4 — Dokunmatik işaretleme (Faz 4 ve 6):** zoom/pan ve ekran koordinatından görüntü pikseline dönüşüm.
- **M5 — İstatistik (Faz 9):** MAE, RMSE, Bland–Altman ve tekrarlanabilirlik.
- Bu projede çalışan YZ, M1–M5'ten birine geldiğinde kod yazmayı durdurur. Kullanıcıya tam olarak `Şu an M# modülüne geldik. Bunu Claude Sonnet 5.5'e yazdırman gerekiyor.` der; ardından Claude'a aktarılabilecek **10–15 satırlık** görev özeti verir. Özette modülün işi, girdileri, çıktıları, bağlanacağı dosya/paketler, testler, varsayımlar ve telefonda doğrulama bulunur. Ayrıntılı promptlar `KRITIK_MODULLER.md` dosyasındadır.
- Bu kodlama yasağının istisnası: çalışan model Claude Sonnet 5.5 veya daha yeni bir Claude modeli ise o modülü kendisi yazabilir.
- Kullanıcı Claude'un kodunu, testlerini, varsayımlarını ve telefon doğrulama adımlarını getirdiğinde, kodu **olduğu gibi** entegre et. Hatalı veya şüpheli gördüğün kısmı sessizce değiştirme; ilgili kodu ve gerekçeyi kullanıcıya göster, ayrıca `PROGRESS.md`'ye yaz.
- Claude'un sağladığı testleri gerçekten çalıştır ve çıktıyı raporla. Telefon doğrulama adımlarını kullanıcıya ilet; kullanıcı doğruladığını bildirmeden modülü **Bitti** işaretleme.
- Her modül için `PROGRESS.md`'ye modül numarasını, kodun geldiği modeli, çalıştırılan testleri/gerçek sonuçlarını, Claude'un varsayımlarını ve kullanıcının telefon doğrulaması durumunu kaydet.
