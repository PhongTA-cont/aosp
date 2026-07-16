# Navis CAN Demo App

Android Studio app de goi native Binder service:

```text
navis.can.ICan/default
```

## Yeu cau tren thiet bi

Image Android phai co service `navis_services` dang chay. Kiem tra:

```bash
PI="172.20.10.14:5555"

adb connect "$PI"
adb -s "$PI" shell getprop init.svc.navis_services
adb -s "$PI" shell "service list | grep -F 'navis.can.ICan/default'"
adb -s "$PI" shell "ip link show can0"
```

## Build bang Android Studio

Mo folder branch nay trong Android Studio:

```text
NavisCAN
```

Hoac build bang terminal:

```bash
./gradlew :app:assembleDebug
```

APK debug nam o:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Cach app connect service

App khong goi truc tiep hidden API `android.os.ServiceManager` tu Java. Thay vao
do app dung JNI bridge:

```text
app/src/main/cpp/native_service_manager.cpp
app/src/main/java/com/navis/candemo/NativeServiceManager.java
```

JNI bridge load `libbinder_ndk.so` va goi:

```text
AServiceManager_waitForService
```

Sau do chuyen `AIBinder` ve Java `IBinder` bang `AIBinder_toJavaBinder`.

## AIDL

App co ban copy AIDL:

```text
app/src/main/aidl/navis/can/ICan.aidl
```

File nay phai khop voi AIDL trong device service:

```text
device/brcm/rpi4/demo/aidl/navis/can/ICan.aidl
```

## Luu y bitrate

UI co chon bitrate va truyen vao:

```java
canOpen("can0", bitrate)
```

Nhung native service hien tai chi mo va bind SocketCAN socket, chua tu cau hinh
bitrate cua interface `can0`. Neu muon doi bitrate that su, cau hinh tren thiet
bi truoc khi mo CAN:

```bash
adb -s "$PI" shell su 0 ip link set can0 down
adb -s "$PI" shell su 0 ip link set can0 type can bitrate 500000
adb -s "$PI" shell su 0 ip link set can0 up
```

## Khong ket luan qua muc

App connect duoc Binder service khong co nghia la `canWrite/canRead` da duoc
kiem chung voi bus CAN that. Can cam CAN-H/CAN-L, dung bitrate, co termination
phu hop, va gui frame that moi ket luan duoc phan CAN runtime.
