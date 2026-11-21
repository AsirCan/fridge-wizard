package com.fridgewizard.shared.allergen

import org.junit.Assert.assertEquals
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
        assertTrue(mergedWithNegatedModelWarning[1].startsWith("Otomatik kontrol:"))
    }

    @Test
    fun `isCoveredByWarnings olumlu uyariyi kapsar olumsuz veya filtre satirini kapsamaz`() {
        assertTrue(AllergenMatcher.isCoveredByWarnings("süt", listOf("Süt ürünü içerir")))
        assertTrue(AllergenMatcher.isCoveredByWarnings("milk", listOf("Contains dairy")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("yer fıstığı", listOf("Süt ürünü içerir")))
        assertTrue(!AllergenMatcher.isCoveredByWarnings("süt", listOf("Bu tarif süt içermez.")))
        assertTrue(
            !AllergenMatcher.isCoveredByWarnings(
                "fındık",
                listOf("Bu tarif 'fındık' alerjeni açısından filtrelendi; yine de etiketleri kontrol edin."),
            ),
        )
    }
}
