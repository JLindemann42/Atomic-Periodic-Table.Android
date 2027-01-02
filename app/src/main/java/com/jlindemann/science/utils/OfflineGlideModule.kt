@file:Suppress("DEPRECATION")

package com.jlindemann.science.utils

import android.content.Context
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.Priority
import com.bumptech.glide.Registry
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.ModelCache
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.load.model.stream.HttpGlideUrlLoader
import com.bumptech.glide.module.GlideModule
import java.io.IOException
import java.io.InputStream

/**
 * Keeps every picture Glide loads off the network in offline mode.
 *
 * Glide looks in its caches before it fetches, so a picture that was seen before still shows, and any
 * other fails at once, as it would without a connection. Declared in the manifest, since the project
 * has no annotation processor to find an AppGlideModule with.
 */
class OfflineGlideModule : GlideModule {

    override fun applyOptions(context: Context, builder: GlideBuilder) = Unit

    override fun registerComponents(context: Context, glide: Glide, registry: Registry) {
        registry.replace(GlideUrl::class.java, InputStream::class.java, Factory())
    }

    private class Factory : ModelLoaderFactory<GlideUrl, InputStream> {
        private val addresses = ModelCache<GlideUrl, GlideUrl>(500)

        override fun build(multiFactory: MultiModelLoaderFactory): ModelLoader<GlideUrl, InputStream> =
            Loader(HttpGlideUrlLoader(addresses))

        override fun teardown() = Unit
    }

    private class Loader(private val http: ModelLoader<GlideUrl, InputStream>) : ModelLoader<GlideUrl, InputStream> {
        override fun handles(model: GlideUrl): Boolean = http.handles(model)

        override fun buildLoadData(model: GlideUrl, width: Int, height: Int, options: Options): ModelLoader.LoadData<InputStream>? =
            http.buildLoadData(model, width, height, options)?.let {
                ModelLoader.LoadData(it.sourceKey, it.alternateKeys, Fetcher(it.fetcher))
            }
    }

    private class Fetcher(private val http: DataFetcher<InputStream>) : DataFetcher<InputStream> by http {
        override fun loadData(priority: Priority, callback: DataFetcher.DataCallback<in InputStream>) {
            if (OfflineMode.isOn) callback.onLoadFailed(IOException("Offline mode is on")) else http.loadData(priority, callback)
        }
    }
}
