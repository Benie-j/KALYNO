package ci.kalyno.app

import android.app.Application
import ci.kalyno.app.data.auth.AuthHeader

class KalynoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AuthHeader.init(this)
    }
}
