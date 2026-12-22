// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket

import android.app.Application
import io.github.fourteevee.blanket.audio.MixEngine
import io.github.fourteevee.blanket.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BlanketApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: Store
        private set
    lateinit var engine: MixEngine
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this, scope)
        engine = MixEngine(this, store, scope)
    }
}
