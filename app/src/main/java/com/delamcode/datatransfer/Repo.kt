package com.delamcode.datatransfer

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DataModel (
    var isConnectingHotspot: Boolean = false,
    var isRunningHotspot: Boolean = false,
    var isConnectingServer: Boolean = true,
    var isRunningServer: Boolean = false,
    var openDirectoryUri: Uri? = null,
    var openFileUri: Uri? = null,
    var ssid: String = "",
    var password: String = "",
    var wifiSecurityType: String = "WPA",
    var qrCodeBitmap: Bitmap? = null,
    var connectedClients: Int = 0,
    var serverUri: String = "",
    var snackbarMessage: String = "",
    var wifiP2pRunning: Boolean = false,
    var showWifiDisabledDialog: Boolean = false,
    val band: Int = 0,
    val useWifiAware: Boolean = false,
)

class Repo (dataModel: DataModel) {
    private val _state = MutableStateFlow(dataModel)
    val state: StateFlow<DataModel> = _state.asStateFlow()
    
    fun setServerStatus(status: Boolean) {
        _state.update {
            it.copy(
                isRunningServer = status,
                connectedClients = 0
            )
        }
        if (!status) {
            _state.update {
                it.copy(
                    isConnectingServer = false,
                    serverUri = ""
                )
            }
        }
    }
    
    fun setHotspotConnectingStatus(status: Boolean) {
        _state.update { it.copy(isConnectingHotspot = status) }
    }
    
    fun setHotspotStatus(status: Boolean) {
        _state.update { it.copy(isRunningHotspot = status) }
        if (!status) {
            _state.update {
                it.copy(
                    isConnectingHotspot = false,
                    ssid = "",
                    password = "",
                    wifiSecurityType = "WPA"
                )
            }
        }
    }

    fun setHotspotCredentials(ssid: String, password: String, wifiSecurityType: String = "WPA") {
        _state.update {
            it.copy(
                ssid = ssid,
                password = password,
                wifiSecurityType = wifiSecurityType
            )
        }
    }

    fun setDirectoryUri(mUri: Uri?) {
        _state.update { it.copy(openDirectoryUri = mUri, openFileUri = null) }
        if (_state.value.openDirectoryUri == null && _state.value.openFileUri == null) {
            _state.update {
                it.copy(
                    isConnectingServer = true,
                    isRunningServer = false
                )
            }
        } else {
            _state.update { it.copy(isConnectingServer = false) }
        }
    }

    fun setOpenFileUri(mUri: Uri?) {
        _state.update { it.copy(openFileUri = mUri, openDirectoryUri = null) }
        if (_state.value.openDirectoryUri == null && _state.value.openFileUri == null) {
            _state.update {
                it.copy(
                    isConnectingServer = true,
                    isRunningServer = false
                )
            }
        } else {
            _state.update { it.copy(isConnectingServer = false) }
        }
    }
    fun setBand(mode: Int) {
        _state.update { it.copy(band = mode) }
    }

    fun setUseWifiAware(mode: Boolean) {
        _state.update { it.copy(useWifiAware = mode) }
    }
    fun setQrCodeBitmap(bitmap: Bitmap?) {
        _state.update { it.copy(qrCodeBitmap = bitmap) }
    }
    fun setSnackbarMessage(string: String) {
        _state.update { it.copy(snackbarMessage = string) }
    }
    fun setConnectedClients(int: Int) {
        _state.update { it.copy(connectedClients = int) }
    }
    fun setWifiP2pRunning(status: Boolean) {
        _state.update { it.copy(wifiP2pRunning = status) }
    }
    fun setWifiDisabledDialogStatus(status: Boolean) {
        _state.update { it.copy(showWifiDisabledDialog = status) }
    }
    fun setServerUri(string: String) {
        _state.update { it.copy(serverUri = string) }
    }
}