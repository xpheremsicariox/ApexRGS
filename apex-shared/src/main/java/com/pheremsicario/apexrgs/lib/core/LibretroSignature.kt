package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

internal const val ARMSX2_CORE = "armsx2_libretro_android.so"

// Android RACSIG01, documented in libretro/RetroArch tools/core_sign.py.
// Production key d28989b6af403a92 from core_signing_keys.h at 3590dfa7152e1fd2366d3ddd5afacb36f5e3c7a1.
internal class LibretroSignature private constructor(private val bytes: ByteArray) {
    val timestamp = ByteBuffer.wrap(bytes, 16, 8).long
    val sha256 = bytes.copyOfRange(24, 56).toHexString()

    // Write the proof before switching binaries. A failed update cannot overwrite the old proof.
    fun persist(directory: File) {
        val temp = File.createTempFile("proof-", ".part", directory)
        try {
            temp.outputStream().use {
                it.write(bytes)
                it.fd.sync()
            }
            if (!temp.renameTo(File(directory, "$sha256.sig"))) throw java.io.IOException("Cannot save engine proof")
        } finally {
            temp.delete()
        }
    }

    companion object {
        private const val KEY =
            "3059301306072a8648ce3d020106082a8648ce3d030107034200" +
                "04f534748b009c942ec76a9ada57866b03c4768aaabeb6c29de039bd12c4405c15" +
                "64454a94b2fbe94fe8ae48606a629961360508d0b87b37e8c7d3343c6ea15e2b"
        private const val MIN_BUILD_TIME = 1798697244L // d248e5ad, the newest pinned Android build
        private const val SIGNED_LENGTH = 57 + ARMSX2_CORE.length

        fun read(input: InputStream): LibretroSignature {
            val bytes = ByteArray(SIGNED_LENGTH + 64)
            try {
                DataInputStream(input).readFully(bytes)
                if (input.read() != -1 ||
                    bytes.copyOfRange(0, 8).toString(Charsets.US_ASCII) != "RACSIG01" ||
                    bytes.copyOfRange(8, 16).toHexString() != "d28989b6af403a92" ||
                    bytes[56].toInt() != ARMSX2_CORE.length ||
                    bytes.copyOfRange(57, SIGNED_LENGTH).toString(Charsets.US_ASCII) != ARMSX2_CORE
                ) {
                    throw Ps2Engine.WrongVersion()
                }

                val spki = KEY.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
                val verifier = Signature.getInstance("SHA256withECDSA")
                verifier.initVerify(key)
                verifier.update(bytes, 0, SIGNED_LENGTH)
                // RACSIG01 stores fixed-width r || s. Android's ECDSA provider accepts ASN.1 DER.
                val integers = integer(bytes, SIGNED_LENGTH) + integer(bytes, SIGNED_LENGTH + 32)
                val proof = LibretroSignature(bytes)
                if (proof.timestamp < MIN_BUILD_TIME ||
                    !verifier.verify(byteArrayOf(0x30, integers.size.toByte()) + integers)
                ) {
                    throw Ps2Engine.WrongVersion()
                }
                return proof
            } catch (_: EOFException) {
                throw Ps2Engine.WrongVersion()
            } catch (_: GeneralSecurityException) {
                throw Ps2Engine.WrongVersion()
            }
        }

        private fun integer(
            bytes: ByteArray,
            offset: Int,
        ): ByteArray {
            val value = BigInteger(1, bytes.copyOfRange(offset, offset + 32)).toByteArray()
            return byteArrayOf(2, value.size.toByte()) + value
        }
    }
}
