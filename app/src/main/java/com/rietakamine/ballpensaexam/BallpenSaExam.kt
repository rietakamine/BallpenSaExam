package com.rietakamine.ballpensaexam

import android.app.Application
import org.opencv.android.OpenCVLoader

class BallpenSaExam : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        check(OpenCVLoader.initLocal()) { "OpenCV failed to load" }
        container = AppContainer(this)
        container.syncCoordinator.start() // does nothing until someone signs in and turns auto-sync on
    }
}