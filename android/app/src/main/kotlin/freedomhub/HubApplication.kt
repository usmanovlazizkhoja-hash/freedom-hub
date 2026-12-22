package freedomhub

import android.app.Application
import freedomhub.core.Connection

class HubApplication : Application() {
    /** Lives as long as the process, and so does its route. */
    val connection by lazy { Connection(this) }
}
