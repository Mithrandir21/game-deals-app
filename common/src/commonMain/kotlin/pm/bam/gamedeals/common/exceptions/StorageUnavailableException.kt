package pm.bam.gamedeals.common.exceptions

/** The store couldn't be read right now (e.g. the iOS Keychain before first unlock), as opposed to holding nothing for the key. */
class StorageUnavailableException(dataKey: String, reason: String) : Exception("Storage unavailable for key: $dataKey ($reason)")
