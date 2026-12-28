package com.flexwall.di

import android.content.Context
import androidx.room.Room
import com.flexwall.data.database.FlexwallDatabase
import com.flexwall.data.datastore.SettingsRepositoryImpl
import com.flexwall.data.remote.CatalogApi
import com.flexwall.data.remote.CatalogRepositoryImpl
import com.flexwall.data.repository.LibraryRepositoryImpl
import com.flexwall.domain.repository.CatalogRepository
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun library(impl: LibraryRepositoryImpl): LibraryRepository
    @Binds abstract fun catalog(impl: CatalogRepositoryImpl): CatalogRepository
    @Binds abstract fun settings(impl: SettingsRepositoryImpl): SettingsRepository
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): FlexwallDatabase =
        Room.databaseBuilder(context, FlexwallDatabase::class.java, "flexwall.db").build()

    @Provides fun libraryDao(db: FlexwallDatabase) = db.library()

    @Provides @Singleton
    fun json() = Json { ignoreUnknownKeys = true }

    @Provides @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(10))
        .readTimeout(Duration.ofSeconds(30))
        .build()

    @Provides @Singleton
    fun catalogApi(client: OkHttpClient, json: Json): CatalogApi = Retrofit.Builder()
        .baseUrl("https://localhost/") // Retrofit la exige; cada llamada usa la URL completa de Ajustes.
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(CatalogApi::class.java)
}
