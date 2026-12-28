package com.keendult.pour.test.scale

import android.content.Context
import android.location.LocationManager
import android.os.Build

/** 안드로이드 11까지는 권한이 있어도 폰의 위치가 꺼져 있으면 블루투스 찾기에 아무것도 안 보임. 12부터는 상관없음 */
fun Context.placeOff() = Build.VERSION.SDK_INT < 31 && getSystemService(LocationManager::class.java)?.isLocationEnabled == false
