package com.pheremsicario.apexrgs.app.shared.input.inputclass

import com.pheremsicario.apexrgs.app.shared.input.InputKey

object InputClassUnknown : InputClass {
    override fun getInputKeys(): Set<InputKey> {
        return emptySet()
    }

    override fun getAxesMap(): Map<Int, Int> {
        return emptyMap()
    }
}
