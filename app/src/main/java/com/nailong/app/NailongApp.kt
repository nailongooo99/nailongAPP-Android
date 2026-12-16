package com.nailong.app
import android.app.Application
import com.nailong.app.data.Repository
import com.nailong.app.data.Files
class NailongApp:Application(){
    val repo by lazy { Repository(this) }
    val files by lazy { Files(this) }
    override fun onCreate(){super.onCreate();SystemLinks.channels(this)}
}
