package com.delamcode.datatransfer

import android.Manifest
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.SparseIntArray
import androidx.annotation.RequiresPermission
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom

data class MainUiState(
    val isCheckedServer: Boolean = false,
    val isEnabledServer: Boolean = true,
    val isCheckedHotspot: Boolean = false,
    val isEnabledHotspot: Boolean = true,
    val openDirectoryUri: Uri? = null,
    val openFileUri: Uri? = null,
    val snackbarMessage: String = "",
    val useWifiAware: Boolean = false,
    val band: Int = 0,
    val ssid: String = "",
    val password: String = "",
    val wifiSecurityType: String = "WPA",
    val connectedClients: Int = 0,
    val serverUri: String = "",
    val qrCodeBitmap: Bitmap? = null,
    val wifiP2pRunning: Boolean = false,
    val showWifiDisabledDialog: Boolean = false,
    val filePickerWarning: Boolean = false,
    val missingPermission: String = "",
    val htmlPopup: Boolean = false,
    val isServerReady: Boolean = false
)

class MainViewModel(private val repo: Repo) : ViewModel() {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repo.state.collect { data ->
                _uiState.update {
                    it.copy(
                        isCheckedServer = data.isRunningServer,
                        isEnabledServer = !data.isConnectingServer,
                        isCheckedHotspot = data.isRunningHotspot,
                        isEnabledHotspot = !data.isConnectingHotspot,
                        openDirectoryUri = data.openDirectoryUri,
                        openFileUri = data.openFileUri,
                        useWifiAware = data.useWifiAware,
                        band = data.band,
                        ssid = data.ssid,
                        password = data.password,
                        wifiSecurityType = data.wifiSecurityType,
                        connectedClients = data.connectedClients,
                        serverUri = data.serverUri,
                        snackbarMessage = data.snackbarMessage,
                        qrCodeBitmap = data.qrCodeBitmap,
                        wifiP2pRunning = data.wifiP2pRunning,
                        showWifiDisabledDialog = data.showWifiDisabledDialog,
                        isServerReady = data.openDirectoryUri != null || data.openFileUri != null
                    )
                }
            }
        }
    }
    lateinit var wifiManager: WifiManager
    lateinit var connectivityManager: ConnectivityManager
    lateinit var wifiP2pManager: WifiP2pManager
    lateinit var wifiP2pChannel: WifiP2pManager.Channel
    private val handler = Handler(Looper.getMainLooper())
    private var localOnlyHotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    private val localOnlyHotspotCallback = object : WifiManager.LocalOnlyHotspotCallback() {
        override fun onFailed(reason: Int) {
            super.onFailed(reason)
            showSnackbar("The Local Only Hotspot failed with error code $reason. On some devices, you must disconnect or disable WiFi to use this feature.")
            Log.e("Hotspot", reason.toString())
            repo.setHotspotStatus(false)
        }

        override fun onStopped() {
            Log.i("Hotspot", "Killed by OS")
            super.onStopped()
            repo.setHotspotStatus(false)
        }

        override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
            super.onStarted(reservation)
            if (reservation != null) {
                repo.setHotspotStatus(true)
                repo.setHotspotConnectingStatus(false)
            } else {
                Log.e("Hotspot", "Failed to get reservation")
                repo.setHotspotStatus(false)
                return
            }
            localOnlyHotspotReservation = reservation
            val info = reservation.softApConfiguration
            var mSsid = ""
            var mPassword = ""
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                info.wifiSsid?.let { mSsid = it.toString() }
            } else {
                @Suppress("DEPRECATION") info.ssid?.let { mSsid = it }
            }
            info.passphrase?.let { mPassword = it }
            mSsid = mSsid.replace("\"", "")
            if (Build.VERSION.SDK_INT >= 36) {
                Log.i("Hotspot", info.channels.toString())
            }
            repo.setHotspotCredentials(
                mSsid,
                mPassword,
                wifiSecurityTypeToQrType(info.securityType)
            )
        }
    }

    private val wifiP2pActionListener = object : WifiP2pManager.ActionListener {
        override fun onFailure(reason: Int) {
            if (uiState.value.wifiP2pRunning) {
                showSnackbar("Starting a WiFiDirect connection failed with error code $reason. It may not be supported on your device.")
                Log.e("Hotspot", reason.toString())
                repo.setHotspotStatus(false)
            } else {
                showSnackbar("Failed to stop WiFiDirect connection with error code $reason.")
                repo.setHotspotStatus(true)
                repo.setHotspotConnectingStatus(false)
            }
        }

        override fun onSuccess() {
            if (uiState.value.wifiP2pRunning) {
                repo.setHotspotStatus(true)
                repo.setHotspotConnectingStatus(false)
            } else {
                repo.setHotspotStatus(false)
                wifiP2pChannel.close()
            }
        }
    }

    fun filePickerWarning(state: Boolean) {
        _uiState.update { currentState ->
            currentState.copy(filePickerWarning = state)
        }
    }

    fun onOpenDirectory(uri: Uri?) {
        repo.setDirectoryUri(uri)
    }

    fun onOpenFile(uri: Uri?) {
        repo.setOpenFileUri(uri)
    }

    @RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
    fun isConflict(connectivityManager: ConnectivityManager, selectedBandMode: Int): Boolean {
        val activeNetwork = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)

        val wifiFrequencyMhz =
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ?: false) {
                val transportInfo = capabilities.transportInfo
                if (transportInfo is WifiInfo) {
                    transportInfo.frequency
                } else null
            } else null
        return when (selectedBandMode) {
            0 -> wifiFrequencyMhz in 2400..2500
            1 -> wifiFrequencyMhz in 4900..5900
            2 -> wifiFrequencyMhz in 5925..7125
            else -> false
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
    fun onToggleHotspot() {
        try {
            val useWifiAware = _uiState.value.useWifiAware
            val wifiBand = _uiState.value.band
            if (!_uiState.value.isCheckedHotspot) {
                if (useWifiAware && !wifiManager.isWifiEnabled) {
                    showWifiDisabledDialog(true)
                    return
                }
                if (!useWifiAware && isConflict(connectivityManager, wifiBand)) {
                    showWifiDisabledDialog(true)
                    return
                }
                repo.setHotspotStatus(false)
                repo.setHotspotConnectingStatus(true)
                Log.i(
                    "Hotspot",
                    "Starting hotspot $useWifiAware $wifiBand"
                )
                if (!useWifiAware) {
                    if (Build.VERSION.SDK_INT >= 36) {
                        val band = listOf(
                            SoftApConfiguration.BAND_2GHZ, SoftApConfiguration.BAND_5GHZ,
                            SoftApConfiguration.BAND_6GHZ
                        )[wifiBand]
                        val channels = SparseIntArray(1).apply { put(band, 0) }
                        val config = SoftApConfiguration.Builder()
                            .setChannels(channels)
                        wifiManager.startLocalOnlyHotspotWithConfiguration(
                            config.build(),
                            { handler.post(it) },
                            localOnlyHotspotCallback
                        )
                    } else {
                        wifiManager.startLocalOnlyHotspot(localOnlyHotspotCallback, handler)
                    }
                } else {
                    val band = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                        listOf(
                            WifiP2pConfig.GROUP_OWNER_BAND_2GHZ,
                            WifiP2pConfig.GROUP_OWNER_BAND_5GHZ,
                            WifiP2pConfig.GROUP_OWNER_BAND_6GHZ
                        )[wifiBand]
                    } else {
                        listOf(
                            WifiP2pConfig.GROUP_OWNER_BAND_2GHZ, WifiP2pConfig.GROUP_OWNER_BAND_5GHZ
                        )[wifiBand]
                    }
                    val wifiP2pConfigBuilder = WifiP2pConfig.Builder()
                    val mSsid = "DIRECT-SINKMESH"
                    val characters =
                        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@#$%^&*"
                    val mPassword =
                        List(15) { characters[SecureRandom().nextInt(characters.length)] }.joinToString(
                            ""
                        )
                    wifiP2pConfigBuilder.setNetworkName(mSsid)
                    wifiP2pConfigBuilder.setPassphrase(mPassword)
                    wifiP2pConfigBuilder.setGroupOperatingBand(band)
                    val wifiP2pConfig = wifiP2pConfigBuilder.build()
                    repo.setWifiP2pRunning(true)
                    repo.setHotspotCredentials(mSsid, mPassword)
                    wifiP2pManager.createGroup(wifiP2pChannel, wifiP2pConfig, wifiP2pActionListener)
                }
            } else {
                Log.i("Hotspot", "Stopping hotspot")
                if (!useWifiAware) {
                    localOnlyHotspotReservation?.close()
                    repo.setHotspotStatus(false)
                } else {
                    repo.setWifiP2pRunning(false)
                    wifiP2pManager.removeGroup(wifiP2pChannel, wifiP2pActionListener)
                }
            }
        } catch (e: Exception) {
            showSnackbar(e.message.toString())
            Log.e("Hotspot", e.message.toString(), e)
            repo.setHotspotStatus(false)
        }
    }

    fun onToggleServer() {
        if (!uiState.value.isCheckedServer) {
            repo.setServerStatus(true)
        } else {
            repo.setServerStatus(false)
        }
    }

    fun showMissingPermissionAlert(missingPermission: String) {
        _uiState.update { currentState ->
            currentState.copy(missingPermission = missingPermission)
        }
    }

    fun setBand(mode: Int) {
        repo.setBand(mode)
    }

    fun setUseWifiAware(enabled: Boolean) {
        repo.setUseWifiAware(enabled)
    }

    fun showQrCodeWifi(ssid: String, password: String, securityType: String) {
        showQrCode("WIFI:T:$securityType;S:$ssid;P:$password;H:false;;")
    }

    fun showQrCode(string: String) {
        val qrCode = buildQrCode(string)
        repo.setQrCodeBitmap(qrCode)
    }

    fun buildQrCode(string: String): Bitmap {
        val qrCodeWriter = QRCodeWriter()
        val bitMatrix = qrCodeWriter.encode(string, BarcodeFormat.QR_CODE, 200, 200)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val bitmap = createBitmap(width, height, Bitmap.Config.RGB_565)
        for (x in 0..<width) {
            for (y in 0..<height) {
                bitmap[x, y] = if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }

        return bitmap
    }

    fun hideQrCode() {
        repo.setQrCodeBitmap(null)
    }

    fun showSnackbar(string: String) {
        repo.setSnackbarMessage(string)
    }

    fun clearSnackbarMessage() {
        repo.setSnackbarMessage("")
    }

    fun showWifiDisabledDialog(status: Boolean) {
        repo.setWifiDisabledDialogStatus(status)
    }

    fun showModifyHtmlPopup(state: Boolean) {
        _uiState.update {
            it.copy(htmlPopup = state)
        }
    }

    companion object {

        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras
            ): T {
                val application = checkNotNull(extras[APPLICATION_KEY])
                return MainViewModel(
                    (application as DataTransferApp).repository
                ) as T
            }
        }
    }

}

internal fun wifiSecurityTypeToQrType(securityType: Int): String =
    when (securityType) {
        SoftApConfiguration.SECURITY_TYPE_WPA3_SAE -> "SAE"
        else -> "WPA"
    }