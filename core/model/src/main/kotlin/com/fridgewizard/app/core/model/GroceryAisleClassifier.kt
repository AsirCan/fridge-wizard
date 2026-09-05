package com.fridgewizard.app.core.model

import com.fridgewizard.app.core.common.SearchText

/**
 * Malzeme adını market reyonuyla eşleyen **kural tabanlı yerel** sözlük
 * (issue #151).
 *
 * Ağ yok, yapay zekâ yok: eşleme tamamen çevrimdışı ve deterministik. Gerekçe
 * maliyet değil davranış — kullanıcı markette, çoğu zaman kötü bir bağlantıyla
 * listesine bakar; reyon başlıklarının o an gelmemesi listeyi işe yaramaz
 * kılardı. Ayrıca yanlış bir eşleme kullanıcı tarafından elle düzeltilebiliyor
 * ([ShoppingListItem.aisleOverride]), yani sözlüğün kusursuz olması gerekmiyor.
 *
 * ## Eşleme sırası
 *
 * 1. **Çok kelimeli ifadeler**, uzundan kısaya, katlanmış adın tamamında
 *    aranır. `kuru fasulye` bakliyattır ama `fasulye` tek başına manavdır;
 *    ifade önce bakılmasaydı ikincisi birincisini yutardı.
 * 2. **Kelimeler sağdan sola** taranır; her kelimede önce tam eşleşme, sonra
 *    ön ek eşleşmesi denenir. Sağdan sola olması dil bilgisel: hem Türkçede
 *    hem İngilizcede tamlamanın **baş adı sondadır** — "domates salçası" bir
 *    salçadır, domates değil.
 * 3. Hiçbiri tutmazsa [GroceryAisle.OTHER].
 *
 * ## Neden ön ek eşleşmesi
 *
 * Türkçe eklemeli bir dildir: "domatesi", "peyniri", "patatesler" hep aynı
 * malzemedir. Ön ek kuralı bunları tek satırla yakalar. Alt sınır
 * [MIN_PREFIX_LENGTH] karakterdir; daha kısa ön ekler ("un", "et", "yag")
 * alakasız kelimelerin içine düşerdi — bu yüzden onlar yalnız **tam** eşleşme
 * olarak listelenir.
 *
 * Ön ekin göremediği tek şey ünsüz yumuşamasıdır: "balık → balığı",
 * "ekmek → ekmeği", "gevrek → gevreği". Kök `k` ile biterken çekimli hâli `ğ`
 * taşıdığı için ön ek tutmaz; bu biçimler sözlükte **ayrıca** yazılıdır.
 *
 * ## Bilinçli belirsizlik
 *
 * İngilizce `pepper` hem dolmalık biberdir hem karabiber. Tek başına
 * [GroceryAisle.PRODUCE] sayılır — alışveriş listelerinde taze biber daha sık
 * geçer — ve `black pepper` ifadesi baharata çeker. Bu bir tahmindir; yanlış
 * düştüğünde kullanıcı reyonu elle değiştirir.
 */
object GroceryAisleClassifier {

    /** Ön ek eşleşmesinin güvenilir olduğu en kısa anahtar uzunluğu. */
    private const val MIN_PREFIX_LENGTH = 4

    fun classify(name: String): GroceryAisle {
        val folded = SearchText.fold(name.trim())
        if (folded.isEmpty()) return GroceryAisle.OTHER

        PHRASES.firstOrNull { (phrase, _) -> folded.contains(phrase) }
            ?.let { (_, aisle) -> return aisle }

        tokenize(folded).asReversed().forEach { token ->
            WORDS[token]?.let { return it }
            PREFIXES.firstOrNull { (prefix, _) -> token.startsWith(prefix) }
                ?.let { (_, aisle) -> return aisle }
        }

        return GroceryAisle.OTHER
    }

    /** Harf ve rakam dışındaki her şey ayraçtır: "2 kg kıyma", "biber (kırmızı)". */
    private fun tokenize(folded: String): List<String> =
        folded.split(TOKEN_SEPARATOR).filter { it.isNotEmpty() }

    private val TOKEN_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")

