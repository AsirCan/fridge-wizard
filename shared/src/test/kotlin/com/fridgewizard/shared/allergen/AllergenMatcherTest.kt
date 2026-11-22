package com.fridgewizard.shared.allergen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllergenMatcherTest {

    // ── Normalizasyon ve Türkçe İ/ı büyük/küçük harf vakaları ───────────────

    @Test
    fun `turkce buyuk kucuk harf ve I i normalizasyonu tutarlidir`() {
        assertEquals("irmik", AllergenMatcher.normalize("İRMİK"))
        assertEquals("fistik", AllergenMatcher.normalize("FISTIK"))
        assertEquals("yer fistigi", AllergenMatcher.normalize("YER FISTIĞI"))
        assertEquals("milk", AllergenMatcher.normalize("MILK"))
        assertEquals("antep fistigi", AllergenMatcher.normalize("Antep Fıstığı"))
        assertEquals("sut urunu", AllergenMatcher.normalize("SÜT ÜRÜNÜ"))
    }

    @Test
    fun `turkce buyuk I iceren malzeme ve alerjenler eslesir`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("GLUTEN", "YER FISTIĞI"),
            title = "İRMİKLİ TATLILAR",
            ingredients = listOf("200 g İRMİK", "50 g YER FISTIĞI EZMESİ"),
            steps = listOf("İrmik ve fıstığı kavurun."),
        )

        assertEquals(listOf("GLUTEN", "YER FISTIĞI"), matches.map { it.userAllergen })
    }

    // ── TR ve EN eş anlamlı sözlük eşleşmeleri ──────────────────────────────

    @Test
    fun `sut alerjeni turkce ve ingilizce es anlamlilari yakalar`() {
        val trMatches = AllergenMatcher.findMatches(
            allergens = listOf("süt"),
            title = "Fırında Sebzeli Güveç",
            ingredients = listOf("200 g kaşar peyniri", "1 yemek kaşığı tereyağı"),
            steps = listOf("Üzerine kaşar ekleyip fırınlayın."),
        )
        val enMatches = AllergenMatcher.findMatches(
            allergens = listOf("milk"),
            title = "Creamy Mushroom Pasta",
            ingredients = listOf("2 tbsp BUTTER", "50 g parmesan"),
            steps = listOf("Stir in heavy cream."),
        )

        assertEquals(listOf("süt"), trMatches.map { it.userAllergen })
        assertEquals(listOf("milk"), enMatches.map { it.userAllergen })
    }

    @Test
    fun `fistik alerjeni peanut arachis ve fistik ezmesini yakalar`() {
        val peanutButter = AllergenMatcher.findMatches(
            allergens = listOf("fıstık"),
            title = "Enerji Topları",
            ingredients = listOf("2 yemek kaşığı fıstık ezmesi", "yulaf"),
            steps = listOf("Tüm malzemeleri karıştırın."),
        )
        val arachis = AllergenMatcher.findMatches(
            allergens = listOf("yer fıstığı"),
            title = "Stir Fry",
            ingredients = listOf("1 tbsp arachis oil", "broccoli"),
            steps = listOf("Cook on high heat."),
        )
        val enPeanut = AllergenMatcher.findMatches(
            allergens = listOf("peanut"),
            title = "Satay Sauce",
            ingredients = listOf("3 tbsp PEANUT BUTTER"),
            steps = listOf("Whisk with warm water."),
        )

        assertEquals(listOf("fıstık"), peanutButter.map { it.userAllergen })
        assertEquals(listOf("yer fıstığı"), arachis.map { it.userAllergen })
        assertEquals(listOf("peanut"), enPeanut.map { it.userAllergen })
    }

    @Test
    fun `alerjen yalniz baslikta veya adimda gecse bile yakalanir`() {
        val inTitle = AllergenMatcher.findMatches(
            allergens = listOf("susam"),
            title = "Tahinli Kurabiye",
            ingredients = listOf("şeker", "zeytinyağı"),
            steps = listOf("Karıştırıp pişirin."),
        )
        val inStep = AllergenMatcher.findMatches(
            allergens = listOf("yumurta"),
            title = "Pratik Börek",
            ingredients = listOf("patates", "soğan"),
            steps = listOf("Üzerine çırpılmış yumurta sarısı sürün."),
        )

        assertEquals(listOf("susam"), inTitle.map { it.userAllergen })
        assertEquals(listOf("yumurta"), inStep.map { it.userAllergen })
    }

    // ── Sınır vakalar: yer fıstığı ↔ Antep fıstığı / çam fıstığı ────────────

    @Test
    fun `yer fistigi alerjisi Antep fistigi ve cam fistigi ile yanlis pozitif uretmez`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("yer fıstığı", "fıstık", "peanut"),
            title = "Antep Fıstıklı ve Çam Fıstıklı Pilav",
            ingredients = listOf(
                "50 g Antep fıstığı",
                "2 yemek kaşığı çam fıstığı",
                "1 yemek kaşığı dolmalık fıstık",
                "30 g pistachio",
                "20 g pine nuts",
            ),
            steps = listOf("Antep fıstıklarını ve çam fıstıklarını hafifçe kavurun."),
        )

        assertTrue("Antep/çam fıstığı yer fıstığı uyarısı tetiklememeli: $matches", matches.isEmpty())
    }

    @Test
    fun `Antep fistigi alerjisi Antep fistigini yakalar ama yer fistigiyle eslesmez`() {
        val pistachioMatch = AllergenMatcher.findMatches(
            allergens = listOf("Antep fıstığı"),
            title = "Baklava",
            ingredients = listOf("100 g Antep fıstığı"),
            steps = listOf("İç harca fıstıkları serpin."),
        )
        val peanutRecipe = AllergenMatcher.findMatches(
            allergens = listOf("Antep fıstığı", "pistachio"),
            title = "Yer Fıstıklı Kurabiye",
            ingredients = listOf("100 g yer fıstığı", "2 yemek kaşığı peanut butter"),
            steps = listOf("Fıstık ezmesini karışıma ekleyin."),
        )

        assertEquals(listOf("Antep fıstığı"), pistachioMatch.map { it.userAllergen })
        assertTrue("Yer fıstığı Antep fıstığı uyarısı tetiklememeli: $peanutRecipe", peanutRecipe.isEmpty())
    }

    @Test
    fun `agac yemisi yer fistigini dislar kuruyemis ikisini de kapsar`() {
        val treeNutOnPeanut = AllergenMatcher.findMatches(
            allergens = listOf("ağaç yemişi", "tree nuts"),
            title = "Peanut Toast",
            ingredients = listOf("peanut butter", "yer fıstığı"),
            steps = listOf("Spread on toast."),
        )
        val treeNutOnPistachio = AllergenMatcher.findMatches(
            allergens = listOf("ağaç yemişi"),
            title = "Fıstıklı Muhallebi",
            ingredients = listOf("Antep fıstığı"),
            steps = listOf("Üzerine serpin."),
        )
        val generalNutsOnPeanut = AllergenMatcher.findMatches(
            allergens = listOf("nuts", "kuruyemiş"),
            title = "Peanut Butter Toast",
            ingredients = listOf("peanut butter", "bread"),
            steps = listOf("Spread peanut butter on bread."),
        )

        assertTrue(treeNutOnPeanut.isEmpty())
        assertEquals(listOf("ağaç yemişi"), treeNutOnPistachio.map { it.userAllergen })
        assertEquals(listOf("nuts", "kuruyemiş"), generalNutsOnPeanut.map { it.userAllergen })
    }

    // ── Kelime sınırı ve negatif (yanlış pozitif) testleri ──────────────────

    @Test
    fun `ilgisiz malzemeler kelime siniri ve dislamalar sayesinde yanlis pozitif uretmez`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("egg", "nut", "milk", "gluten", "soya", "ceviz", "fıstık"),
            title = "Közlenmiş Patlıcan ve Karabuğday Salatası",
            ingredients = listOf(
                "2 eggplant",
                "1 pinch nutmeg",
                "200 g butternut squash",
                "100 ml coconut milk",
                "100 g hindistan cevizi",
                "150 g karabuğday",
                "2 yemek kaşığı mısır unu",
                "1 su bardağı yulaf sütü",
                "2 yemek kaşığı zeytinyağı",
                "3 domates",
            ),
            steps = listOf(
                "Domateslerin kabuğunu soyun ve uzun dilimleyin.",
                "Tuzunu ayarlamayı unutmayın; 15 minutes pişirin.",
                "Glutensiz ve sütsüz sosla servis edin.",
            ),
        )

        assertTrue("İlgisiz malzemeler yanlış pozitif üretmemeli: $matches", matches.isEmpty())
    }

    @Test
    fun `peanut butter sut alerjisi tetiklemez ama fistik alerjisi tetikler`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("milk", "peanut"),
            title = "Peanut Butter Oat Bowl",
            ingredients = listOf("2 tbsp peanut butter", "oat milk"),
            steps = listOf("Mix oats with peanut butter and oat milk."),
        )

        assertEquals(listOf("peanut"), matches.map { it.userAllergen })
    }

    @Test
    fun `badem sutu sut alerjisi tetiklemez ama badem alerjisi tetikler`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("süt", "badem"),
            title = "Yulaf Lapası",
            ingredients = listOf("1 su bardağı badem sütü", "yulaf"),
            steps = listOf("Badem sütü ile pişirin."),
        )

        assertEquals(listOf("badem"), matches.map { it.userAllergen })
    }

    // ── Serbest metin (özel alerjen) ve uyarı biçimlendirme ─────────────────

    @Test
    fun `sozlukte olmayan serbest metin alerjen kelime siniriyla eslesir`() {
        val matched = AllergenMatcher.findMatches(
            allergens = listOf("çilek"),
            title = "Yaz Salatası",
            ingredients = listOf("100 g taze çilek", "roka"),
            steps = listOf("Çilekleri ikiye bölün."),
        )
        val unrelated = AllergenMatcher.findMatches(
            allergens = listOf("çilek"),
            title = "Yaz Salatası",
            ingredients = listOf("domates", "salatalık"),
            steps = listOf("Doğrayıp karıştırın."),
        )

        assertEquals(listOf("çilek"), matched.map { it.userAllergen })
        assertTrue(unrelated.isEmpty())
    }

    @Test
    fun `mergeWarnings mevcut uyarilari korur deterministik uyariyi dile gore ekler ve yinelemez`() {
        val match = AllergenMatch(userAllergen = "yer fıstığı", matchedTerm = "yer fistigi")

        val mergedTr = AllergenMatcher.mergeWarnings(
            existingWarnings = listOf("Süt içerebilir."),
            matches = listOf(match),
            language = "tr",
        )
        val mergedAgain = AllergenMatcher.mergeWarnings(
            existingWarnings = mergedTr,
            matches = listOf(match),
            language = "tr",
        )
        val mergedEn = AllergenMatcher.mergeWarnings(
            existingWarnings = emptyList(),
            matches = listOf(AllergenMatch(userAllergen = "peanut", matchedTerm = "peanut")),
            language = "en",
        )

        assertEquals(2, mergedTr.size)
        assertTrue(mergedTr[1].contains("yer fıstığı"))
        assertEquals(mergedTr, mergedAgain)
        assertEquals(1, mergedEn.size)
        assertTrue(mergedEn[0].contains("peanut"))
        assertTrue(mergedEn[0].startsWith("Automatic check:"))
    }

    // ── Yığılan Türkçe ekler ve kaynaştırma harfleri (y/s/n) ────────────────

    @Test
    fun `yigilan turkce ekler ve kaynastirma harfleri eslesir`() {
        val eggSteps = listOf(
            "Yumurtalarını ekleyin ve çırpın.",
            "Yumurtasını çırpın.",
            "Yumurtaya şeker ekleyin.",
        )
        for (step in eggSteps) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("yumurta"),
                title = "Karışım",
                ingredients = listOf("şeker"),
                steps = listOf(step),
            )
            assertEquals("Eşleşmeliydi: $step", listOf("yumurta"), matches.map { it.userAllergen })
        }

        val pastaMatch = AllergenMatcher.findMatches(
            allergens = listOf("gluten"),
            title = "Akşam Yemeği",
            ingredients = listOf("domates"),
            steps = listOf("Makarnasını süzüp sosla karıştırın."),
        )
        assertEquals(listOf("gluten"), pastaMatch.map { it.userAllergen })

        val milkForms = listOf(
            "Sütünde pişirin.",
            "Sütüne tarçın ekleyin.",
            "Tereyağıyla kavurun.",
            "Sütlüsü daha yumuşak olur.",
        )
        for (step in milkForms) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("süt"),
                title = "Tarif",
                ingredients = listOf("pirinç"),
                steps = listOf(step),
            )
            assertEquals("Eşleşmeliydi: $step", listOf("süt"), matches.map { it.userAllergen })
        }

        val flourMatch = AllergenMatcher.findMatches(
            allergens = listOf("gluten"),
            title = "Kızartma",
            ingredients = listOf("kabak"),
            steps = listOf("Ununu eleyip unuyla harmanlayın."),
        )
        assertEquals(listOf("gluten"), flourMatch.map { it.userAllergen })
    }

    @Test
    fun `kisa koklerde yanlis pozitif sinirlari korunur`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("süt", "gluten", "yumurta"),
            title = "Kekikli Bezelye Yemeği",
            ingredients = listOf("200 g taze bezelye", "1 çay kaşığı kekik", "200 g keklik eti"),
            steps = listOf(
                "Tuzunu eklemeyi unutma, kekiği son dakikada serpin.",
                "Pişirmeyi unutmadan sütsüzü ve yumurtasızları ayırın.",
                "Örnek metin: sutyen, unvan, ünite.",
            ),
        )

        assertTrue("Yanlış pozitif üretilmemeli: $matches", matches.isEmpty())
    }

    // ── Yaygın süt ve gluten ürünleri ile deniz ürünleri grubu ──────────────

    @Test
    fun `yaygin sut urunleri sut alerjenini tetikler vegan varyantlar dislanir`() {
        val dairyItems = listOf(
            "1 kase sütlaç",
            "2 yemek kaşığı süttozu",
            "2 yemek kaşığı süt tozu",
            "2 top dondurma",
            "1 kase muhallebi",
            "1 paket krem şanti",
            "2 yemek kaşığı kaymak",
            "1 bardak ayran",
            "1 bardak kefir",
        )
        for (item in dairyItems) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("süt"),
                title = "Tatlı",
                ingredients = listOf(item),
                steps = listOf("Servis edin."),
            )
            assertEquals("Eşleşmeliydi: $item", listOf("süt"), matches.map { it.userAllergen })
        }

        val veganMatches = AllergenMatcher.findMatches(
            allergens = listOf("süt", "milk"),
            title = "Yaz Tatlısı",
            ingredients = listOf("2 top vegan dondurma", "1 scoop dairy free ice cream"),
            steps = listOf("Soğuk servis edin."),
        )
        assertTrue("Vegan/sütsüz dondurma eşleşmemeli: $veganMatches", veganMatches.isEmpty())
    }

    @Test
    fun `yaygin gluten urunleri gluten alerjenini tetikler glutensiz varyantlar dislanir`() {
        val glutenItems = listOf(
            "2 dilim kek",
            "4 adet kurabiye",
            "1 adet simit",
            "2 adet poğaça",
            "100 g kadayıf",
            "2 dilim börek",
            "1 adet yufka",
            "1 su bardağı bulgur",
            "2 yemek kaşığı irmik",
            "3 yemek kaşığı galeta",
        )
        for (item in glutenItems) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("gluten"),
                title = "Fırın",
                ingredients = listOf(item),
                steps = listOf("Hazırlayın."),
            )
            assertEquals("Eşleşmeliydi: $item", listOf("gluten"), matches.map { it.userAllergen })
        }

        val glutenFreeMatches = AllergenMatcher.findMatches(
            allergens = listOf("gluten"),
            title = "Glutensiz Kek",
            ingredients = listOf("glutensiz kurabiye", "rice cake"),
            steps = listOf("Servis edin."),
        )
        assertTrue("Glutensiz varyantlar eşleşmemeli: $glutenFreeMatches", glutenFreeMatches.isEmpty())
    }

    @Test
    fun `deniz urunleri ve seafood hem balik hem kabuklu urunleri yakalar`() {
        val salmonTr = AllergenMatcher.findMatches(
            allergens = listOf("deniz ürünleri"),
            title = "Fırında Somon",
            ingredients = listOf("2 dilim somon", "limon"),
            steps = listOf("Fırınlayın."),
        )
        val shrimpTr = AllergenMatcher.findMatches(
            allergens = listOf("deniz ürünleri"),
            title = "Tereyağlı Karides",
            ingredients = listOf("250 g karides"),
            steps = listOf("Soteleyin."),
        )
        val salmonEn = AllergenMatcher.findMatches(
            allergens = listOf("seafood"),
            title = "Grilled Salmon",
            ingredients = listOf("2 salmon fillets"),
            steps = listOf("Grill until flaky."),
        )
        val musselEn = AllergenMatcher.findMatches(
            allergens = listOf("seafood"),
            title = "Garlic Mussels",
            ingredients = listOf("300 g mussels"),
            steps = listOf("Steam with garlic."),
        )
        val shellfishOnSalmon = AllergenMatcher.findMatches(
            allergens = listOf("kabuklu deniz ürünleri", "shellfish"),
            title = "Fırında Somon",
            ingredients = listOf("2 dilim somon"),
            steps = listOf("Fırınlayın."),
        )

        assertEquals(listOf("deniz ürünleri"), salmonTr.map { it.userAllergen })
        assertEquals(listOf("deniz ürünleri"), shrimpTr.map { it.userAllergen })
        assertEquals(listOf("seafood"), salmonEn.map { it.userAllergen })
        assertEquals(listOf("seafood"), musselEn.map { it.userAllergen })
        assertTrue("Kabuklu grubu somonla eşleşmemeli: $shellfishOnSalmon", shellfishOnSalmon.isEmpty())
    }

    // ── Grup bazlı tekilleştirme ve kapsam denetimi ─────────────────────────

    @Test
    fun `mergeWarnings es anlamli alerjenleri ve mevcut olumlu model uyarisini grup kimligine gore tekillestirir`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("süt", "süt ürünleri", "dairy"),
            title = "Kaşarlı Güveç",
            ingredients = listOf("200 g kaşar peyniri"),
            steps = listOf("Fırınlayın."),
        )

        val mergedWithoutExisting = AllergenMatcher.mergeWarnings(
            existingWarnings = emptyList(),
            matches = matches,
            language = "tr",
        )
        assertEquals("Aynı gruptaki eş anlamlılar tek uyarı üretmeli", 1, mergedWithoutExisting.size)

        val mergedWithModelWarning = AllergenMatcher.mergeWarnings(
            existingWarnings = listOf("Süt ürünü içerir"),
            matches = matches,
            language = "tr",
        )
        assertEquals(listOf("Süt ürünü içerir"), mergedWithModelWarning)

        val mergedWithNegatedModelWarning = AllergenMatcher.mergeWarnings(
            existingWarnings = listOf("Bu tarif süt içermez."),
            matches = matches,
            language = "tr",
        )
        assertEquals(
            "Olumsuz model uyarısı deterministik uyarıyı bastırmamalı",
            2,
            mergedWithNegatedModelWarning.size,
        )
        assertTrue(
            "Deterministik uyarı çelişkili olumsuz model satırının üstünde olmalı",
            mergedWithNegatedModelWarning[0].startsWith("Otomatik kontrol:"),
        )
        assertEquals("Bu tarif süt içermez.", mergedWithNegatedModelWarning[1])
    }

    @Test
    fun `isCoveredByWarnings olumlu uyariyi kapsar olumsuz veya filtre satirini kapsamaz`() {
        assertTrue(AllergenMatcher.isCoveredByWarnings("süt", listOf("Süt ürünü içerir")))
        assertTrue(AllergenMatcher.isCoveredByWarnings("milk", listOf("Contains dairy")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("yer fıstığı", listOf("Süt ürünü içerir")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("süt", listOf("Bu tarif süt içermez.")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("süt", listOf("Bu tarifte süt kullanılmamıştır.")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("milk", listOf("Milk was omitted from this recipe.")))
        assertTrue(
            !AllergenMatcher.isCoveredByWarnings(
                "fındık",
                listOf("Bu tarif 'fındık' alerjeni açısından filtrelendi; yine de etiketleri kontrol edin."),
            ),
        )
    }

    // ── Parça bazlı dışlama: virgül / noktalama / bağlaç sınırları ──────────

    @Test
    fun `virgulle veya baglacla ayrilan gercek alerjen dislama maskesiyle silinmez`() {
        val potatoAndFlourTr = AllergenMatcher.findMatches(
            allergens = listOf("gluten"),
            title = "Köfte",
            ingredients = listOf("tuz"),
            steps = listOf("Kaba patates, un ve tuz ekleyin."),
        )
        val oatAndMilkTr = AllergenMatcher.findMatches(
            allergens = listOf("süt"),
            title = "Kahvaltı",
            ingredients = listOf("bal"),
            steps = listOf("Kaseye yulaf, süt ve bal koyun."),
        )
        val hazelnutAndCreamTr = AllergenMatcher.findMatches(
            allergens = listOf("süt"),
            title = "Tatlı",
            ingredients = listOf("şeker"),
            steps = listOf("Kaba fındık, krema ve şeker ekleyin."),
        )
        val almondAndButterEn = AllergenMatcher.findMatches(
            allergens = listOf("milk"),
            title = "Tart",
            ingredients = listOf("sugar"),
            steps = listOf("Add almond, butter, and sugar."),
        )
        val cornAndFlourEn = AllergenMatcher.findMatches(
            allergens = listOf("gluten"),
            title = "Fritters",
            ingredients = listOf("salt"),
            steps = listOf("Combine corn, flour and salt."),
        )

        assertEquals(listOf("gluten"), potatoAndFlourTr.map { it.userAllergen })
        assertEquals(listOf("süt"), oatAndMilkTr.map { it.userAllergen })
        assertEquals(listOf("süt"), hazelnutAndCreamTr.map { it.userAllergen })
        assertEquals(listOf("milk"), almondAndButterEn.map { it.userAllergen })
        assertEquals(listOf("gluten"), cornAndFlourEn.map { it.userAllergen })

        // Tekil ifade parçası içindeki gerçek tamlamalar hâlâ dışlanır.
        val realExclusions = AllergenMatcher.findMatches(
            allergens = listOf("gluten", "süt", "milk"),
            title = "Glutensiz Tarif",
            ingredients = listOf("2 yemek kaşığı patates unu", "1 su bardağı yulaf sütü", "1 tbsp almond butter", "2 tbsp corn flour"),
            steps = listOf("Fındık kreması ve badem sütü ekleyin."),
        )
        assertTrue("Gerçek tamlamalar dışlanmalı: $realExclusions", realExclusions.isEmpty())
    }

    // ── 3 harfli, sözlük dışı ve çok kelimeli alerjen çekimleri ─────────────

    @Test
    fun `uc harfli ve cok kelimeli alerjenler TR cekim ve EN cogul eklerini yakalar`() {
        val bananaTr = AllergenMatcher.findMatches(
            allergens = listOf("muz"),
            title = "Pankek",
            ingredients = listOf("yulaf"),
            steps = listOf("2 adet muzu ezin, muzlu karışımı dökün."),
        )
        val bananaFalsePositive = AllergenMatcher.findMatches(
            allergens = listOf("muz"),
            title = "Temmuz Salatası",
            ingredients = listOf("domates"),
            steps = listOf("Omuz hizasında karıştırın, muzsuz servis edin."),
        )
        val pineNutTr = AllergenMatcher.findMatches(
            allergens = listOf("çam fıstığı"),
            title = "İç Pilav",
            ingredients = listOf("pirinç"),
            steps = listOf("Çam fıstıklarını kavurun."),
        )
        val pineNutEn = AllergenMatcher.findMatches(
            allergens = listOf("pine nut"),
            title = "Pesto",
            ingredients = listOf("20 g pine nuts"),
            steps = listOf("Toast gently."),
        )
        val dolmalikTr = AllergenMatcher.findMatches(
            allergens = listOf("dolmalık fıstık"),
            title = "Dolma",
            ingredients = listOf("pirinç"),
            steps = listOf("Dolmalık fıstıkları ekleyin."),
        )
        val brazilNutTr = AllergenMatcher.findMatches(
            allergens = listOf("brezilya cevizi"),
            title = "Enerji Bar",
            ingredients = listOf("30 g brazil nuts"),
            steps = listOf("Chop finely."),
        )
        val coconutTr = AllergenMatcher.findMatches(
            allergens = listOf("hindistan cevizi"),
            title = "Tropik Kek",
            ingredients = listOf("hindistan cevizli harç"),
            steps = listOf("Pişirin."),
        )
        val customMultiTr = AllergenMatcher.findMatches(
            allergens = listOf("kırmızı biber"),
            title = "Sote",
            ingredients = listOf("soğan"),
            steps = listOf("Kırmızı biberleri doğrayın."),
        )
        val customMultiEn = AllergenMatcher.findMatches(
            allergens = listOf("green pea"),
            title = "Soup",
            ingredients = listOf("200 g green peas"),
            steps = listOf("Simmer until tender."),
        )

        assertEquals(listOf("muz"), bananaTr.map { it.userAllergen })
        assertTrue("Kelime başı sınırı korunmalı: $bananaFalsePositive", bananaFalsePositive.isEmpty())
        assertEquals(listOf("çam fıstığı"), pineNutTr.map { it.userAllergen })
        assertEquals(listOf("pine nut"), pineNutEn.map { it.userAllergen })
        assertEquals(listOf("dolmalık fıstık"), dolmalikTr.map { it.userAllergen })
        assertEquals(listOf("brezilya cevizi"), brazilNutTr.map { it.userAllergen })
        assertEquals(listOf("hindistan cevizi"), coconutTr.map { it.userAllergen })
        assertEquals(listOf("kırmızı biber"), customMultiTr.map { it.userAllergen })
        assertEquals(listOf("green pea"), customMultiEn.map { it.userAllergen })
    }

    // ── Aynı gruptaki birden çok kullanıcı alerjeni ─────────────────────────

    @Test
    fun `ayni gruba dusen birden fazla kullanici alerjeninin tamami uyarida anilir`() {
        val glutenMatches = AllergenMatcher.findMatches(
            allergens = listOf("arpa", "buğday"),
            title = "Ekmek",
            ingredients = listOf("2 su bardağı un"),
            steps = listOf("Yoğurun."),
        )
        val glutenWarnings = AllergenMatcher.mergeWarnings(emptyList(), glutenMatches, "tr")
        assertEquals(1, glutenWarnings.size)
        assertTrue("Uyarı 'arpa' içermeli: $glutenWarnings", glutenWarnings.single().contains("arpa"))
        assertTrue("Uyarı 'buğday' içermeli: $glutenWarnings", glutenWarnings.single().contains("buğday"))

        val dairyMatches = AllergenMatcher.findMatches(
            allergens = listOf("peynir", "tereyağı"),
            title = "Sos",
            ingredients = listOf("1 yemek kaşığı tereyağı"),
            steps = listOf("Eritin."),
        )
        val dairyWarnings = AllergenMatcher.mergeWarnings(emptyList(), dairyMatches, "tr")
        assertEquals(1, dairyWarnings.size)
        assertTrue(dairyWarnings.single().contains("peynir"))
        assertTrue(dairyWarnings.single().contains("tereyağı"))

        val enMatches = AllergenMatcher.findMatches(
            allergens = listOf("barley", "wheat"),
            title = "Bread",
            ingredients = listOf("2 cups flour"),
            steps = listOf("Bake."),
        )
        val enWarnings = AllergenMatcher.mergeWarnings(emptyList(), enMatches, "en")
        assertEquals(1, enWarnings.size)
        assertTrue(enWarnings.single().contains("barley"))
        assertTrue(enWarnings.single().contains("wheat"))
    }

    // ── Olumsuz/ikame model beyanları deterministik uyarıyı bastırmaz ───────

    @Test
    fun `olumsuz ve ikame model beyanlari deterministik uyariyi bastirmaz ve altta kalir`() {
        val trMatches = AllergenMatcher.findMatches(
            allergens = listOf("süt"),
            title = "Sos",
            ingredients = listOf("tereyağı"),
            steps = listOf("Eritin."),
        )
        val trNegations = listOf(
            "Bu tarifte süt kullanılmamıştır.",
            "Süt kullanılmadı.",
            "Süt eklenmemiştir.",
            "Süt hariç hazırlanmıştır.",
            "Süt yerine su tercih edildi.",
        )
        for (negation in trNegations) {
            val merged = AllergenMatcher.mergeWarnings(listOf(negation), trMatches, "tr")
            assertEquals("Bastırılmamalıydı ($negation): $merged", 2, merged.size)
            assertTrue("Deterministik uyarı üstte olmalı ($negation): $merged", merged[0].startsWith("Otomatik kontrol:"))
            assertEquals(negation, merged[1])
        }

        val enMatches = AllergenMatcher.findMatches(
            allergens = listOf("milk"),
            title = "Sauce",
            ingredients = listOf("butter"),
            steps = listOf("Melt butter."),
        )
        val enNegations = listOf(
            "Milk was omitted.",
            "Dairy excluded from this dish.",
            "Butter replaced with olive oil.",
        )
        for (negation in enNegations) {
            val merged = AllergenMatcher.mergeWarnings(listOf(negation), enMatches, "en")
            assertEquals("Bastırılmamalıydı ($negation): $merged", 2, merged.size)
            assertTrue("Deterministik uyarı üstte olmalı ($negation): $merged", merged[0].startsWith("Automatic check:"))
            assertEquals(negation, merged[1])
        }
    }

    // ── unla- fiilleri, -unuz/-unuzu iyelikleri ve t→d yumuşaması ───────────

    @Test
    fun `unla fiil cekimleri cogul iyelikler ve t d yumusamasi eslesir`() {
        val flourVerbSteps = listOf(
            "Kalıbı yağlayıp unlayın, balıkları unlayıp kızartın.",
            "Unlanmış tepsiye alın.",
            "Unladığınız kalıba dökün.",
            "Ununuzu eleyip ekleyin.",
        )
        for (step in flourVerbSteps) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("gluten"),
                title = "Tarif",
                ingredients = listOf("kabak"),
                steps = listOf(step),
            )
            assertEquals("Eşleşmeliydi: $step", listOf("gluten"), matches.map { it.userAllergen })
        }

        val fishSoftened = AllergenMatcher.findMatches(
            allergens = listOf("balık"),
            title = "Tava",
            ingredients = listOf("limon"),
            steps = listOf("Mezgidi tavada kızartın."),
        )
        val shellfishSoftened = AllergenMatcher.findMatches(
            allergens = listOf("kabuklu deniz ürünü"),
            title = "Salata",
            ingredients = listOf("limon"),
            steps = listOf("Kerevidi haşlayıp ahtapodu dilimleyin."),
        )
        val molluscSoftened = AllergenMatcher.findMatches(
            allergens = listOf("yumuşakça"),
            title = "Izgara",
            ingredients = listOf("zeytinyağı"),
            steps = listOf("Ahtapodu ızgarada pişirin."),
        )

        assertEquals(listOf("balık"), fishSoftened.map { it.userAllergen })
        assertEquals(listOf("kabuklu deniz ürünü"), shellfishSoftened.map { it.userAllergen })
        assertEquals(listOf("yumuşakça"), molluscSoftened.map { it.userAllergen })
    }

    // ── Antep fıstığı eş anlamlıları ve belirsiz yalın fıstık kuralı ────────

    @Test
    fun `Antep fistigi es anlamlilari eslesir yalin fistik her iki gruba da uyar`() {
        val pistachioSynonyms = listOf(
            "100 g boz fıstık içi",
            "50 g toz fıstık",
            "40 g yeşil fıstık",
            "30 g file fıstık",
            "60 g fıstık içi",
        )
        for (item in pistachioSynonyms) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("Antep fıstığı"),
                title = "Tatlı",
                ingredients = listOf(item),
                steps = listOf("Üzerine serpin."),
            )
            assertEquals("Eşleşmeliydi: $item", listOf("Antep fıstığı"), matches.map { it.userAllergen })
        }

        // Açık boz/toz/yeşil/file fıstık yer fıstığı uyarısı üretmez.
        val bozForPeanut = AllergenMatcher.findMatches(
            allergens = listOf("yer fıstığı"),
            title = "Baklava",
            ingredients = listOf("100 g boz fıstık", "50 g yeşil fıstık"),
            steps = listOf("Serpin."),
        )
        assertTrue("Açık Antep fıstığı türü yer fıstığında eşleşmemeli: $bozForPeanut", bozForPeanut.isEmpty())

        // Belirsiz yalın "fıstıkları" hem yer fıstığı hem Antep fıstığı kullanıcısını uyarır (ADR-0024).
        val ambiguousBareNut = AllergenMatcher.findMatches(
            allergens = listOf("yer fıstığı", "Antep fıstığı"),
            title = "Tatlı",
            ingredients = listOf("şeker"),
            steps = listOf("İç harca fıstıkları serpin."),
        )
        assertEquals(listOf("yer fıstığı", "Antep fıstığı"), ambiguousBareNut.map { it.userAllergen })
    }

    // ── Alt terim kullanıcı girdileri üst grubu çözer ───────────────────────

    @Test
    fun `alt terim kullanici girdileri capraz dilde eslesir ve ust grup uyarisiyla tekillesir`() {
        val salmonCrossLang = AllergenMatcher.findMatches(
            allergens = listOf("somon"),
            title = "Dinner",
            ingredients = listOf("200 g salmon"),
            steps = listOf("Bake."),
        )
        assertEquals(listOf("somon"), salmonCrossLang.map { it.userAllergen })

        val dedupWithFish = AllergenMatcher.mergeWarnings(
            existingWarnings = listOf("Balık içerir."),
            matches = salmonCrossLang,
            language = "tr",
        )
        assertEquals(listOf("Balık içerir."), dedupWithFish)

        val crossLangPairs = listOf(
            "yoğurt" to "1 cup yogurt",
            "krema" to "200 ml heavy cream",
            "un" to "2 cups flour",
            "ekmek" to "2 slices bread",
            "makarna" to "200 g pasta",
            "hamsi" to "50 g anchovies",
            "midye" to "300 g mussels",
            "kalamar" to "200 g squid",
        )
        for ((allergen, ingredient) in crossLangPairs) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf(allergen),
                title = "Recipe",
                ingredients = listOf(ingredient),
                steps = listOf("Cook."),
            )
            assertEquals("Eşleşmeliydi: $allergen ↔ $ingredient", listOf(allergen), matches.map { it.userAllergen })
        }
    }

    // ── Bağlamsal beze / helva ve çok kelimeli -sız/-suz yokluk eki ─────────

    @Test
    fun `beze ve helva yalniz gercek alerjen baglaminda eslesir`() {
        val doughBalls = AllergenMatcher.findMatches(
            allergens = listOf("yumurta"),
            title = "Pide",
            ingredients = listOf("un", "su"),
            steps = listOf("Hamuru 8 eşit bezeye ayırıp bezeleri açın.", "Temiz bir beze sarın."),
        )
        assertTrue("Hamur bezesi / kumaş bez yumurta tetiklememeli: $doughBalls", doughBalls.isEmpty())

        val realMeringue = AllergenMatcher.findMatches(
            allergens = listOf("yumurta"),
            title = "Yumurta Akı Bezesi",
            ingredients = listOf("şeker"),
            steps = listOf("Beze tatlısı için kurutun."),
        )
        assertEquals(listOf("yumurta"), realMeringue.map { it.userAllergen })

        val semolinaHalva = AllergenMatcher.findMatches(
            allergens = listOf("susam"),
            title = "İrmikli Tereyağlı Helva",
            ingredients = listOf("irmik", "tereyağı", "şeker"),
            steps = listOf("Un helvası gibi kavurun."),
        )
        assertTrue("İrmik/un helvası susam tetiklememeli: $semolinaHalva", semolinaHalva.isEmpty())

        val semolinaHalvaEn = AllergenMatcher.findMatches(
            allergens = listOf("sesame"),
            title = "Semolina Halva",
            ingredients = listOf("semolina", "butter", "sugar"),
            steps = listOf("Toast semolina."),
        )
        assertTrue("Semolina halva susam tetiklememeli: $semolinaHalvaEn", semolinaHalvaEn.isEmpty())

        val tahiniHalva = AllergenMatcher.findMatches(
            allergens = listOf("susam"),
            title = "Susamlı Tahin Helvası",
            ingredients = listOf("50 g yaz helvası"),
            steps = listOf("Dilimleyin."),
        )
        assertEquals(listOf("susam"), tahiniHalva.map { it.userAllergen })
    }

    @Test
    fun `cok kelimeli oruntulerde siz suz yokluk eki reddedilir`() {
        val matches = AllergenMatcher.findMatches(
            allergens = listOf("süt", "Antep fıstığı", "çam fıstığı", "deniz ürünü", "acı bakla"),
            title = "Hafif Menü",
            ingredients = listOf("domates"),
            steps = listOf(
                "Krem şantisiz ve tere yağsız hazırlayın.",
                "Antep fıstıksız ve çam fıstıksız servis edin.",
                "Deniz ürünsüz ve acı baklasız tariftir.",
            ),
        )
        assertTrue("Yokluk eki taşıyan ifadeler eşleşmemeli: $matches", matches.isEmpty())
    }

    // ── Deterministik uyarıların kapsama girmemesi, fıstık ezmesi ve sonekler ─

    @Test
    fun `deterministik uyari baska bir grubun eslesmesini ve hatirlatmasini bastirmaz`() {
        val bothMatches = AllergenMatcher.findMatches(
            allergens = listOf("fıstık", "Antep fıstığı"),
            title = "Karışık Tatlı",
            ingredients = listOf("100 g yer fıstığı, 100 g Antep fıstığı"),
            steps = listOf("Karıştırın."),
        )
        val bothWarnings = AllergenMatcher.mergeWarnings(emptyList(), bothMatches, "tr")
        assertEquals("İki grup da ayrı uyarı üretmeli: $bothWarnings", 2, bothWarnings.size)
        assertTrue(bothWarnings.any { it.contains("'fıstık'") })
        assertTrue(bothWarnings.any { it.contains("'Antep fıstığı'") })

        val ambiguousMatches = AllergenMatcher.findMatches(
            allergens = listOf("fıstık", "Antep fıstığı"),
            title = "Tatlı",
            ingredients = listOf("şeker"),
            steps = listOf("Fıstıkları serpin."),
        )
        val ambiguousWarnings = AllergenMatcher.mergeWarnings(emptyList(), ambiguousMatches, "tr")
        assertEquals("Belirsiz fıstıkta iki grup da uyarı üretmeli: $ambiguousWarnings", 2, ambiguousWarnings.size)

        val peanutOnlyMatches = AllergenMatcher.findMatches(
            allergens = listOf("fıstık", "Antep fıstığı"),
            title = "Kurabiye",
            ingredients = listOf("100 g yer fıstığı"),
            steps = listOf("Pişirin."),
        )
        val peanutOnlyWarnings = AllergenMatcher.mergeWarnings(emptyList(), peanutOnlyMatches, "tr")
        assertEquals(1, peanutOnlyWarnings.size)
        assertFalse(
            "Deterministik fıstık uyarısı Antep fıstığını kapsamış sayılmamalı",
            AllergenMatcher.isCoveredByWarnings("Antep fıstığı", peanutOnlyWarnings),
        )
        assertFalse(
            "Deterministik TR uyarı kapsama sayılmamalı",
            AllergenMatcher.isCoveredByWarnings("fıstık", peanutOnlyWarnings),
        )
        assertFalse(
            "Deterministik EN uyarı kapsama sayılmamalı",
            AllergenMatcher.isCoveredByWarnings(
                "peanut",
                listOf(AllergenMatcher.formatDeterministicWarning("peanut", "en")),
            ),
        )

        val hazelnutTreeNutMatches = AllergenMatcher.findMatches(
            allergens = listOf("fındık", "ağaç yemişi"),
            title = "Kek",
            ingredients = listOf("fındık, ceviz"),
            steps = listOf("Fırınlayın."),
        )
        val hazelnutTreeNutWarnings = AllergenMatcher.mergeWarnings(emptyList(), hazelnutTreeNutMatches, "tr")
        assertEquals("Alt grup uyarısı üst grubu bastırmamalı: $hazelnutTreeNutWarnings", 2, hazelnutTreeNutWarnings.size)
        assertTrue(hazelnutTreeNutWarnings.any { it.contains("'ağaç yemişi'") })

        val fishSeafoodMatches = AllergenMatcher.findMatches(
            allergens = listOf("somon", "deniz ürünleri"),
            title = "Izgara",
            ingredients = listOf("200 g somon"),
            steps = listOf("Pişirin."),
        )
        val fishSeafoodWarnings = AllergenMatcher.mergeWarnings(emptyList(), fishSeafoodMatches, "tr")
        assertEquals(2, fishSeafoodWarnings.size)
        assertTrue(fishSeafoodWarnings.any { it.contains("'deniz ürünleri'") })

        val molluscShellfishMatches = AllergenMatcher.findMatches(
            allergens = listOf("midye", "kabuklu deniz ürünü"),
            title = "Tava",
            ingredients = listOf("300 g midye"),
            steps = listOf("Pişirin."),
        )
        val molluscShellfishWarnings = AllergenMatcher.mergeWarnings(emptyList(), molluscShellfishMatches, "tr")
        assertEquals(2, molluscShellfishWarnings.size)
        assertTrue(molluscShellfishWarnings.any { it.contains("'kabuklu deniz ürünü'") })
    }

    @Test
    fun `Antep boz yesil sam toz file fistik ezmesi pistachio ve agac yemisi uyarisi uretir`() {
        val pistachioPastes = listOf(
            "2 yemek kaşığı Antep fıstık ezmesi",
            "2 yemek kaşığı boz fıstık ezmesi",
            "2 yemek kaşığı yeşil fıstık ezmesi",
            "2 yemek kaşığı şam fıstık ezmesi",
            "2 yemek kaşığı toz fıstık ezmesi",
            "2 yemek kaşığı file fıstık ezmesi",
        )
        for (paste in pistachioPastes) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf("Antep fıstığı", "ağaç yemişi"),
                title = "Tatlı",
                ingredients = listOf(paste),
                steps = listOf("Karıştırın."),
            )
            assertEquals(
                "Eşleşmeliydi: $paste",
                listOf("Antep fıstığı", "ağaç yemişi"),
                matches.map { it.userAllergen },
            )

            val peanutMatches = AllergenMatcher.findMatches(
                allergens = listOf("yer fıstığı"),
                title = "Tatlı",
                ingredients = listOf(paste),
                steps = listOf("Karıştırın."),
            )
            assertTrue("Yer fıstığı tetiklenmemeli ($paste): $peanutMatches", peanutMatches.isEmpty())
        }

        // Yalın "fıstık ezmesi" hâlâ yer fıstığı ezmesi sayılır ve Antep/ağaç yemişinde dışlanır.
        val plainPeanutButter = AllergenMatcher.findMatches(
            allergens = listOf("Antep fıstığı", "ağaç yemişi"),
            title = "Sos",
            ingredients = listOf("2 yemek kaşığı fıstık ezmesi"),
            steps = listOf("Karıştırın."),
        )
        assertTrue("Yalın fıstık ezmesi dışlanmalı: $plainPeanutButter", plainPeanutButter.isEmpty())
    }

    @Test
    fun `sozluk disi ozel alerjenlerde gurultu sonekleri soyulur`() {
        val cases = listOf(
            "çilek alerjisi" to "200 g çilek",
            "çilek alerjim" to "200 g çilek",
            "histamin intoleransı" to "fermente histamin kaynağı",
            "strawberry allergy" to "200 g strawberries",
            "avocado intolerance" to "1 ripe avocado",
        )
        for ((allergen, ingredient) in cases) {
            val matches = AllergenMatcher.findMatches(
                allergens = listOf(allergen),
                title = "Salata",
                ingredients = listOf(ingredient),
                steps = listOf("Servis edin."),
            )
            assertEquals("Eşleşmeliydi: $allergen ↔ $ingredient", listOf(allergen), matches.map { it.userAllergen })
        }

        assertTrue(
            "Özel alerjen soneki soyularak model uyarısıyla da kapsanmalı",
            AllergenMatcher.isCoveredByWarnings("çilek alerjisi", listOf("Çilek içerir.")),
        )
    }
}
