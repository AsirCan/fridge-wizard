package com.fridgewizard.backend.recognition

/**
 * Kanonik malzeme kataloğu (issue #3, ROADMAP §9.3.4).
 *
 * Model "domatesler", "kırmızı domates", "tomatoes" ve "Tomato" dediğinde
 * dördü de aynı malzemedir. Kanonik kimlik olmadan kiler birleştirme, alışveriş
 * listesi ve tarif eşleştirmesi aynı şeyi dört ayrı satır olarak görür.
 *
 * **Neden `:shared`'de değil:** ADR-0006 Karar 3, `:shared`'i "istemci ile
 * sunucunun **aynı cevabı vermek zorunda** olduğu" mantıkla sınırlıyor.
 * Kanonik kimliği bugün yalnız sunucu üretiyor; istemci onu olduğu gibi
 * saklıyor. İstemci de bir gün kendi normalizasyonunu yapacaksa (ör. çevrimdışı
 * kiler eşleştirmesi) tablo o zaman `:shared`'e taşınır — bugün taşımak,
 * ikizlenmemiş bir şeyi ikizlenebilir hale getirmek olurdu.
 *
 * **Kapsam bilinçli olarak dar:** Türk mutfağında sık kullanılan ve bir
 * buzdolabı fotoğrafında görülmesi olası malzemeler. Eksiksiz bir gıda
 * veritabanı hedeflenmiyor — katalogda olmayan bir ad
 * [IngredientNormalizer] tarafından reddedilmez, "bilinmeyen" kanonik kimlikle
 * geçer ve kullanıcı doğrulamasına düşer.
 */
object IngredientCatalog {

    /**
     * Kanonik malzeme.
     *
     * @param id `ing-` önekli kararlı kimlik. **Değiştirilemez**: kullanıcının
     *   cihazındaki kiler ve kayıtlı tarifler bu kimliğe bağlı.
     * @param aliases Ham adın eşleşeceği biçimler. Tekil/çoğul ve aksansız
     *   varyantlar [IngredientNormalizer] tarafından üretilir; buraya yalnız
     *   **türetilemeyen** eş anlamlılar yazılır ("patlıcan" ↔ "aubergine").
     */
    data class Entry(
        val id: String,
        val turkish: String,
        val english: String,
        val category: Category,
        val aliases: List<String> = emptyList(),
    )

    /**
     * Kategoriler istemcinin gruplama ve ikonlama yüzeyidir; serbest metin
     * değil kapalı bir kümedir ki istemci bilinmeyen bir değerle karşılaşmasın.
     */
    enum class Category(val wireValue: String) {
        VEGETABLE("vegetable"),
        FRUIT("fruit"),
        DAIRY_EGGS("dairy-eggs"),
        MEAT_FISH("meat-fish"),
        GRAIN("grain"),
        LEGUME("legume"),
        HERB("herb"),
        SPICE("spice"),
        CONDIMENT("condiment"),
        BEVERAGE("beverage"),
        OTHER("other"),
        ;

        companion object {
            fun fromWire(value: String?): Category =
                entries.firstOrNull { it.wireValue == value?.trim()?.lowercase() } ?: OTHER
        }
    }

