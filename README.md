# Navis AOSP Raspberry Pi 4 Services

Repo nay chua phan device tree can thiet de chay native Binder service tren
AOSP/AAOS Android 15 cho Raspberry Pi 4.

## Branch layout

- `main`: source device service trong cay AOSP.
- `app-can`: Android Studio app goi `navis.can.ICan/default`.
- `app-calculator`: Android Studio app goi `navis.calculator.ICalculator/default`.

## Service da co

Native binary:

```text
/system/bin/navis_services
```

Binder descriptors:

```text
navis.calculator.ICalculator/default
navis.gpio.IGpio/default
navis.can.ICan/default
```

AIDL files:

```text
device/brcm/rpi4/demo/aidl/navis/calculator/ICalculator.aidl
device/brcm/rpi4/demo/aidl/navis/gpio/IGpio.aidl
device/brcm/rpi4/demo/aidl/navis/can/ICan.aidl
```

## Copy vao cay AOSP

Dat repo nay ben ngoai AOSP, sau do copy cac file tu branch `main` vao AOSP
root. Vi du:

```bash
AOSP_ROOT=/path/to/android
REPO_ROOT=/path/to/this/repo

cp -R "$REPO_ROOT/device/brcm/rpi4/demo" \
  "$AOSP_ROOT/device/brcm/rpi4/"

cp -R "$REPO_ROOT/device/brcm/rpi4/sepolicy/system_ext/private" \
  "$AOSP_ROOT/device/brcm/rpi4/sepolicy/system_ext/"

cp "$REPO_ROOT/device/brcm/rpi4/aosp_rpi4_car.mk" \
  "$AOSP_ROOT/device/brcm/rpi4/aosp_rpi4_car.mk"
```

Neu device tree cua ban da co thay doi rieng, dung `diff` hoac merge thu cong
thay vi copy de tranh mat code khac.

## Android.bp

File chinh:

```text
device/brcm/rpi4/demo/Android.bp
```

File nay tao 3 `aidl_interface`:

```text
navis.calculator
navis.gpio
navis.can
```

Va tao native binary:

```text
navis_services
```

Binary link voi:

```text
libbinder_ndk
liblog
libbase
libgpiod
navis.calculator-ndk
navis.gpio-ndk
navis.can-ndk
```

## Init service

File init rc:

```text
device/brcm/rpi4/demo/navis_services.rc
```

No khai bao:

```rc
service navis_services /system/bin/navis_services
    class late_start
    user root
    group root
    disabled

on property:sys.boot_completed=1
    start navis_services
```

Service se duoc start sau khi Android boot completed.

## Them vao product makefile

Trong:

```text
device/brcm/rpi4/aosp_rpi4_car.mk
```

Can co:

```make
PRODUCT_PACKAGES += \
    libgpiod \
    navis_services
```

Neu muon build kem AOSP app demo thi them app vao `PRODUCT_PACKAGES`, nhung cac
Android Studio app trong repo nay nam o branch rieng va khong bat buoc nam trong
image.

Them sepolicy dir:

```make
SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS += \
    $(DEVICE_PATH)/sepolicy/system_ext/private
```

## SELinux

Service can cac file:

```text
device/brcm/rpi4/sepolicy/system_ext/private/file_contexts
device/brcm/rpi4/sepolicy/system_ext/private/service_contexts
device/brcm/rpi4/sepolicy/system_ext/private/service.te
device/brcm/rpi4/sepolicy/system_ext/private/navis_calculator.te
```

`service_contexts` map Binder descriptors sang service types:

```text
navis.calculator.ICalculator/default  u:object_r:navis_calculator_service:s0
navis.gpio.IGpio/default              u:object_r:navis_gpio_service:s0
navis.can.ICan/default                u:object_r:navis_can_service:s0
```

`file_contexts` gan label cho binary:

```text
/(system|system_ext|system/system_ext)/bin/navis_services  u:object_r:navis_services_exec:s0
```

