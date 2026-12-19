package com.okezuka.reader

import android.app.Application
import com.okezuka.reader.data.Repo
import com.okezuka.reader.translate.Speech
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Speech.init(this)
        PDFBoxResourceLoader.init(this)
    }
}
