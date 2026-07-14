package com.fridgewizard.app.di

import com.fridgewizard.app.core.common.DefaultDispatcherProvider
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.domain.repository.RecipeRepository
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import com.fridgewizard.app.presentation.common.DeviceRecipeLanguageProvider
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Uygulama geneli bağımlılıklar. Domain sınıfları framework
 * bağımsız kaldığı için use-case'ler @Inject yerine @Provides ile kurulur.
 *
 * RecipeRepository şimdilik deterministik fake'e bağlıdır (ADR-0002);
 * Faz 4'te RemoteRecipeRepository'ye geçilecektir.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideRecipeRepository(): RecipeRepository = FakeRecipeRepository()

    @Provides
    fun provideGenerateRecipeUseCase(repository: RecipeRepository): GenerateRecipeUseCase =
        GenerateRecipeUseCase(repository)

    @Provides
    fun provideRecipeLanguageProvider(impl: DeviceRecipeLanguageProvider): RecipeLanguageProvider = impl
}
