package com.fridgewizard.app.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.adaptive.AdaptiveContentPane
import com.fridgewizard.app.presentation.adaptive.rememberAppWindowSizeClass
import com.fridgewizard.app.presentation.adaptive.usesNavigationRail
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween

/**
 * Alt gezinme sekmeleri (ROADMAP 11a — Faz 5b): dört üst düzey hedef.
 * Tarif/tanıma/detay gibi akış ekranları tam ekran açılır, gezinme gizlenir.
 */
internal data class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    val labelRes: Int,
    val contentDescRes: Int,
    val testTag: String,
)

internal val topLevelDestinations = listOf(
    TopLevelDestination(
        route = IngredientsRoute,
        icon = Icons.Filled.Home,
        labelRes = R.string.nav_home_label,
        contentDescRes = R.string.nav_home_content_desc,
        testTag = "nav_home_button",
    ),
    TopLevelDestination(
        route = SavedRecipesRoute,
        icon = Icons.Filled.Favorite,
        labelRes = R.string.nav_saved_label,
        contentDescRes = R.string.nav_saved_content_desc,
        testTag = "nav_saved_button",
    ),
    TopLevelDestination(
        route = ShoppingListRoute,
        icon = Icons.Filled.ShoppingCart,
        labelRes = R.string.nav_shopping_label,
        contentDescRes = R.string.nav_shopping_content_desc,
        testTag = "nav_shopping_button",
    ),
    TopLevelDestination(
        route = SettingsRoute,
        icon = Icons.Filled.Settings,
        labelRes = R.string.nav_settings_label,
        contentDescRes = R.string.nav_settings_content_desc,
        testTag = "nav_settings_button",
    ),
)

/**
 * Sekme rotalarının Navigation'ın gördüğü ad karşılığı. Geçiş animasyonu
 * seçimi buna bakar (issue #25): iki uç da sekmeyse yanal hareket, değilse
 * yığın hareketi. Listeyle aynı dosyada türetilir ki ayrışamasın.
 */
internal val topLevelRouteNames: Set<String> =
    topLevelDestinations.mapNotNullTo(mutableSetOf()) { it.route::class.qualifiedName }

/**
 * Uygulama kabuğu: gezinme + içerik panosu (issue #26, ADR-0015).
 *
 * Durumsuz tutuldu ki adaptif kapı (`AdaptiveLayoutTest`) ekranları
 * **üretimdeki kabuğun içinde** çizebilsin. Kapı ekranı çıplak çizseydi ray
 * genişliğini, pano sınırını ve kenar dolgularını hiç görmezdi — yani düzenin
 * asıl bozulduğu yeri.
 */
@Composable
internal fun AppNavigationScaffold(
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    showNavigation: Boolean = selected != null,
    content: @Composable () -> Unit,
) {
    val windowSizeClass = rememberAppWindowSizeClass()
    val useRail = windowSizeClass.usesNavigationRail
    val navigationVisible = showNavigation
    val bottomBarVisible = navigationVisible && !useRail
    val duration = MotionTokens.DURATION_SCREEN_MILLIS

    // Alt kenar dolgusunu çubuk varken **çubuk** yönetir (M3 varsayılanı).
    // Çubuk yokken — rayda ve akış ekranlarında — kimse yönetmiyordu: içeriğin
    // son ögesi hareket çubuğunun altında kalıyordu.
    val contentInsetSides = if (bottomBarVisible) {
        WindowInsetsSides.Horizontal
    } else {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    }

    Scaffold(
        // Kenar dolgularını içerideki ekran Scaffold'ları yönetir; burada yalnız
        // alt çubuk yüksekliği hesaba katılır (çift dolguyu önler).
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Çubuk akış ekranlarında ve geniş pencerede görünmez. Eskiden
            // anında yok oluyordu ve altındaki içerik 80dp zıplıyordu; şimdi
            // yüksekliğiyle birlikte kayarak iniyor — Scaffold dolguyu her
            // karede yeniden hesaplar, içerik de onunla akar (issue #25).
            AnimatedVisibility(
                visible = bottomBarVisible,
                enter = expandVertically(animationSpec = motionTween(duration)) +
                    slideInVertically(
                        animationSpec = motionTween(duration),
                        initialOffsetY = { height -> height },
                    ),
                exit = shrinkVertically(animationSpec = motionTween(duration)) +
                    slideOutVertically(
                        animationSpec = motionTween(duration),
                        targetOffsetY = { height -> height },
                    ),
            ) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = destination == selected,
                            onClick = { if (destination != selected) onSelect(destination) },
                            icon = { DestinationIcon(destination) },
                            label = { Text(text = stringResource(destination.labelRes)) },
                            modifier = Modifier.testTag(destination.testTag),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // Yatay güvenli alan **tek** yerde uygulanır. Ekranlar bugüne
                // kadar yalnız durum çubuğunu hesaba katıyordu; yatay yönelimde
                // çentik ve yan duran 3 tuşlu gezinme çubuğu içeriğin üstüne
                // biniyordu (issue #26 denetim bulgusu).
                //
                // `windowInsetsPadding` uyguladığı kenarı **tüketir**: içerideki
                // ekran Scaffold'ları (ör. Tanıtım `safeDrawing` istiyor) aynı
                // kenarı bir daha uygulamaz, yani çift dolgu oluşmaz. Ray da bu
                // dolgunun içinde kalır.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(contentInsetSides)),
        ) {
            AnimatedVisibility(
                visible = navigationVisible && useRail,
                enter = expandHorizontally(animationSpec = motionTween(duration)) +
                    slideInHorizontally(
                        animationSpec = motionTween(duration),
                        initialOffsetX = { width -> -width },
                    ),
                exit = shrinkHorizontally(animationSpec = motionTween(duration)) +
                    slideOutHorizontally(
                        animationSpec = motionTween(duration),
                        targetOffsetX = { width -> -width },
                    ),
            ) {
                NavigationRail(
                    // Yalnız dikey: yatay kenar yukarıda uygulanıp tüketildi.
                    // Dikeyi rayın kendisi uygulamalı — ekran Scaffold'ları
                    // içerideki içeriği koruyor ama raya erişemiyor; verilmezse
                    // ilk hedef durum çubuğunun altında kalırdı.
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical),
                ) {
                    // Kaydırılabilir: dört hedef %200 yazı ölçeğinde yatay
                    // telefonda (411dp yükseklik) raya sığmıyor. Sığmayanı
                    // kırpmak "etkileşim kaybolmaz" ölçütünü doğrudan çiğnerdi.
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        topLevelDestinations.forEach { destination ->
                            NavigationRailItem(
                                selected = destination == selected,
                                onClick = { if (destination != selected) onSelect(destination) },
                                icon = { DestinationIcon(destination) },
                                label = { Text(text = stringResource(destination.labelRes)) },
                                modifier = Modifier.testTag(destination.testTag),
                            )
                        }
                    }
                }
            }

            AdaptiveContentPane(
                windowSizeClass = windowSizeClass,
                modifier = Modifier.weight(1f),
                content = content,
            )
        }
    }
}

@Composable
private fun DestinationIcon(destination: TopLevelDestination) {
    Icon(
        imageVector = destination.icon,
        contentDescription = stringResource(destination.contentDescRes),
    )
}
