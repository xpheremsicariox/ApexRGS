package com.swordfish.lemuroid.lib.library

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

internal object GameCubeDisc {
    fun matches(input: InputStream): Boolean =
        DataInputStream(input).use {
            try {
                it.readFully(ByteArray(0x1c))
                it.readInt() == 0xc2339f3d.toInt()
            } catch (_: EOFException) {
                false
            }
        }
}
