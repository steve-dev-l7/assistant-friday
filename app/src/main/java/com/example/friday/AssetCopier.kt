package com.example.friday

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/** assets folder ah filesDir ku oru thadavai copy pannum (Vosk models ku, StorageService/uuid vendaam). */
object AssetCopier {

    fun ensure(ctx: Context, assetPath: String, target: File) {
        val marker = File(target, ".copied")
        if (marker.exists()) return
        target.deleteRecursively()
        copy(ctx, assetPath, target)
        marker.writeText("ok")
    }

    private fun copy(ctx: Context, assetPath: String, dest: File) {
        val children = ctx.assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {                       // file
            dest.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
        } else {                                        // folder
            dest.mkdirs()
            for (name in children) copy(ctx, "$assetPath/$name", File(dest, name))
        }
    }
}