`navis_calculator.te` tao domain `navis_services`, cho phep add service vao
service manager, cho app tim service, va cho CAN raw socket.

## Build

Trong AOSP root:

```bash
source build/envsetup.sh
lunch aosp_rpi4_car-ap2a-userdebug
m navis_services -j$(nproc)
```

Build full image neu can flash:

```bash
m -j$(nproc)
```

## Kiem tra tren Raspberry Pi 4

Ket noi ADB:

```bash
PI="172.20.10.14:5555"

adb connect "$PI"
adb -s "$PI" root
sleep 3
adb connect "$PI"
adb -s "$PI" wait-for-device
```

Kiem tra boot:

```bash
adb -s "$PI" shell '
echo "boot_completed=$(getprop sys.boot_completed)"
echo "build_type=$(getprop ro.build.type)"
echo "device=$(getprop ro.product.device)"
'
```

Kiem tra init service:

```bash
adb -s "$PI" shell getprop init.svc.navis_services
```

Ket qua mong doi:

```text
running
```

Kiem tra process va SELinux domain:

```bash
adb -s "$PI" shell "ps -AZ | grep navis_services"
```

Ket qua mong doi co domain:

```text
u:r:navis_services:s0
```

Kiem tra Binder service:

```bash
adb -s "$PI" shell "service list | grep -i navis"
```

Ket qua mong doi co:

```text
navis.can.ICan/default
navis.calculator.ICalculator/default
navis.gpio.IGpio/default
```

Kiem tra MCP2515 va can0:

```bash
adb -s "$PI" shell "logcat -b kernel -d | grep -iE 'mcp251|can0'"
adb -s "$PI" shell "ip link show can0"
adb -s "$PI" shell "ip -details -statistics link show can0"
```

Can thay `can0` ton tai. Neu chua cau hinh sau boot thi `can0` co the dang
DOWN/STOPPED.

Kiem tra service co restart hay khong:

```bash
adb -s "$PI" shell '
PID1="$(pidof navis_services)"
sleep 3
PID2="$(pidof navis_services)"

echo "PID before=$PID1"
echo "PID after=$PID2"

if [ -n "$PID1" ] && [ "$PID1" = "$PID2" ]; then
    echo "PROCESS_STABLE=YES"
else
    echo "PROCESS_STABLE=NO"
fi
'
```

Kiem tra loi lien quan service:

```bash
adb -s "$PI" shell \
  "logcat -b all -d | grep -iE 'navis_services|navis.can|linker|FATAL|crash|segfault|avc: denied'"
```

Chi ket luan loi service neu loi lien quan truc tiep den `navis_services`,
`navis.can.ICan/default`, linker cua `navis_services`, hoac SELinux domain
`navis_services`.

## CAN note

`CanService::canOpen(String ifName, int bitrate)` hien tai mo va bind raw
SocketCAN socket vao interface, nhung chua tu cau hinh bitrate cua `can0`.

Neu can doi bitrate that su, can cau hinh `can0` truoc khi mo socket:

```bash
adb -s "$PI" shell su 0 ip link set can0 down
adb -s "$PI" shell su 0 ip link set can0 type can bitrate 500000
adb -s "$PI" shell su 0 ip link set can0 up
```

Hoac bo sung logic netlink/ioctl trong native service de cau hinh bitrate.

## Ket luan runtime dung

Co the ket luan `SERVICE RUNTIME READY` khi:

- `init.svc.navis_services = running`
- process ton tai va PID on dinh
- domain la `u:r:navis_services:s0`
- Binder descriptor co trong `service list`
- MCP2515 initialized
- `can0` ton tai
- khong co crash/linker error/SELinux denial chan service

Khong ket luan `canWrite/canRead` hoat dong neu chua gui frame that. Khong ket
luan FCOM hoat dong neu chua test voi FCOM.
