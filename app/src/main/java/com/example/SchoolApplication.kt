package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.FirestoreMediaFetcher

class SchoolApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(FirestoreMediaFetcher.Factory(this@SchoolApplication))
            }
            .crossfade(false)
            .build()
}
