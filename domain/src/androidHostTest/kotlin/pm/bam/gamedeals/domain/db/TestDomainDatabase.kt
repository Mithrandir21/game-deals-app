package pm.bam.gamedeals.domain.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.common.serializer.Serializer
import pm.bam.gamedeals.domain.utils.GiveawayPlatformsConverter
import pm.bam.gamedeals.domain.utils.LocalDatetimeConverter
import pm.bam.gamedeals.domain.utils.StoreImagesConverter

/**
 * The app's real database, in memory, on the bundled SQLite driver, so host tests run the actual queries rather than
 * fake DAOs. Built with the same type converters as the app's (DomainModule). An in-memory database never touches the
 * context, so a relaxed mock stands in for it.
 */
internal fun testDomainDatabase(): DomainDatabase =
    Room.inMemoryDatabaseBuilder<DomainDatabase>(mockk<Context>(relaxed = true))
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addTypeConverter(StoreImagesConverter(JsonSerializer))
        .addTypeConverter(GiveawayPlatformsConverter())
        .addTypeConverter(LocalDatetimeConverter())
        .build()

private object JsonSerializer : Serializer {
    private val json = Json { ignoreUnknownKeys = true }

    override fun <T : Any> serialize(deserialized: T, serializationStrategy: SerializationStrategy<T>): String =
        json.encodeToString(serializationStrategy, deserialized)

    override fun <T : Any> deserialize(serialized: String, deserializationStrategy: DeserializationStrategy<T>): T =
        json.decodeFromString(deserializationStrategy, serialized)
}
