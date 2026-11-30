package com.listamia.app.ui.today

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

internal object GalleryPicker {
    @Suppress("DEPRECATION")
    fun installedGallery(context: Context): Intent? {
        val pm = context.packageManager
        val defaultGallery = pm.resolveActivity(
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        val imagePick = Intent(Intent.ACTION_PICK).setType("image/*")
        val collectionPick = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        val candidates = listOf(imagePick, collectionPick).flatMap { request ->
            pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).mapNotNull { result ->
                val activity = result.activityInfo
                val systemApp = activity.applicationInfo.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if (!activity.exported || !systemApp) null else
                    Intent(request).setClassName(activity.packageName, activity.name)
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        return candidates.firstOrNull { it.component?.packageName == defaultGallery } ?: candidates.firstOrNull()
    }

    fun systemPicker(context: Context): Intent = ActivityResultContracts.PickMultipleVisualMedia()
        .createIntent(context, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    fun selectedPhotos(resultCode: Int, data: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || data == null) return emptyList()
        val photos = linkedSetOf<Uri>()
        data.data?.let(photos::add)
        data.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(photos::add)
        }
        return photos.filter { it.scheme == "content" }
    }
}
