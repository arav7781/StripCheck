package com.stripcheck.app

import android.app.Application
import com.stripcheck.app.data.alerts.AlertUpdateWorker
import com.stripcheck.app.data.db.Member
import kotlinx.coroutines.launch

class StripCheckApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch {
            container.alerts.ensureSeeded()
            val cabinet = container.db.cabinet()
            if (cabinet.membersNow().isEmpty()) cabinet.insertMember(Member(name = "", relation = Member.SELF))
        }
        container.scope.launch { container.photos.checkVisionModel() }
        container.scope.launch { container.notifier.createChannel() }
        container.scope.launch { AlertUpdateWorker.schedule(this@StripCheckApp, container.settings.current().watch) }
    }
}
