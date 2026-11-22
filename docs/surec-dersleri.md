# Süreç dersleri — CLAUDE.md kurallarının gerekçeleri

`CLAUDE.md` her oturumda bağlama yüklendiği için kısa tutulur. Kuralların
neden var olduğunu anlatan, fiilen yaşanmış olaylar burada. Bir kuralı
gevşetmeyi düşünüyorsan önce buradaki olayı oku.

## Açmadan önce bak

27 Tem 2026'da issue #51 açıldı ve #48'in kopyası çıktı. #48 aynı iki sorunu
daha önce, üstelik daha iyi kabul ölçütleriyle tarif ediyordu. Kopya issue
tartışmayı ikiye böler ve emeği boşa harcar.

## Issue bitene kadar tek dal

22 Kas 2026'da #239'un beş maddesinden yalnız biri için PR açıldı. Her PR
şunları gerektiriyor: CI beklemesi, CI sonucunu okuma, Device Tests turu,
TEST_LOG girişi, paralel dallarda TEST_LOG çakışması ve issue yorumu. Beş
madde için bu döngüyü beş kez koşmak, işin kendisinden fazla token yakıyordu.

## Yeşil CI ≠ doğrulandı

3 Eyl 2026'da (issue #132) `app/proguard-rules.pro`'ya bozuk bir `-keep`
satırı eklendi. `assembleDebug` **BUILD SUCCESSFUL** verirken
`assembleRelease` `minifyReleaseWithR8` görevinde düştü. Aynı commit, iki
farklı cevap.

## `skipped` ≠ `success`

`Backend Deploy` 39 koşunun hepsinde yeşil göründü. Oysa `backend-deploy` işi
**hepsinde `skipped`** kalmıştı, çünkü koşul
`if: needs.verify.outputs.deploy_configured == 'true'` idi ve depoda hiç
Actions secret'ı yoktu. Yani backend hiç dağıtılmadı ve bunu kimse fark
etmedi (7 Eyl 2026, issue #178). Birkaç issue yorumu "hâlihazırda dağıtılan
Ktor backend" varsayımı üzerine kurulmuştu.

Workflow bunu saklamıyordu, `::warning::` ile söylüyordu. Ama uyarı
anotasyonu koşu listesinde görünmüyor. Koşu listesinde `conclusion: success`
ile `conclusion: skipped` aynı yeşil noktayı veriyor.

```bash
gh run view <run-id> --json jobs --jq '.jobs[] | "\(.name): \(.conclusion)"'
```

## Nightly Device Tests kırmızıysa fark et

Device Tests required check olmadığı için kırmızıya döndüğünde hiçbir şeyi
bloklamaz; yalnız sessizce mail atar.

- **26–27 Tem 2026:** 18 testin 3'ü günlerce düştü ve fark edilmedi. Feragat
  guardrail'i (issue #10) için yazılmış test hiç koşmamıştı.
- **7 Eyl 2026:** #171 (issue #106), hesap ekranındaki çıkış notunu "yalnız
  giriş yapılmışken" hâline getirdi. `AccountSignInFlowTest` notun koşulsuz
  görünmesini bekliyordu ve debug'da giriş kapalı olduğu için kırıldı. Nightly
  bir geceden fazla kırmızı kaldı ve ancak başka bir işi doğrularken
  tesadüfen görüldü (PR #179).

"İşe başlarken bak" demek, kimse o alana dokunmadığında hiç bakılmaması
demektir. Kırığın kaynağını bulmanın yolu şüpheli dalı `develop`'ın kendi
koşusuyla karşılaştırmaktı; AGP bump'ı bu sayede temize çıktı.

## TEST_LOG her değişiklikte

27 Tem 2026'da PR #50'de TEST_LOG güncellemesi atlandı ve ardından ayrı bir
PR (#52) gerekti.

22 Kas 2026'da TEST_LOG.md 509 KB'a (7628 satır, 159 giriş) ulaşmıştı ve her
PR'da bir ajan tarafından okunuyordu. Eski girişler `docs/test-log-arsiv/`
altına ay ay taşındı ve giriş şablonu kısaltıldı.

## Dependabot

- **27 Tem 2026:** PR #42, AGP ve Kotlin'i `minor-and-patch` grubunda, sıradan
  bir kütüphane PR'ı gibi getirdi ve toolchain disiplinini atlattı.
- **3 Eyl 2026:** AGP 9.3.2'ye çıktı ama TEST_LOG'daki sürüm tablosu 9.3.1'de
  kaldı. Kural yazılıydı ama kapıya bağlı değildi; bugün
  `ToolchainVersionConsistencyTest` bu tabloyu katalogla karşılaştırıyor.
