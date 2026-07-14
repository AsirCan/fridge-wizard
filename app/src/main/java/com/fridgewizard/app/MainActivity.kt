package com.fridgewizard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.presentation.recipes.RecipesAction
import com.fridgewizard.app.presentation.recipes.RecipesUiState
import com.fridgewizard.app.presentation.recipes.RecipesViewModel
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FridgeWizardApp()
        }
    }
}

@Composable
fun FridgeWizardApp(viewModel: RecipesViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FridgeWizardTheme {
        RecipesSampleScreen(
            state = state,
            onGenerateClick = { viewModel.onAction(RecipesAction.GenerateSampleRecipe) },
        )
    }
}

/**
 * Faz 2 dikey dilim demo ekranı: loading/content/error durumlarını gösterir.
 * Nihai ekran tasarımı Faz 5'te proje sahibi onayıyla yapılacaktır.
 */
@Composable
fun RecipesSampleScreen(
    state: RecipesUiState,
    onGenerateClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(R.string.sample_slice_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Button(
                onClick = onGenerateClick,
                enabled = !state.isLoading,
                modifier = Modifier.testTag("generate_button"),
            ) {
                Text(text = stringResource(R.string.sample_recipe_button))
            }

            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.testTag("loading_indicator"))
                Text(text = stringResource(R.string.sample_recipe_loading))
            }

            state.error?.let { error ->
                Text(
                    text = stringResource(error.toMessageRes()),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("error_text"),
                )
            }

            state.recipe?.let { recipe ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipe_content"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = recipe.description,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.sample_recipe_servings, recipe.servings),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.sample_recipe_total_time, recipe.totalTimeMinutes),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    recipe.steps.forEach { step ->
                        Text(
                            text = "${step.order}. ${step.text}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecipesSampleScreenPreview() {
    FridgeWizardTheme {
        RecipesSampleScreen(
            state = RecipesUiState(),
            onGenerateClick = {},
        )
    }
}