    /**
     * Sözlüğün tek kaynağı. Anahtarlar **katlanmış** yazılır
     * ([SearchText.fold]): aksansız, küçük harf, Türkçe `ı` → `i`.
     *
     * Liste eksiksiz olmayı hedeflemez; eşleşmeyen kalem [GroceryAisle.OTHER]
     * altında görünür ve kullanıcı reyonu elle seçebilir. Amaç, günlük
     * alışverişin büyük bölümünü kapsamak.
     */
    private val KEYWORDS: Map<String, GroceryAisle> = buildMap {
        aisle(
            GroceryAisle.PRODUCE,
            // Sebze
            "domates", "salatalik", "hiyar", "biber", "bell pepper", "patlican",
            "kabak", "sogan", "sarimsak", "patates", "havuc", "marul",
            "maydanoz", "dereotu", "nane", "roka", "ispanak", "pirasa",
            "lahana", "karnabahar", "brokoli", "mantar", "turp", "kereviz",
            "pancar", "enginar", "bamya", "bezelye", "fasulye", "taze fasulye",
            "misir", "avokado", "yesillik",
            // Meyve
            "limon", "portakal", "mandalina", "elma", "armut", "muz", "cilek",
            "uzum", "karpuz", "kavun", "seftali", "kayisi", "erik", "kiraz",
            "nar", "incir", "ananas", "kivi",
            // İngilizce
            "tomato", "cucumber", "pepper", "peppers", "eggplant", "aubergine",
            "zucchini", "courgette", "onion", "garlic", "potato", "potatoes",
            "carrot", "lettuce", "parsley", "dill", "mint", "arugula", "rocket",
            "spinach", "leek", "cabbage", "cauliflower", "broccoli", "mushroom",
            "radish", "celery", "beetroot", "green bean", "lemon", "orange",
            "apple", "pear", "banana", "strawberry", "grape", "watermelon",
            "melon", "peach", "apricot", "plum", "cherry", "pineapple",
            "avocado",
        )

        aisle(
            GroceryAisle.BAKERY,
            "ekmek", "ekmegi", "pide", "lavas", "yufka", "simit", "bazlama",
            "borek", "pogaca", "kruvasan", "galeta",
            "bread", "baguette", "bun", "buns", "roll", "rolls", "tortilla",
            "pita", "croissant", "toast",
        )

        aisle(
            GroceryAisle.MEAT_FISH,
            "et", "eti", "kiyma", "kuzu", "dana", "tavuk", "hindi", "kanat",
            "ciger", "sakatat", "kofte", "sucuk",
            "balik", "baligi", "hamsi", "somon", "levrek", "cipura", "palamut",
            "sardalya", "karides", "midye", "kalamar",
            "meat", "mince", "beef", "lamb", "veal", "pork", "chicken",
            "turkey", "fish", "salmon", "shrimp", "prawn", "tuna", "anchovy",
            "mussel",
        )

        aisle(
            GroceryAisle.DAIRY_DELI,
            "sut", "sutu", "yogurt", "ayran", "kefir", "peynir", "kasar", "lor",
            "labne", "kaymak", "tereyagi", "tereyag", "krema", "yumurta",
            "salam", "sosis", "pastirma", "jambon", "zeytin",
            "milk", "yoghurt", "cheese", "cheddar", "mozzarella", "parmesan",
            "feta", "butter", "cream", "egg", "eggs", "sausage", "salami",
            "ham", "olive",
        )

        aisle(
            GroceryAisle.DRY_GOODS,
            "pirinc", "bulgur", "makarna", "sehriye", "eriste", "un", "irmik",
            "nisasta", "yulaf", "musli", "gevrek", "gevregi", "misir gevregi",
            "nohut", "mercimek", "barbunya", "bakla", "kuru fasulye", "seker",
            "maya", "kabartma tozu", "vanilin", "ceviz", "findik", "badem",
            "fistik", "leblebi", "kuruyemis", "kuru uzum", "kuru kayisi",
            "hurma", "bal", "recel", "konserve", "cay", "kahve", "kakao",
            "cikolata", "biskuvi", "kraker",
            "rice", "pasta", "spaghetti", "macaroni", "noodle", "flour",
            "semolina", "starch", "oat", "oats", "muesli", "cereal", "quinoa",
            "couscous", "chickpea", "lentil", "bean", "beans", "sugar", "yeast",
            "baking powder", "walnut", "hazelnut", "almond", "peanut", "raisin",
            "honey", "jam", "tea", "coffee", "cocoa", "chocolate", "biscuit",
            "cracker",
        )

        aisle(
            GroceryAisle.SPICES_SAUCES,
            "tuz", "karabiber", "kara biber", "pul biber", "toz biber",
            "kimyon", "kekik", "tarcin", "zerdecal", "kurkuma", "defne",
            "susam", "sumak", "zencefil", "hardal", "salca", "ketcap",
            "mayonez", "sirke", "zeytinyagi", "zeytin yagi", "aycicek yagi",
            "sivi yag", "yag", "yagi", "sos", "sosu", "soya sosu", "vanilya",
            "safran",
            "salt", "black pepper", "cumin", "thyme", "oregano", "cinnamon",
            "turmeric", "paprika", "bay leaf", "sesame", "sumac", "ginger",
            "mustard", "paste", "ketchup", "mayonnaise", "vinegar",
            "olive oil", "sunflower oil", "oil", "sauce", "soy sauce",
            "vanilla", "saffron",
        )
    }

    private fun MutableMap<String, GroceryAisle>.aisle(
        aisle: GroceryAisle,
        vararg keywords: String,
    ) {
        keywords.forEach { keyword -> put(keyword, aisle) }
    }

    /** Boşluk içeren anahtarlar; uzundan kısaya — özel olan genel olanı yener. */
    private val PHRASES: List<Pair<String, GroceryAisle>> =
        KEYWORDS.entries
            .filter { it.key.contains(' ') }
            .sortedByDescending { it.key.length }
            .map { it.key to it.value }

    private val WORDS: Map<String, GroceryAisle> =
        KEYWORDS.filterKeys { !it.contains(' ') }

    /** Ön ek adayları; uzundan kısaya — "tereyagi", "yagi"dan önce denenir. */
    private val PREFIXES: List<Pair<String, GroceryAisle>> =
        WORDS.entries
            .filter { it.key.length >= MIN_PREFIX_LENGTH }
            .sortedByDescending { it.key.length }
            .map { it.key to it.value }
}
