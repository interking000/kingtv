package com.kingtv.app.di

import android.content.Context
import com.kingtv.app.BuildConfig
import com.kingtv.app.data.TokenManager
import com.kingtv.app.data.api.AuthInterceptor
import com.kingtv.app.data.api.BaseUrlInterceptor
import com.kingtv.app.data.api.UnauthorizedInterceptor
import com.kingtv.app.data.api.KingTVApi
import com.kingtv.app.data.api.SessionCookieJar
import com.kingtv.app.data.api.TokenAuthenticator
import com.kingtv.app.ui.components.ViewModePreferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTokenManager(@ApplicationContext context: Context): TokenManager {
        return TokenManager(context)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        baseUrlInterceptor: BaseUrlInterceptor,
        unauthorizedInterceptor: UnauthorizedInterceptor,
        cookieJar: SessionCookieJar,
        tokenAuthenticator: TokenAuthenticator
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // Only log request/response body in debug builds; use NONE level in release
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        return OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .authenticator(tokenAuthenticator)
            .addInterceptor(baseUrlInterceptor)
            .addInterceptor(authInterceptor)
            .addInterceptor(unauthorizedInterceptor) // catches 401 mid-session
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl("http://localhost/api/") // Placeholder, replaced by BaseUrlInterceptor
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideKingTVApi(retrofit: Retrofit): KingTVApi {
        return retrofit.create(KingTVApi::class.java)
    }

    @Provides
    @Singleton
    fun provideViewModePreferences(@ApplicationContext context: Context): ViewModePreferences {
        return ViewModePreferences(context)
    }
}
