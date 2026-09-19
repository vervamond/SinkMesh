# SinkMesh
A tiny utility to transfer files between devices without a shared WiFi network, Play Services, or a client app.


Many file transfer services require a shared WiFi connection or access to WAN. These solutions are often slow or require uploading your data to a third party.

QuickShare is better, as it lets you tranfer files to Android and iOS devices without an internet connection, but does not exist on DeGoogled operating systems.

Flying Carpet, a huge inspiration for this app, solves both these problems, but requires a client app, something that the average person you'd like to share files to doesn't have.


SinkMesh only requires the client to scan 2 QR codes, one to connect to a local hotspot, and another to open the transfer website. The client can then download files selected by the server or upload files, and requires no active internet connection.
Alternatively, the client can connect to the WiFi advertised by the app manually using the password shown.


Transfers are not encrypted. If an attacker enters the network the app is transfering over, files could be compromised.

SinkMesh works on DeGoogled operating systems, including GrapheneOS.
SinkMesh supports LocalOnlyHotspot, WiFiP2P, both on 2.4GHz, 5GHz, and 6GHz. Support may vary by device.

The default website is very basic. It can be modified in app.
