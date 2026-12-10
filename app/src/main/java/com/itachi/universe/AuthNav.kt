package com.itachi.universe

import android.content.Intent

fun BaseActivity.goHome() {
    val i = Intent(this, HomeActivity::class.java)
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    startActivity(i)
    finish()
}
