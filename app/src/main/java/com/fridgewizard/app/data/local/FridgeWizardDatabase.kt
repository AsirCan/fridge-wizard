package com.fridgewizard.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [SavedRecipeEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FridgeWizardDatabase : RoomDatabase() {
    abstract fun savedRecipeDao(): SavedRecipeDao

    companion object {
        const val NAME = "fridge_wizard.db"
    }
}
