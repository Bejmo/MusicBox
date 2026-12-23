package com.musicbox.app

import android.app.Application

class MusicBoxApplication : Application() {
    val container by lazy { AppContainer(this) }
}
