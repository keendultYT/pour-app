package com.keendult.pour.test

import android.app.Application
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.scale.ScaleLink

class PourApp : Application() {
    val scale by lazy { ScaleLink(this) }
    val records by lazy { Records(this) }
    val backup by lazy { Backup(this, records) }
}
