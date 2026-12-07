package com.example.data

import android.content.Context
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import okio.Buffer

class FirestoreMediaFetcher(
    private val context: Context,
    private val mediaId: String
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val db = SchoolFirestoreProvider.getDatabase(context)
        val (bytes, meta) = FirestoreMediaStore.fetchMediaBytes(db, mediaId)
        val buffer = Buffer().write(bytes)
        return SourceResult(
            source = ImageSource(buffer, context),
            mimeType = meta.mimeType,
            dataSource = DataSource.NETWORK
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        private val appContext = context.applicationContext

        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!data.toString().startsWith(FirestoreMediaStore.SCHEME_PREFIX)) return null
            val mediaId = FirestoreMediaStore.extractMediaId(data.toString()) ?: return null
            return FirestoreMediaFetcher(appContext, mediaId)
        }
    }
}
