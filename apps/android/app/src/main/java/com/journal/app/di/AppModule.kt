package com.journal.app.di

import android.content.Context
import androidx.room.Room
import com.journal.app.data.local.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true; encodeDefaults = true }

    @Provides @Singleton
    fun http(): HttpClient = HttpClient(OkHttp) {
        install(HttpTimeout) { requestTimeoutMillis = 90_000; connectTimeoutMillis = 15_000; socketTimeoutMillis = 90_000 }
        expectSuccess = false
    }

    @Provides @Singleton
    fun db(@ApplicationContext ctx: Context): AppDatabase = Room.databaseBuilder(ctx, AppDatabase::class.java, "journal.db").fallbackToDestructiveMigrationOnDowngrade().build()
}
