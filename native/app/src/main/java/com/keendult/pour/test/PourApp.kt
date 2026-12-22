package com.keendult.pour.test

import android.app.Application
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.scale.ScaleLink

class PourApp : Application() {
    /** 소분 저울이 열려 있음 */
    var portioning = false
    val scale by lazy { ScaleLink(this) }
    val shelf by lazy { Shelf(this) }
    val records by lazy { Records(this) }
    val backup by lazy { Backup(this, records, shelf) }
}
