package com.camfbt.app

import android.app.Application
import com.camfbt.app.service.TrackingEngine

/** Classe do aplicativo: prepara o motor de rastreamento uma vez, quando o app abre. */
class CamFbtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TrackingEngine.init(this)
    }
}
