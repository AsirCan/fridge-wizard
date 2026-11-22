package com.fridgewizard.app.presentation.common

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import java.util.Locale
import kotlin.math.max

/**
 * Tarif paylaşımı için marka şablonlu dikey (4:5 / 1080px genişlik) yüksek kaliteli
 * görsel kart (bitmap) üreteci (issue #30).
 * Saf Android Canvas ve StaticLayout kullanarak sıfır ek bağımlılık ve maksimum hızla çalışır.
 */
object RecipeCardBitmapGenerator {

    private const val CARD_WIDTH = 1080
    private const val PADDING = 64f
    private const val CORNER_RADIUS = 40f

    fun generateCardBitmap(context: Context, recipe: Recipe): Bitmap {
        val resources = context.resources

        val brandName = resources.getString(R.string.card_brand_name)
        val tagline = resources.getString(R.string.card_footer_tagline)
        val servingsText = resources.getString(R.string.recipe_servings, recipe.servings)
        val timeText = resources.getString(R.string.recipe_total_time, recipe.totalTimeMinutes)
        val usedHeader = resources.getString(R.string.recipe_used_ingredients_header)
        val stepsHeader = resources.getString(R.string.recipe_steps_header)

        val contentWidth = CARD_WIDTH - (PADDING * 2) - 64f // Accounting for card margins and inner padding

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF191C1A)
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val titleLayout = StaticLayout.Builder.obtain(recipe.title, 0, recipe.title.length, titlePaint, contentWidth.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF191C1A)
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val stepPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF404943)
            textSize = 32f
            typeface = Typeface.DEFAULT
        }

        // 1. Calculate dynamic card height
        var calculatedHeight = 220f // Header banner
        calculatedHeight += PADDING + titleLayout.height + 28f // Title
        calculatedHeight += 84f + 36f // Info pills (time, servings, cuisine)

        val maxDisplayedIngredients = 6
        val allIngredients = recipe.usedIngredients + recipe.missingIngredients
        val usedToDisplay = recipe.usedIngredients.take(4)
        val missingToDisplay = recipe.missingIngredients.take(2)
        val totalDisplayedCount = usedToDisplay.size + missingToDisplay.size

        calculatedHeight += 56f + (totalDisplayedCount * 54f)
        val remainingCount = allIngredients.size - totalDisplayedCount
        if (remainingCount > 0) {
            calculatedHeight += 52f
        }
        calculatedHeight += 36f // Space after ingredients

        // Steps preview calculation
        val maxSteps = 3
        val displayedSteps = recipe.steps.take(maxSteps)
        calculatedHeight += 56f
        displayedSteps.forEach { step ->
            val stepText = "${step.order}. ${step.text}"
            val layout = StaticLayout.Builder.obtain(stepText, 0, stepText.length, stepPaint, contentWidth.toInt())
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            calculatedHeight += layout.height + 20f
        }
        calculatedHeight += 120f // Footer space

        val cardHeight = max(1350, calculatedHeight.toInt() + 80)

        val bitmap = Bitmap.createBitmap(CARD_WIDTH, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Outer Background Fill (Soft neutral tint)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFF4F6F4)
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), cardHeight.toFloat(), bgPaint)

        // Inner Card Container
        val cardMargin = 32f
        val cardRect = RectF(cardMargin, cardMargin, CARD_WIDTH - cardMargin, cardHeight - cardMargin)
        val containerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFFFFFFF)
            setShadowLayer(20f, 0f, 10f, intColor(0x18000000))
        }
        canvas.drawRoundRect(cardRect, CORNER_RADIUS, CORNER_RADIUS, containerPaint)

        // 2. Header Banner Gradient (Emerald / Forest Green)
        val headerHeight = 220f
        val headerRect = RectF(cardMargin, cardMargin, CARD_WIDTH - cardMargin, cardMargin + headerHeight)
        val headerPath = Path().apply {
            addRoundRect(
                headerRect,
                floatArrayOf(CORNER_RADIUS, CORNER_RADIUS, CORNER_RADIUS, CORNER_RADIUS, 0f, 0f, 0f, 0f),
                Path.Direction.CW,
            )
        }

        val headerGradient = LinearGradient(
            cardMargin, cardMargin, CARD_WIDTH - cardMargin, cardMargin + headerHeight,
            intColor(0xFF007A53), intColor(0xFF004D36), Shader.TileMode.CLAMP,
        )

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = headerGradient
        }
        canvas.drawPath(headerPath, headerPaint)

        // Brand Name Badge in Header
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFFFFFFF)
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("🧊✨ $brandName", cardMargin + PADDING, cardMargin + 130f, brandPaint)

        var currentY = cardMargin + headerHeight + PADDING

        // 3. Recipe Title
        canvas.save()
        canvas.translate(cardMargin + PADDING, currentY)
        titleLayout.draw(canvas)
        canvas.restore()
        currentY += titleLayout.height + 32f

        // 4. Info Pills (Servings, Time, Cuisine)
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFEAF5EF)
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFC2E8D4)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF00523C)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val pills = mutableListOf("⏱️ $timeText", "🍽️ $servingsText")
        val cuisine = recipe.cuisine
        if (!cuisine.isNullOrBlank()) pills.add(cuisinePill(resources, cuisine))

        var pillX = cardMargin + PADDING
        pills.forEach { pillText ->
            val pillWidth = pillTextPaint.measureText(pillText) + 52f
            val pillRect = RectF(pillX, currentY, pillX + pillWidth, currentY + 66f)
            canvas.drawRoundRect(pillRect, 33f, 33f, pillBgPaint)
            canvas.drawRoundRect(pillRect, 33f, 33f, pillBorderPaint)
            canvas.drawText(pillText, pillX + 26f, currentY + 44f, pillTextPaint)
            pillX += pillWidth + 20f
        }

        currentY += 102f

        // 5. Divider Line
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFE1E4E0)
            strokeWidth = 2f
        }
        canvas.drawLine(cardMargin + PADDING, currentY, CARD_WIDTH - cardMargin - PADDING, currentY, dividerPaint)
        currentY += 44f

        // 6. Ingredients Section
        canvas.drawText("🥗 $usedHeader", cardMargin + PADDING, currentY + 36f, sectionPaint)
        currentY += 64f

        val bulletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF007A53)
        }
        val ingredientTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF191C1A)
            textSize = 34f
        }

        usedToDisplay.forEach { ing ->
            canvas.drawCircle(cardMargin + PADDING + 12f, currentY + 18f, 8f, bulletPaint)
            canvas.drawText(formatIngredient(resources, ing), cardMargin + PADDING + 36f, currentY + 28f, ingredientTextPaint)
            currentY += 52f
        }

        if (missingToDisplay.isNotEmpty()) {
            val missingBulletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = intColor(0xFFBA1A1A)
            }
            missingToDisplay.forEach { ing ->
                canvas.drawCircle(cardMargin + PADDING + 12f, currentY + 18f, 8f, missingBulletPaint)
                canvas.drawText(formatIngredient(resources, ing), cardMargin + PADDING + 36f, currentY + 28f, ingredientTextPaint)
                currentY += 52f
            }
        }

        if (remainingCount > 0) {
            val moreText = resources.getString(R.string.card_more_ingredients, remainingCount)
            val morePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = intColor(0xFF707973)
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            canvas.drawText(moreText, cardMargin + PADDING + 36f, currentY + 24f, morePaint)
            currentY += 52f
        }

        currentY += 24f
        canvas.drawLine(cardMargin + PADDING, currentY, CARD_WIDTH - cardMargin - PADDING, currentY, dividerPaint)
        currentY += 44f

        // 7. Recipe Steps Preview
        canvas.drawText("📝 $stepsHeader", cardMargin + PADDING, currentY + 36f, sectionPaint)
        currentY += 64f

        displayedSteps.forEach { step ->
            val stepText = "${step.order}. ${step.text}"
            val stepLayout = StaticLayout.Builder.obtain(stepText, 0, stepText.length, stepPaint, contentWidth.toInt())
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            canvas.save()
            canvas.translate(cardMargin + PADDING, currentY)
            stepLayout.draw(canvas)
            canvas.restore()
            currentY += stepLayout.height + 22f
        }

        // 8. Card Footer
        val footerY = cardHeight - cardMargin - 44f
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF707973)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        canvas.drawText("✨ $tagline", cardMargin + PADDING, footerY, footerPaint)

        return bitmap
    }

    /**
     * Mutfak pilini yerelleştirilmiş etiketle üretir; bilinmeyen değer aynen kalır.
     * Kartı üreten context'in dili (`resources.configuration.locales[0]`) kullanılır.
     */
    internal fun cuisinePill(resources: Resources, cuisine: String): String {
        val label = cuisineLabelRes(cuisine)?.let(resources::getString) ?: cuisine
        return "🍳 $label"
    }

    /**
     * Malzeme satırını "ad — miktar birim" biçiminde üretir. Miktar locale'e göre
     * (TR "1,5"), birim string kaynağından ("yemek kaşığı") yazılır; enum adı
     * ekrana sızmaz (issue #239). Yapılandırma dili boşsa sistem varsayılanına
     * düşülür.
     */
    internal fun formatIngredient(resources: Resources, ing: RecipeIngredient): String {
        val locale = resources.configuration.locales[0] ?: Locale.getDefault()
        val qty = ing.quantity?.let { formatQuantity(it, locale) } ?: ""
        val unitStr = ing.unit?.let { resources.getString(it.toLabelRes()) } ?: ""
        val qtyWithUnit = if (qty.isNotBlank()) {
            if (unitStr.isNotBlank()) "$qty $unitStr" else qty
        } else ""

        return if (qtyWithUnit.isNotBlank()) "${ing.name} — $qtyWithUnit" else ing.name
    }

    private fun intColor(colorLong: Long): Int = colorLong.toInt()
}
