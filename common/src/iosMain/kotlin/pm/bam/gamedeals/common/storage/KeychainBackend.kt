@file:OptIn(ExperimentalForeignApi::class)

package pm.bam.gamedeals.common.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreate
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecDuplicateItem
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import pm.bam.gamedeals.common.exceptions.StorageUnavailableException

/**
 * A [KeyValueBackend] backed by the iOS Keychain (generic-password items scoped by [service]) — the
 * secure store for secrets like the ITAD auth token (#239), mirroring the Android Keystore-encrypted
 * backend. The Keychain encrypts items at rest under the device's hardware key. Items are marked
 * `AfterFirstUnlockThisDeviceOnly` so they survive backgrounding but never sync off-device.
 *
 * Only `errSecItemNotFound` reads as absent. Any other failure (e.g. `errSecInteractionNotAllowed` before first
 * unlock) throws [StorageUnavailableException], so a token that can't be read yet is never taken for a signed-out user.
 * A write updates the item in place, so a failed write leaves the previous value intact.
 */
@OptIn(BetaInteropApi::class)
internal class KeychainBackend(
    private val service: String,
) : KeyValueBackend {

    override fun readString(key: String): String? = withItem(key) { item ->
        val out = alloc<CFTypeRefVar>()
        val status = withQuery(item + listOf(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne)) { SecItemCopyMatching(it, out.ptr) }
        when (status) {
            errSecSuccess -> (CFBridgingRelease(out.value) as? NSData)?.let { NSString.create(it, NSUTF8StringEncoding) as String? }
            errSecItemNotFound -> null
            else -> throw StorageUnavailableException(key, "Keychain status $status")
        }
    }

    override fun writeString(key: String, value: String): Boolean = withItem(key) { item ->
        val dataRef = CFBridgingRetain(value.encodeToByteArray().toNSData())
        try {
            val attributes = listOf(kSecValueData to dataRef, kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            when (update(item, attributes)) {
                errSecSuccess -> true
                errSecItemNotFound -> when (withQuery(item + attributes) { SecItemAdd(it, null) }) {
                    errSecSuccess -> true
                    // Another writer added it between our update and add: ours is the newer value.
                    errSecDuplicateItem -> update(item, attributes) == errSecSuccess
                    else -> false
                }
                else -> false
            }
        } finally {
            CFBridgingRelease(dataRef)
        }
    }

    override fun contains(key: String): Boolean = withItem(key) { item ->
        when (val status = withQuery(item + listOf(kSecMatchLimit to kSecMatchLimitOne)) { SecItemCopyMatching(it, null) }) {
            errSecSuccess -> true
            errSecItemNotFound -> false
            else -> throw StorageUnavailableException(key, "Keychain status $status")
        }
    }

    override fun remove(key: String): Boolean = withItem(key) { item ->
        val status = withQuery(item) { SecItemDelete(it) }
        status == errSecSuccess || status == errSecItemNotFound
    }

    private fun MemScope.update(item: List<CfPair>, attributes: List<CfPair>): Int =
        withQuery(item) { query -> withQuery(attributes) { SecItemUpdate(query, it) } }

    /** Runs [block] with the attributes that identify [key]'s item, releasing the bridged strings afterwards. */
    private inline fun <T> withItem(key: String, block: MemScope.(item: List<CfPair>) -> T): T = memScoped {
        val serviceRef = CFBridgingRetain(service)
        val accountRef = CFBridgingRetain(key)
        try {
            block(listOf(kSecClass to kSecClassGenericPassword, kSecAttrService to serviceRef, kSecAttrAccount to accountRef))
        } finally {
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
        }
    }

    private inline fun <T> MemScope.withQuery(pairs: List<CfPair>, block: (CFDictionaryRef?) -> T): T {
        val query = cfDictionaryOf(pairs)
        try {
            return block(query)
        } finally {
            CFRelease(query)
        }
    }

    private fun ByteArray.toNSData(): NSData =
        if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

    /** Builds a (CoreFoundation, +1 retained) query dictionary from CF key/value pairs. */
    private fun MemScope.cfDictionaryOf(pairs: List<CfPair>): CFDictionaryRef? {
        val count = pairs.size
        val keys = allocArray<COpaquePointerVar>(count)
        val values = allocArray<COpaquePointerVar>(count)
        pairs.forEachIndexed { index, pair ->
            // Indexed-set has no candidate for an opaque-pointer array, so write through each slot's var.
            (keys + index)!!.pointed.value = pair.first
            (values + index)!!.pointed.value = pair.second
        }
        return CFDictionaryCreate(
            kCFAllocatorDefault,
            keys,
            values,
            count.convert(),
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        )
    }
}

private typealias CfPair = Pair<CFStringRef?, CFTypeRef?>
