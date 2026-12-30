package com.lyldz.cuha.core

import java.math.BigInteger

object Version {

    private data class ParsedSemVer(
        val core: List<BigInteger>,
        val prerelease: List<String>?
    )

    fun parseSemVer(raw: String): List<BigInteger> {
        return parse(raw).core
    }

    private fun parse(raw: String): ParsedSemVer {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val withoutBuild = cleaned.substringBefore('+')
        val corePart = withoutBuild.substringBefore('-')
        val prereleasePart = withoutBuild.substringAfter('-', missingDelimiterValue = "")
        val core = corePart.split('.').map { segment ->
            segment.toBigIntegerOrNull() ?: BigInteger.ZERO
        }
        val prerelease = if (withoutBuild.contains('-') && prereleasePart.isNotEmpty()) {
            prereleasePart.split('.')
        } else {
            null
        }
        return ParsedSemVer(core, prerelease)
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate)
        val b = parse(current)
        val len = maxOf(a.core.size, b.core.size)
        for (i in 0 until len) {
            val av = a.core.getOrElse(i) { BigInteger.ZERO }
            val bv = b.core.getOrElse(i) { BigInteger.ZERO }
            val cmp = av.compareTo(bv)
            if (cmp != 0) return cmp > 0
        }
        // Build metadata yok sayılır; eşit core'da stable > prerelease.
        val aPre = a.prerelease
        val bPre = b.prerelease
        if (aPre == null && bPre == null) return false
        if (aPre == null) return true
        if (bPre == null) return false
        val preLen = maxOf(aPre.size, bPre.size)
        for (i in 0 until preLen) {
            val ai = aPre.getOrNull(i) ?: return false
            val bi = bPre.getOrNull(i) ?: return true
            val aNum = ai.toBigIntegerOrNull()
            val bNum = bi.toBigIntegerOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // sayısal identifier < alfanümerik
                bNum != null -> 1
                else -> ai.compareTo(bi)
            }
            if (cmp != 0) return cmp > 0
        }
        return false
    }
}