    val entries: List<Entry> = listOf(
        // --- Sebze ---
        Entry("ing-tomato", "domates", "tomato", Category.VEGETABLE),
        Entry("ing-cucumber", "salatalık", "cucumber", Category.VEGETABLE, listOf("hıyar")),
        Entry("ing-onion", "soğan", "onion", Category.VEGETABLE, listOf("kuru soğan")),
        Entry("ing-spring-onion", "taze soğan", "spring onion", Category.VEGETABLE, listOf("yeşil soğan", "scallion")),
        Entry("ing-garlic", "sarımsak", "garlic", Category.VEGETABLE),
        Entry("ing-potato", "patates", "potato", Category.VEGETABLE),
        Entry("ing-carrot", "havuç", "carrot", Category.VEGETABLE),
        Entry("ing-pepper", "biber", "pepper", Category.VEGETABLE, listOf("sivri biber", "çarliston biber")),
        Entry("ing-bell-pepper", "dolmalık biber", "bell pepper", Category.VEGETABLE, listOf("kapya biber")),
        Entry("ing-eggplant", "patlıcan", "eggplant", Category.VEGETABLE, listOf("aubergine")),
        Entry("ing-zucchini", "kabak", "zucchini", Category.VEGETABLE, listOf("courgette", "sakız kabağı")),
        Entry("ing-lettuce", "marul", "lettuce", Category.VEGETABLE),
        Entry("ing-cabbage", "lahana", "cabbage", Category.VEGETABLE),
        Entry("ing-spinach", "ıspanak", "spinach", Category.VEGETABLE),
        Entry("ing-broccoli", "brokoli", "broccoli", Category.VEGETABLE),
        Entry("ing-cauliflower", "karnabahar", "cauliflower", Category.VEGETABLE),
        Entry("ing-mushroom", "mantar", "mushroom", Category.VEGETABLE),
        Entry("ing-leek", "pırasa", "leek", Category.VEGETABLE),
        Entry("ing-celery", "kereviz", "celery", Category.VEGETABLE),
        Entry("ing-green-bean", "taze fasulye", "green bean", Category.VEGETABLE, listOf("ayşe kadın fasulye")),
        Entry("ing-pea", "bezelye", "pea", Category.VEGETABLE),
        Entry("ing-corn", "mısır", "corn", Category.VEGETABLE),
        Entry("ing-beet", "pancar", "beetroot", Category.VEGETABLE),
        Entry("ing-radish", "turp", "radish", Category.VEGETABLE),
        Entry("ing-pumpkin", "bal kabağı", "pumpkin", Category.VEGETABLE),
        Entry("ing-okra", "bamya", "okra", Category.VEGETABLE),
        Entry("ing-artichoke", "enginar", "artichoke", Category.VEGETABLE),
        Entry("ing-turnip", "şalgam", "turnip", Category.VEGETABLE),

        // --- Meyve ---
        Entry("ing-apple", "elma", "apple", Category.FRUIT),
        Entry("ing-banana", "muz", "banana", Category.FRUIT),
        Entry("ing-orange", "portakal", "orange", Category.FRUIT),
        Entry("ing-lemon", "limon", "lemon", Category.FRUIT),
        Entry("ing-lime", "misket limonu", "lime", Category.FRUIT),
        Entry("ing-grape", "üzüm", "grape", Category.FRUIT),
        Entry("ing-strawberry", "çilek", "strawberry", Category.FRUIT),
        Entry("ing-watermelon", "karpuz", "watermelon", Category.FRUIT),
        Entry("ing-melon", "kavun", "melon", Category.FRUIT),
        Entry("ing-peach", "şeftali", "peach", Category.FRUIT),
        Entry("ing-apricot", "kayısı", "apricot", Category.FRUIT),
        Entry("ing-cherry", "kiraz", "cherry", Category.FRUIT),
        Entry("ing-sour-cherry", "vişne", "sour cherry", Category.FRUIT),
        Entry("ing-pear", "armut", "pear", Category.FRUIT),
        Entry("ing-plum", "erik", "plum", Category.FRUIT),
        Entry("ing-fig", "incir", "fig", Category.FRUIT),
        Entry("ing-pomegranate", "nar", "pomegranate", Category.FRUIT),
        Entry("ing-kiwi", "kivi", "kiwi", Category.FRUIT),
        Entry("ing-avocado", "avokado", "avocado", Category.FRUIT),
        Entry("ing-quince", "ayva", "quince", Category.FRUIT),

        // --- Süt ürünleri ve yumurta ---
        Entry("ing-egg", "yumurta", "egg", Category.DAIRY_EGGS),
        Entry("ing-milk", "süt", "milk", Category.DAIRY_EGGS),
        Entry("ing-yogurt", "yoğurt", "yogurt", Category.DAIRY_EGGS, listOf("yoghurt")),
        Entry("ing-cheese", "peynir", "cheese", Category.DAIRY_EGGS),
        Entry("ing-white-cheese", "beyaz peynir", "white cheese", Category.DAIRY_EGGS, listOf("feta")),
        Entry("ing-kashar-cheese", "kaşar peyniri", "kashar cheese", Category.DAIRY_EGGS, listOf("kaşar")),
        Entry("ing-cream-cheese", "krem peynir", "cream cheese", Category.DAIRY_EGGS),
        Entry("ing-butter", "tereyağı", "butter", Category.DAIRY_EGGS),
        Entry("ing-cream", "krema", "cream", Category.DAIRY_EGGS),
        Entry("ing-ayran", "ayran", "ayran", Category.BEVERAGE),
        Entry("ing-kefir", "kefir", "kefir", Category.DAIRY_EGGS),

        // --- Et, tavuk, balık ---
        Entry("ing-chicken", "tavuk", "chicken", Category.MEAT_FISH),
        Entry("ing-chicken-breast", "tavuk göğsü", "chicken breast", Category.MEAT_FISH),
        Entry("ing-ground-beef", "kıyma", "ground beef", Category.MEAT_FISH, listOf("kıymalı", "minced meat")),
        Entry("ing-beef", "dana eti", "beef", Category.MEAT_FISH, listOf("sığır eti")),
        Entry("ing-lamb", "kuzu eti", "lamb", Category.MEAT_FISH),
        Entry("ing-fish", "balık", "fish", Category.MEAT_FISH),
        Entry("ing-anchovy", "hamsi", "anchovy", Category.MEAT_FISH),
        Entry("ing-salmon", "somon", "salmon", Category.MEAT_FISH),
        Entry("ing-tuna", "ton balığı", "tuna", Category.MEAT_FISH),
        Entry("ing-shrimp", "karides", "shrimp", Category.MEAT_FISH),
        Entry("ing-sausage", "sosis", "sausage", Category.MEAT_FISH),
        Entry("ing-sucuk", "sucuk", "sucuk", Category.MEAT_FISH, listOf("turkish sausage")),
        Entry("ing-salami", "salam", "salami", Category.MEAT_FISH),
        Entry("ing-pastrami", "pastırma", "pastrami", Category.MEAT_FISH),

        // --- Tahıl ve unlu ---
        Entry("ing-rice", "pirinç", "rice", Category.GRAIN),
        Entry("ing-bulgur", "bulgur", "bulgur", Category.GRAIN),
        Entry("ing-pasta", "makarna", "pasta", Category.GRAIN, listOf("spagetti", "spaghetti")),
        Entry("ing-bread", "ekmek", "bread", Category.GRAIN),
        Entry("ing-flour", "un", "flour", Category.GRAIN),
        Entry("ing-oat", "yulaf", "oat", Category.GRAIN),
        Entry("ing-couscous", "kuskus", "couscous", Category.GRAIN),
        Entry("ing-semolina", "irmik", "semolina", Category.GRAIN),
        Entry("ing-noodle", "erişte", "noodle", Category.GRAIN),
        Entry("ing-tortilla", "lavaş", "tortilla", Category.GRAIN, listOf("wrap")),

        // --- Bakliyat ---
        Entry("ing-lentil", "mercimek", "lentil", Category.LEGUME, listOf("kırmızı mercimek", "yeşil mercimek")),
        Entry("ing-chickpea", "nohut", "chickpea", Category.LEGUME),
        Entry("ing-white-bean", "kuru fasulye", "white bean", Category.LEGUME),
        Entry("ing-kidney-bean", "barbunya", "kidney bean", Category.LEGUME),

        // --- Yeşillik ---
        Entry("ing-parsley", "maydanoz", "parsley", Category.HERB),
        Entry("ing-dill", "dereotu", "dill", Category.HERB),
        Entry("ing-mint", "nane", "mint", Category.HERB),
        Entry("ing-basil", "fesleğen", "basil", Category.HERB),
        Entry("ing-arugula", "roka", "arugula", Category.HERB, listOf("rocket")),
        Entry("ing-cress", "tere", "cress", Category.HERB),
        Entry("ing-thyme", "kekik", "thyme", Category.HERB, listOf("oregano")),
        Entry("ing-rosemary", "biberiye", "rosemary", Category.HERB),

        // --- Baharat ---
        Entry("ing-salt", "tuz", "salt", Category.SPICE),
        Entry("ing-black-pepper", "karabiber", "black pepper", Category.SPICE),
        Entry("ing-red-pepper-flakes", "pul biber", "red pepper flakes", Category.SPICE),
        Entry("ing-cumin", "kimyon", "cumin", Category.SPICE),
        Entry("ing-paprika", "toz biber", "paprika", Category.SPICE),
        Entry("ing-cinnamon", "tarçın", "cinnamon", Category.SPICE),
        Entry("ing-sumac", "sumak", "sumac", Category.SPICE),
        Entry("ing-turmeric", "zerdeçal", "turmeric", Category.SPICE),

        // --- Sos, yağ, katkı ---
        Entry("ing-olive-oil", "zeytinyağı", "olive oil", Category.CONDIMENT),
        Entry("ing-sunflower-oil", "ayçiçek yağı", "sunflower oil", Category.CONDIMENT, listOf("sıvı yağ")),
        Entry("ing-tomato-paste", "salça", "tomato paste", Category.CONDIMENT, listOf("domates salçası", "biber salçası")),
        Entry("ing-vinegar", "sirke", "vinegar", Category.CONDIMENT),
        Entry("ing-lemon-juice", "limon suyu", "lemon juice", Category.CONDIMENT),
        Entry("ing-mayonnaise", "mayonez", "mayonnaise", Category.CONDIMENT),
        Entry("ing-ketchup", "ketçap", "ketchup", Category.CONDIMENT),
        Entry("ing-mustard", "hardal", "mustard", Category.CONDIMENT),
        Entry("ing-honey", "bal", "honey", Category.CONDIMENT),
        Entry("ing-jam", "reçel", "jam", Category.CONDIMENT),
        Entry("ing-tahini", "tahin", "tahini", Category.CONDIMENT),
        Entry("ing-molasses", "pekmez", "molasses", Category.CONDIMENT),
        Entry("ing-sugar", "şeker", "sugar", Category.CONDIMENT),
        Entry("ing-olive", "zeytin", "olive", Category.CONDIMENT),
        Entry("ing-pickle", "turşu", "pickle", Category.CONDIMENT),
        Entry("ing-soy-sauce", "soya sosu", "soy sauce", Category.CONDIMENT),
        Entry("ing-yeast", "maya", "yeast", Category.CONDIMENT),
        Entry("ing-baking-powder", "kabartma tozu", "baking powder", Category.CONDIMENT),

        // --- Kuruyemiş ---
        Entry("ing-walnut", "ceviz", "walnut", Category.OTHER),
        Entry("ing-hazelnut", "fındık", "hazelnut", Category.OTHER),
        Entry("ing-almond", "badem", "almond", Category.OTHER),
        Entry("ing-peanut", "yer fıstığı", "peanut", Category.OTHER),
        Entry("ing-raisin", "kuru üzüm", "raisin", Category.OTHER),

        // --- İçecek ---
        Entry("ing-water", "su", "water", Category.BEVERAGE),
        Entry("ing-tea", "çay", "tea", Category.BEVERAGE),
        Entry("ing-coffee", "kahve", "coffee", Category.BEVERAGE),
        Entry("ing-orange-juice", "portakal suyu", "orange juice", Category.BEVERAGE),
        Entry("ing-soda", "gazoz", "soda", Category.BEVERAGE),
    )

    init {
        // Katalog elle bakılıyor; iki satırın aynı kimliği ya da aynı adı
        // taşıması sessizce yanlış eşleşme üretir. Açılışta patlamak, üretimde
        // yanlış malzeme göstermekten iyidir.
        val duplicateIds = entries.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        require(duplicateIds.isEmpty()) { "Katalogda yinelenen kimlik: $duplicateIds" }
    }
}
