package com.steady.focus

import android.app.Application
import com.steady.focus.feature.study.StudyTubeRepository

class SteadyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StudyTubeRepository.ensureInitialized()
    }
}
