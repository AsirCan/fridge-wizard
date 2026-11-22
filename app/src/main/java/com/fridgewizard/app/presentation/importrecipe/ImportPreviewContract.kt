package com.fridgewizard.app.presentation.importrecipe

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.model.ImportedRecipe
import com.fridgewizard.app.core.model.ParsedIngredientLine
import com.fridgewizard.app.presentation.mvi.UiAction
import com.fridgewizard.app.presentation.mvi.UiEffect
import com.fridgewizard.app.presentation.mvi.UiState

/**
 * Bağlantıdan tarif içe aktarma önizlemesinin MVI sözleşmesi
 * (issue #150, #195, ADR-0023).
 *
 * Ekranın varlık sebebi ADR-0023'ün kararı: sunucu malzemeleri **ham dize**
 * döndürüyor ve kanonik birime çevirme burada, **kullanıcının
 * düzeltebileceği** yerde yapılıyor. Sunucunun tahminini kesinmiş gibi
 * kaydetmek, düzeltilemeyen bir yanlış üretirdi.
 *
 * [showSharedWithoutUrlNotice], sistem Paylaş menüsünden (`ACTION_SEND`)
 * gelen metinde geçerli bir HTTP/HTTPS bağlantısı bulunamadığında (`true`)
 * adres alanının yakınında bilgilendirme metni gösterir; bir [AppError]
 * değildir ve kullanıcı adres alanını ilk kez değiştirdiğinde kapanır.
 */
data class ImportPreviewUiState(
    val url: String = "",
    val showSharedWithoutUrlNotice: Boolean = false,
    val isImporting: Boolean = false,
    val isSaving: Boolean = false,
    val recipe: ImportedRecipe? = null,
    val ingredientLines: List<EditableIngredientLine> = emptyList(),
    /** Kullanıcının alerjenleriyle deterministik eşleşen uyarılar (issue #233, ADR-0024). */
    val allergenWarnings: List<String> = emptyList(),
    /** Kullanıcının ayarlarda eklediği güncel alerjen listesi (issue #233). */
    val userAllergens: List<String> = emptyList(),
    /** Önizleme taramasında eşleşmeyen kullanıcı alerjenleri; hatırlatma kartında gösterilir. */
    val unmatchedAllergens: List<String> = emptyList(),
    val error: AppError? = null,
) : UiState {

    /**
     * Önizlemede manuel kontrol hatırlatması gösterilecek alerjenler:
     * eşleşme yoksa tüm kullanıcı alerjenleri, kısmi eşleşme varsa eşleşmeyenler.
     */
    val reminderAllergens: List<String>
        get() = if (allergenWarnings.isEmpty()) userAllergens else unmatchedAllergens

    val canImport: Boolean get() = url.isNotBlank() && !isImporting && !isSaving

    /**
     * Kaydetmek için en az bir malzeme gerekiyor: malzemesiz bir tarif
     * kaydedilirse kullanıcı, geri dönüp neyi kaybettiğini anlayamaz.
     */
    val canSave: Boolean
        get() = recipe != null && !isSaving && ingredientLines.any { it.isSavable }

    /** Kaydedilecek satırlar; [canSave] ve kayıt aynı ölçütü kullanır. */
    val savableLines: List<EditableIngredientLine>
        get() = ingredientLines.filter { it.isSavable }

    /** Ayrıştırmanın anlayamadığı satır sayısı; kullanıcıyı doğru yere çağırır. */
    val reviewCount: Int
        get() = ingredientLines.count { it.isIncluded && it.parsed.needsReview }
}

/**
 * Önizlemedeki tek malzeme satırı.
 *
 * [raw] kullanıcının **düzenlediği** metin; [parsed] onun her değişiklikte
 * yeniden ayrıştırılmış hâli. İkisinin ayrı tutulması ADR-0023'ün gereği:
 * kullanıcı ne yazdığını görebilmeli **ve** bizim ne anladığımızı.
 *
 * [isIncluded] `false` ise satır kaydedilmez ama **silinmez**: sayfadan gelen
 * bir malzemeyi yanlışlıkla çıkarmak geri alınabilir olmalı.
 */
data class EditableIngredientLine(
    val raw: String,
    val parsed: ParsedIngredientLine,
    val isIncluded: Boolean = true,
) {
    /**
     * Satır kaydedilebilir mi.
     *
     * İşaretli olmak yetmiyor, **adı da olmalı**. Kullanıcı bir satırın metnini
     * temizleyip onay kutusunu işaretli bırakabilir — sonuç, kaydedilen tarifte
     * adsız bir malzeme, yani listede boş bir satır olurdu.
     *
     * Sunucudan böyle bir satır **gelemez**: uç nokta malzemesiz sayfayı
     * reddediyor (`ParsedRecipe.isUsable`) ve istemci gelen boş dizeleri
     * ayıklıyor. Tek kaynağı kullanıcının kendi düzenlemesi, bu yüzden denetim
     * de burada.
     *
     * Satır **silinmiyor**: kullanıcı büyük olasılıkla yeniden yazmak için
     * temizledi. Yalnız kaydedilmiyor.
     */
    val isSavable: Boolean get() = isIncluded && parsed.name.isNotBlank()
}

sealed interface ImportPreviewAction : UiAction {
    data class UrlChanged(val url: String) : ImportPreviewAction
    data object ImportClicked : ImportPreviewAction
    data class LineEdited(val index: Int, val text: String) : ImportPreviewAction
    data class LineToggled(val index: Int) : ImportPreviewAction
    data object SaveClicked : ImportPreviewAction

    // Ayrı bir "hatayı kapat" aksiyonu **yok**. Hata, adres değiştiğinde ve
    // yeni bir getirme başladığında kendiliğinden temizleniyor — kullanıcının
    // hatayı gördükten sonra yapacağı iki şey de bunlar. Kapatma düğmesi
    // eklemek, mesajı okumakla düzeltmek arasına üçüncü bir adım koyardı.
}

sealed interface ImportPreviewEffect : UiEffect {
    /** Kayıt tamamlandı; ekran kapanır ve kayıtlı tarifler listesine dönülür. */
    data object Saved : ImportPreviewEffect

    /**
     * Kalıcılık hatası: tarif yazılamadı.
     *
     * Ekran **kapanmıyor** — kullanıcının düzelttiği satırlar hâlâ durumda ve
     * ekranı kapatmak onları da götürürdü. Yazma başarısızlığı çoğu zaman
     * geçici (disk dolu, veritabanı kilitli); kullanıcı yeniden deneyebilmeli.
     */
    data object SaveFailed : ImportPreviewEffect
}
