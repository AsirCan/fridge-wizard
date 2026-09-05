plugins {
    // Saf Kotlin/JVM: Android plugin'i uygulanırsa build kırılır (ADR-0017).
    id("fridgewizard.jvm.library")
    // Örnek tarif/malzeme fikstürleri modülle birlikte yayımlanır: `:app`
    // testleri `testFixtures(project(":core:model"))` ile aynı fikstürü okur.
    // Alternatifi fikstürü kopyalamaktı — iki kopya zamanla ayrışır ve
    // "aynı tarif" iki modülde farklı şey olurdu.
    `java-test-fixtures`
}

dependencies {
    // Ölçü birimi tablosu istemci ile sunucunun ortak sözleşmesidir (ADR-0006)
    // ve model tiplerinin genel API'sinde görünür (`Ingredient.unit`).
    api(project(":shared"))
    // `implementation`, `api` değil: `GroceryAisleClassifier` metin katlamak
    // için `SearchText`i kullanır ama onu kendi genel API'sinde taşımaz.
    // Aksansız/Türkçe duyarsız katlamanın tek kaynakta kalması önemli — ikinci
    // bir katlama kuralı, "süt" ile "sut"un arama ekranında eşleşip reyon
    // eşlemesinde eşleşmemesi demek olurdu.
    implementation(project(":core:common"))

    testImplementation(libs.junit)
}
