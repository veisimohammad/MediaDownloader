package com.example.mediadownloader

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class MediaResponse(
    val success: Boolean,
    val title: String?,
    val video_url: String?,
    val audio_url: String?,
    val error: String?
)

interface DownloaderApi {
    @GET("extract")
    suspend fun getMediaLinks(@Query("url") videoUrl: String): Response<MediaResponse>
}

class DownloaderViewModel : ViewModel() {

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("http://localhost:8000/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(DownloaderApi::class.java)

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    private val _downloadStarted = MutableLiveData<Boolean>()
    val downloadStarted: LiveData<Boolean> = _downloadStarted

    private var customFolderUri: Uri? = null

    fun setCustomFolder(uri: Uri) {
        customFolderUri = uri
    }

    fun fetchMedia(context: Context, inputUrl: String, isAudio: Boolean) {
        if (!inputUrl.contains("youtube.com") && !inputUrl.contains("instagram.com")) {
            _errorMessage.value = "Please enter a valid YouTube or Instagram link."
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val response = api.getMediaLinks(inputUrl)
                if (response.isSuccessful && response.body()?.success == true) {
                    val body = response.body()!!
                    val downloadUrl = if (isAudio) body.audio_url else body.video_url

                    downloadUrl?.let {
                        startDownload(context, it, isAudio)
                        _downloadStarted.value = true
                    } ?: run { _errorMessage.value = "Could not find media link." }
                } else {
                    _errorMessage.value = "Failed to fetch media. Check the link."
                }
            } catch (e: Exception) {
                _errorMessage.value = "Network error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun startDownload(context: Context, url: String, isAudio: Boolean) {
        // Safety check: ensure URL is valid
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _errorMessage.value = "Invalid link received from server."
            return
        }

        val fileName = if (isAudio) "audio_${System.currentTimeMillis()}.mp3" else "video_${System.currentTimeMillis()}.mp4"
        val mimeType = if (isAudio) "audio/mpeg" else "video/mp4"

        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle(if (isAudio) "Downloading Audio..." else "Downloading Video...")
            setDescription("Saving file...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

            // Add headers to prevent 403 errors
            addRequestHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            addRequestHeader("Referer", "https://www.youtube.com/")

            // Handle Custom Folder vs Default Folder
            if (customFolderUri != null) {
                try {
                    val documentFile = DocumentFile.fromTreeUri(context, customFolderUri!!)
                    val newFile = documentFile?.createFile(mimeType, fileName)

                    if (newFile != null) {
                        setDestinationUri(newFile.uri)
                    } else {
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                } catch (e: Exception) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
            } else {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
        }

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
    }
}