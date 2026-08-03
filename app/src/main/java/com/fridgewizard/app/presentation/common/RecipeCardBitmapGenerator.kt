package com.fridgewizard.app.presentation.common

import android.content.Context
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
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.Recipe
import com.fridgewizard.app.domain.model.RecipeIngredient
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
        val missingHeader = resources.getString(R.string.recipe_missing_ingredients_header)
        val stepsHeader = resources.getString(R.string.recipe_steps_header)

        // Pre-render height calculation
        val contentWidth = CARD_WIDTH - (PADDING * 2)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF1C1B1F)
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val titleLayout = StaticLayout.Builder.obtain(recipe.title, 0, recipe.title.length, titlePaint, contentWidth.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF49454F)
            textSize = 34f
            typeface = Typeface.DEFAULT
        }

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF1C1B1F)
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val stepPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF49454F)
            textSize = 32f
            typeface = Typeface.DEFAULT
        }

        // Calculate dynamic card height
        var calculatedHeight = 240f // Header banner
        calculatedHeight += PADDING + titleLayout.height + 24f // Title
        calculatedHeight += 80f + 32f // Info pills (time, servings, cuisine)

        // Ingredients calculation
        val maxDisplayedIngredients = 6
        val allIngredients = recipe.usedIngredients + recipe.missingIngredients
        val displayedIngredients = allIngredients.take(maxDisplayedIngredients)

        calculatedHeight += 48f + (displayedIngredients.size * 52f) + 32f

        // Steps preview
        val maxSteps = 3
        val displayedSteps = recipe.steps.take(maxSteps)
        calculatedHeight += 48f
        displayedSteps.forEach { step ->
            val layout = StaticLayout.Builder.obtain("${step.order}. ${step.text}", 0, "${step.order}. ${step.text}".length, stepPaint, contentWidth.toInt())
                .setMaxLines(2)
                .build()
            calculatedHeight += layout.height + 16f
        }
        calculatedHeight += 120f // Footer padding

        val cardHeight = max(1350, calculatedHeight.toInt() + 100)

        val bitmap = Bitmap.createBitmap(CARD_WIDTH, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background Fill
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFFBF8F5)
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), cardHeight.toFloat(), bgPaint)

        // Inner Card Container
        val cardMargin = 32f
        val cardRect = RectF(cardMargin, cardMargin, CARD_WIDTH - cardMargin, cardHeight - cardMargin)
        val containerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFFFFFFF)
            setShadowLayer(16f, 0f, 8f, intColor(0x1A000000))
        }
        canvas.drawRoundRect(cardRect, CORNER_RADIUS, CORNER_RADIUS, containerPaint)

        // 2. Header Banner Gradient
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
            intColor(0xFF2E7D32), intColor(0xFF1B5E20), Shader.TileMode.CLAMP,
        )

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = headerGradient
        }
        canvas.drawPath(headerPath, headerPaint)

        // Brand Name in Header
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFFFFFFF)
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("🧊✨ $brandName", cardMargin + PADDING, cardMargin + 120f, brandPaint)

        var currentY = cardMargin + headerHeight + PADDING

        // 3. Recipe Title
        canvas.save()
        canvas.translate(cardMargin + PADDING, currentY)
        titleLayout.draw(canvas)
        canvas.restore()
        currentY += titleLayout.height + 32f

        // 4. Info Pills (Servings, Time, Cuisine)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFF3EDF7)
        }
        val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF49454F)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val pills = mutableListOf("⏱️ $timeText", "🍽️ $servingsText")
        val cuisine = recipe.cuisine
        if (!cuisine.isNullOrBlank()) pills.add("🍳 $cuisine")

        var pillX = cardMargin + PADDING
        pills.forEach { pillText ->
            val pillWidth = pillTextPaint.measureText(pillText) + 40f
            val pillRect = RectF(pillX, currentY, pillX + pillWidth, currentY + 60f)
            canvas.drawRoundRect(pillRect, 30f, 30f, pillPaint)
            canvas.drawText(pillText, pillX + 20f, currentY + 41f, pillTextPaint)
            pillX += pillWidth + 16f
        }

        currentY += 92f

        // 5. Divider Line
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFFE7E0EC)
            strokeWidth = 2f
        }
        canvas.drawLine(cardMargin + PADDING, currentY, CARD_WIDTH - cardMargin - PADDING, currentY, dividerPaint)
        currentY += 40f

        // 6. Ingredients Section
        canvas.drawText("🥗 $usedHeader", cardMargin + PADDING, currentY + 36f, sectionPaint)
        currentY += 60f

        val bulletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF2E7D32)
        }
        val ingredientTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF1C1B1F)
            textSize = 34f
        }

        recipe.usedIngredients.take(4).forEach { ing ->
            canvas.drawCircle(cardMargin + PADDING + 12f, currentY + 18f, 8f, bulletPaint)
            canvas.drawText(formatIngredient(ing), cardMargin + PADDING + 36f, currentY + 28f, ingredientTextPaint)
            currentY += 50f
        }

        if (recipe.missingIngredients.isNotEmpty()) {
            val missingBulletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = intColor(0xFFB3261E)
            }
            recipe.missingIngredients.take(2).forEach { ing ->
                canvas.drawCircle(cardMargin + PADDING + 12f, currentY + 18f, 8f, missingBulletPaint)
                canvas.drawText("${ing.name} (${resources.getString(R.string.pantry_expiry_soon)})", cardMargin + PADDING + 36f, currentY + 28f, ingredientTextPaint)
                currentY += 50f
            }
        }

        val remainingCount = allIngredients.size - (recipe.usedIngredients.take(4).size + recipe.missingIngredients.take(2).size)
        if (remainingCount > 0) {
            val moreText = resources.getString(R.string.card_more_ingredients, remainingCount)
            val morePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = intColor(0xFF79747E)
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            canvas.drawText(moreText, cardMargin + PADDING + 36f, currentY + 24f, morePaint)
            currentY += 52f
        }

        currentY += 24f
        canvas.drawLine(cardMargin + PADDING, currentY, CARD_WIDTH - cardMargin - PADDING, currentY, dividerPaint)
        currentY += 40f

        // 7. Recipe Steps Preview
        canvas.drawText("📝 $stepsHeader", cardMargin + PADDING, currentY + 36f, sectionPaint)
        currentY += 60f

        displayedSteps.forEach { step ->
            val stepText = "${step.order}. ${step.text}"
            val stepLayout = StaticLayout.Builder.obtain(stepText, 0, stepText.length, stepPaint, contentWidth.toInt())
                .setMaxLines(2)
                .build()

            canvas.save()
            canvas.translate(cardMargin + PADDING, currentY)
            stepLayout.draw(canvas)
            canvas.restore()
            currentY += stepLayout.height + 20f
        }

        // 8. Card Footer
        val footerY = cardHeight - cardMargin - 40f
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = intColor(0xFF79747E)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        canvas.drawText(tagline, cardMargin + PADDING, footerY, footerPaint)

        return bitmap
    }

    private fun formatIngredient(ing: RecipeIngredient): String {
        val qty = ing.quantity?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: ""
        return if (qty.isNotBlank()) "${ing.name} — $qty" else ing.name
    }

    private fun intColor(colorLong: Long): Int = colorLong.toInt()
}
