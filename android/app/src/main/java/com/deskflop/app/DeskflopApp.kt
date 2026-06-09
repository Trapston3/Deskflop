package com.deskflop.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Deskflop Application class.
 *
 * Annotated with [HiltAndroidApp] to trigger Hilt's code generation
 * and serve as the application-level dependency container.
 */
@HiltAndroidApp
class DeskflopApp : Application()
