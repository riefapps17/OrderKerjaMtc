package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        const val PRIMARY_URL = "https://mahar.okegas.app/orderkerja"
        const val BACKUP_URL =
            "https://script.google.com/macros/s/AKfycbyjQ24dEwnsw3WtF5A5CKM3xhYK7eZ4w4QzIRc96T32R10Rge2QwpTFZfcMzx5TWOk0/exec"
        const val CHANNEL_ID = "order_kerja_channel"
    }

    private var uploadMessage: ValueCallback<Array<Uri>>? = null
    private var pendingChooserParams: WebChromeClient.FileChooserParams? = null
    private var cameraImageUri: Uri? = null
    private var pendingNotificationTitle: String = "Order Kerja"
    private var pendingNotificationBody: String = ""

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = uploadMessage ?: return@registerForActivityResult
            val results: Array<Uri>? = if (result.resultCode == RESULT_OK) {
                val data = result.data
                when {
                    data?.clipData != null -> {
                        val count = data.clipData!!.itemCount
                        Array(count) { index -> data.clipData!!.getItemAt(index).uri }
                    }
                    data?.data != null -> arrayOf(data.data!!)
                    cameraImageUri != null -> arrayOf(cameraImageUri!!)
                    else -> null
                }
            } else {
                null
            }
            callback.onReceiveValue(results)
            uploadMessage = null
            pendingChooserParams = null
            cameraImageUri = null
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                launchImageChooser(includeCamera = true)
            } else {
                Toast.makeText(
                    this,
                    "Izin kamera ditolak, membuka galeri saja",
                    Toast.LENGTH_SHORT
                ).show()
                launchImageChooser(includeCamera = false)
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                postNotification(pendingNotificationTitle, pendingNotificationBody)
            } else {
                Toast.makeText(this, "Izin notifikasi ditolak", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        createNotificationChannel()

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        setContent {
            MyApplicationTheme {
                OrderKerjaApp(
                    onOpenFileChooser = { callback, params ->
                        uploadMessage?.onReceiveValue(null)
                        uploadMessage = callback
                        pendingChooserParams = params
                        checkCameraAndLaunch()
                    },
                    onPrintWebView = { webView ->
                        printWebPage(webView)
                    },
                    onTriggerNotification = { title, message ->
                        sendLocalNotification(title, message)
                    }
                )
            }
        }
    }

    private fun checkCameraAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            launchImageChooser(includeCamera = true)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchImageChooser(includeCamera: Boolean) {
        try {
            val allowMultiple = pendingChooserParams?.mode ==
                WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE

            val acceptTypes = pendingChooserParams?.acceptTypes
                ?.filter { it.isNotBlank() }
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString(",")
                ?: "image/*"

            val pickIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (acceptTypes.contains(",")) "image/*" else acceptTypes
                if (allowMultiple) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }

            if (includeCamera) {
                val photoFile = createImageFile()
                cameraImageUri = FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.fileprovider",
                    photoFile
                )

                val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri)
                    addFlags(
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                val chooserIntent = Intent.createChooser(pickIntent, "Pilih Sumber Foto").apply {
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(takePictureIntent))
                }
                fileChooserLauncher.launch(chooserIntent)
            } else {
                val chooserIntent = Intent.createChooser(pickIntent, "Pilih Foto dari Galeri")
                fileChooserLauncher.launch(chooserIntent)
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Gagal membuka kamera/galeri: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
            uploadMessage?.onReceiveValue(null)
            uploadMessage = null
            pendingChooserParams = null
        }
    }

    private fun createImageFile(): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: cacheDir
        return File.createTempFile("JPEG_${timeStamp}_", ".jpg", storageDir)
    }

    private fun printWebPage(webView: WebView?) {
        webView?.let {
            val printManager = getSystemService(Context.PRINT_SERVICE) as? PrintManager
            val jobName = "${getString(R.string.app_name)} Document"
            val printAdapter = it.createPrintDocumentAdapter(jobName)
            printManager?.print(jobName, printAdapter, PrintAttributes.Builder().build())
        } ?: Toast.makeText(this, "Halaman belum siap untuk dicetak", Toast.LENGTH_SHORT).show()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Order Kerja Notifications"
            val descriptionText = "Notifikasi status dan pembaruan Order Kerja"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun sendLocalNotification(title: String, body: String) {
        pendingNotificationTitle = title
        pendingNotificationBody = body
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        postNotification(title, body)
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(title: String, body: String) {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        NotificationManagerCompat.from(this).notify(
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            builder.build()
        )
        Toast.makeText(this, "Notifikasi dikirim!", Toast.LENGTH_SHORT).show()
    }
}
