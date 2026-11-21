package com.fridgewizard.app.presentation.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgewizard.app.R

/**
 * Google'ın marka kılavuzuna uyan giriş düğmesi (issue #103).
 *
 * Kılavuz (developers.google.com/identity/branding-guidelines) üç şeyi
 * **yasaklıyor**: logoyu yeniden çizmek, rengini/boyutunu değiştirmek ve
 * kılavuzdaki üç zemin dışında bir zemine koymak. Bu yüzden:
 *
 * - Logo resmî varlıktır (`ic_google_g_logo.png`, doğrudan Google'dan
 *   indirildi), elle çizilmiş bir vektör değil. `ContentScale.Fit` ile en-boy
 *   oranı korunur — varlık 200×204, yani kare değil ve gerilmemeli.
 * - Renkler VE yazı tipi Google kılavuzuna bağlı, marka teması uygulanmaz
 *   (issue #241): renkler uygulamanın kendi paletinden **gelmez**, kılavuzdaki
 *   açık ve koyu tema değerleri birebir kullanılır; metin stili de temadan
 *   miras alınan Plus Jakarta Sans'ı ezmek için açıkça
 *   [FontFamily.Default] (Android'de Roboto) kullanır. Bu, deponun geri
 *   kalanındaki `MaterialTheme.colorScheme`/`MaterialTheme.typography`
 *   alışkanlığının bilinçli istisnasıdır.
 *
 * **Bilinçli sapma:** kılavuz "Google Sans Medium" istiyor. O font genel
 * kullanıma açık değil ve depoya gömmek hem lisans hem APK boyutu sorunu
 * doğururdu; sistem yazı tipinin Medium ağırlığı kullanılıyor. Ölçüler
 * (14/20 sp) kılavuzdaki gibi.
 *
 * **Yükseklik 48dp**, kılavuzun tipik 40dp örneğinden yüksek: `A11yAudit`
 * dokunma hedefi için 48dp şart koşuyor (ADR-0013 Karar 3) ve kılavuz üst
 * sınır koymuyor. İki kural çakışmıyor, erişilebilirlik olan kazanıyor.
 */
@Composable
internal fun GoogleSignInButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val background = if (darkTheme) GOOGLE_DARK_BACKGROUND else GOOGLE_LIGHT_BACKGROUND
    val content = if (darkTheme) GOOGLE_DARK_TEXT else GOOGLE_LIGHT_TEXT
    val stroke = if (darkTheme) GOOGLE_DARK_STROKE else GOOGLE_LIGHT_STROKE

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(CORNER_RADIUS),
        border = BorderStroke(STROKE_WIDTH, stroke),
        colors = ButtonDefaults.buttonColors(
            containerColor = background,
            contentColor = content,
            // Devre dışı hâlde de marka renkleri korunur; yalnız saydamlık
            // düşer. Material'ın gri dolgusu logoyu izinsiz bir zemine
            // koymuş olurdu.
            disabledContainerColor = background.copy(alpha = DISABLED_ALPHA),
            disabledContentColor = content.copy(alpha = DISABLED_ALPHA),
        ),
        // Kılavuz: 12dp sol, logodan sonra 10dp, metinden sonra 12dp sağ.
        contentPadding = PaddingValues(start = EDGE_PADDING, end = EDGE_PADDING),
        modifier = modifier.heightIn(min = MIN_HEIGHT),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_google_g_logo),
                // Düğmenin kendi metni zaten "Google ile Giriş Yap" diyor;
                // logoya ayrı bir ad vermek ekran okuyucuda tekrar üretirdi.
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(LOGO_SIZE),
            )
            Spacer(modifier = Modifier.width(LOGO_TEXT_GAP))
            Text(
                text = stringResource(R.string.account_sign_in_button),
                // Marka teması bu düğmeye uygulanmaz: Google kılavuzu Roboto ister.
                fontFamily = FontFamily.Default,
                fontSize = TEXT_SIZE,
                lineHeight = TEXT_LINE_HEIGHT,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

// Kılavuzdaki değerler; uygulamanın paletine bağlanmaz ve tema ile değişmez.
private val GOOGLE_LIGHT_BACKGROUND = Color(0xFFFFFFFF)
private val GOOGLE_LIGHT_STROKE = Color(0xFF747775)
private val GOOGLE_LIGHT_TEXT = Color(0xFF1F1F1F)
private val GOOGLE_DARK_BACKGROUND = Color(0xFF131314)
private val GOOGLE_DARK_STROKE = Color(0xFF8E918F)
private val GOOGLE_DARK_TEXT = Color(0xFFE3E3E3)

private val CORNER_RADIUS = 20.dp
private val STROKE_WIDTH = 1.dp
private val MIN_HEIGHT = 48.dp
private val EDGE_PADDING = 12.dp
private val LOGO_TEXT_GAP = 10.dp
private val LOGO_SIZE = 20.dp
private val TEXT_SIZE = 14.sp
private val TEXT_LINE_HEIGHT = 20.sp
private const val DISABLED_ALPHA = 0.38f
