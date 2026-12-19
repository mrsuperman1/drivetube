package com.mrphuc.drivetube

import android.app.Application
import com.mrphuc.drivetube.data.Library
import com.mrphuc.drivetube.data.NewPipeDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Library.init(this)
        // Vietnamese results / suggestions, same as YouTube shows in VN.
        NewPipe.init(NewPipeDownloader, Localization("vi", "VN"), ContentCountry("VN"))
    }
}
