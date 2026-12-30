package com.example.mediadownloader

import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import com.example.mediadownloader.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DownloaderViewModel by viewModels()

    // Folder Picker Launcher
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            // Keep read and write access to the selected folder across app restarts.
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            contentResolver.takePersistableUriPermission(it, takeFlags)

            viewModel.setCustomFolder(it)
            binding.textCurrentFolder.text = "Current: Custom Folder Selected"
            Toast.makeText(this, "Folder selected!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupObservers()
        setupClickListeners()
    }

    private fun setupClickListeners() {
        // 1. Paste Button Logic
        binding.btnPaste.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (clipboard.hasPrimaryClip()) {
                val item = clipboard.primaryClip?.getItemAt(0)
                if (item?.text != null) {
                    binding.editTextUrl.setText(item.text.toString())
                    Toast.makeText(this, "Link pasted!", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            }
        }

        // 2. Folder Selection Logic
        binding.btnSelectFolder.setOnClickListener {
            folderPicker.launch(null)
        }

        // 3. Download Buttons
        binding.btnDownloadVideo.setOnClickListener {
            val url = binding.editTextUrl.text.toString()
            viewModel.fetchMedia(this, url, isAudio = false)
        }

        binding.btnDownloadAudio.setOnClickListener {
            val url = binding.editTextUrl.text.toString()
            viewModel.fetchMedia(this, url, isAudio = true)
        }
    }

    private fun setupObservers() {
        viewModel.isLoading.observe(this) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            binding.btnDownloadVideo.isEnabled = !isLoading
            binding.btnDownloadAudio.isEnabled = !isLoading

            if (isLoading) {
                binding.textStatus.visibility = View.VISIBLE
                binding.textStatus.text = "Extracting link... Please wait (can take 15s)"
            } else {
                binding.textStatus.visibility = View.GONE
            }
        }

        viewModel.errorMessage.observe(this) { message ->
            if (message != null) {
                binding.textViewError.text = message
                binding.textViewError.visibility = View.VISIBLE
            } else {
                binding.textViewError.visibility = View.GONE
            }
        }

        // Observe success to show download started
        viewModel.downloadStarted.observe(this) { started ->
            if (started) {
                Toast.makeText(this, "Download started in background!", Toast.LENGTH_LONG).show()
            }
        }
    }
}
