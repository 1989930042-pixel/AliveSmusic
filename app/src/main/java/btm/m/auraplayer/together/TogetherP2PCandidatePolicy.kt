// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

/**
 * 跨网直连的候选地址策略：双方只交换一次文本，没有 Trickle ICE 和 TURN。
 *
 * 互联的关键是双向都要有可用的候选：
 * - 公网 srflx / relay / prflx 候选排在前面，跨网连接优先尝试它们；
 * - 保留真实的局域网 host 候选（192.168/10/172.16-31 等），既方便同 Wi-Fi 直连，
 *   也能在 STUN 不可达时作兜底；不能像旧版那样只要存在外网候选就把 host 全删掉；
 * - 只剔除确定不可用的 host 候选：.local mDNS、回环、链路本地（169.254/fe80）、
 *   未指定地址、组播地址。这些地址跨网不可达，留在信号里只会浪费 ICE 检查预算。
 */
internal object TogetherP2PCandidatePolicy {
    fun isExternallyReachable(encoded: String): Boolean {
        return when (candidateType(encoded)) {
            "srflx", "relay", "prflx" -> true
            else -> false
        }
    }

    fun isPrivateOrLocalHost(encoded: String): Boolean {
        if (candidateType(encoded) != "host") return false
        val address = candidateAddress(encoded) ?: return false
        return isPrivateOrLocalAddress(address)
    }

    fun isUnusableHostCandidate(encoded: String): Boolean {
        if (candidateType(encoded) != "host") return false
        val address = candidateAddress(encoded) ?: return true
        return isUnusableHostAddress(address)
    }

    fun selectForSignal(candidates: List<String>): List<String> {
        if (candidates.isEmpty()) return emptyList()
        val usable = candidates.filterNot(::isUnusableHostCandidate)
        val chosen = usable.ifEmpty { candidates }
        // 外网候选最先加入，其次是公网 host，最后才是私网 host；旧版接收端按顺序
        // addIceCandidate 时也能先把有效跨网检查发出去。
        return chosen.distinct().sortedBy(::rank)
    }

    private fun rank(encoded: String): Int = when {
        isExternallyReachable(encoded) -> 0
        isPrivateOrLocalHost(encoded) -> 2
        else -> 1
    }

    private fun isUnusableHostAddress(raw: String): Boolean {
        val address = raw.trim().lowercase()
        if (address.isEmpty() || address.endsWith(".local")) return true
        if (!address.contains(':')) {
            val octets = address.split('.').mapNotNull { it.toIntOrNull() }
            if (octets.size != 4 || octets.any { it !in 0..255 }) return true
            val a = octets[0]
            val b = octets[1]
            return when {
                a == 0 || a == 127 -> true
                a == 169 && b == 254 -> true
                a >= 224 -> true
                else -> false
            }
        }
        if (address == "::" || address == "::1") return true
        if (address.startsWith("fe8") || address.startsWith("fe9") ||
            address.startsWith("fea") || address.startsWith("feb")
        ) return true
        if (address.startsWith("::ffff:")) {
            return isUnusableHostAddress(address.removePrefix("::ffff:"))
        }
        return false
    }

    /**
     * 解析 "mid|mline|sdp" 或纯 candidate 行末尾的候选类型。
     */
    internal fun candidateType(encoded: String): String? {
        val tokens = candidateTokens(encoded) ?: return null
        val typIndex = tokens.indexOf("typ")
        if (typIndex < 0 || typIndex + 1 >= tokens.size) return null
        return tokens[typIndex + 1].lowercase()
    }

    internal fun candidateAddress(encoded: String): String? {
        val tokens = candidateTokens(encoded) ?: return null
        val typIndex = tokens.indexOf("typ")
        if (typIndex < 2) return null
        return tokens[typIndex - 2]
    }

    private fun candidateTokens(encoded: String): List<String>? {
        val parts = encoded.split('|', limit = 3)
        val candidate = if (parts.size == 3) parts[2] else encoded
        if (candidate.isBlank()) return null
        return candidate.trim().split(Regex("\\s+"))
    }

    internal fun isPrivateOrLocalAddress(raw: String): Boolean {
        val address = raw.trim().lowercase()
        if (address.isEmpty()) return true
        if (address.endsWith(".local")) return true
        if (address.contains(':')) {
            // IPv6：链路本地 fe80::/10、唯一本地 fc00::/7、回环/未指定地址均无法跨网直连。
            if (address == "::" || address == "::1") return true
            if (address.startsWith("fe8") || address.startsWith("fe9") ||
                address.startsWith("fea") || address.startsWith("feb") ||
                address.startsWith("fc") || address.startsWith("fd")
            ) return true
            if (address.startsWith("::ffff:")) {
                return isPrivateOrLocalIpv4(address.removePrefix("::ffff:"))
            }
            return false
        }
        return isPrivateOrLocalIpv4(address)
    }

    private fun isPrivateOrLocalIpv4(address: String): Boolean {
        val octets = address.split('.').mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 0 || a == 10 || a == 127 -> true
            a == 169 && b == 254 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            a == 100 && b in 64..127 -> true
            a >= 224 -> true
            else -> false
        }
    }
}