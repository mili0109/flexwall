package com.flexwall

import android.app.Application
import android.util.Log
import com.flexwall.domain.repository.LibraryRepository
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class FlexwallApp : Application() {
    // Diferido: el proceso también arranca con el sistema para mostrar el fondo y no debe crear Room ni red en el hilo principal.
    @Inject lateinit var library: Lazy<LibraryRepository>

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                library.get().seedBundled()
            } catch (e: Exception) {
                // La biblioteca funciona igual sin los fondos incluidos; se reintenta al próximo arranque.
                Log.e("FlexwallApp", "No se pudieron cargar los fondos incluidos", e)
            }
        }
    }
}
