package id.sekat.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Defaults to Indonesian on first run, including devices with another system locale.
internal var english by mutableStateOf(false)
internal fun tr(indonesian: String, translation: String): String =
    if (english) translation else indonesian
