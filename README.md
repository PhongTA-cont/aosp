# Navis Calculator App

Android Studio app de goi native Binder service:

```text
navis.calculator.ICalculator/default
```

## Yeu cau tren thiet bi

Image Android phai co service `navis_services` dang chay. Kiem tra:

```bash
PI="172.20.10.14:5555"

adb connect "$PI"
adb -s "$PI" shell getprop init.svc.navis_services
adb -s "$PI" shell "service list | grep -F 'navis.calculator.ICalculator/default'"
```

Ket qua mong doi:

```text
running
navis.calculator.ICalculator/default
```

## Build bang Android Studio

Mo folder branch nay trong Android Studio:

```text
NavisCaculator
```

Hoac build bang terminal:

```bash
./gradlew :app:assembleDebug
```

APK debug nam o:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## AIDL

App co ban copy AIDL:

```text
app/src/main/aidl/navis/calculator/ICalculator.aidl
```

File nay phai khop voi AIDL trong device service:

```text
device/brcm/rpi4/demo/aidl/navis/calculator/ICalculator.aidl
```

Interface hien tai:

```aidl
package navis.calculator;

interface ICalculator {
    void init();
    double add(double x, double y);
    double sub(double x, double y);
    double mul(double x, double y);
    double div(double x, double y);
}
```

## Luu y ve Binder service

App can lay Binder tu service manager de tao:

```kotlin
ICalculator.Stub.asInterface(binder)
```

Neu app chay ngoai system image va bi chan hidden API khi dung
`android.os.ServiceManager`, dung cach JNI/native bridge giong branch
`app-can`.

## Runtime check nhanh

```bash
adb -s "$PI" logcat -c
adb -s "$PI" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$PI" shell monkey -p com.example.myapplication 1
adb -s "$PI" logcat -d | grep -iE 'navis|calculator|fatal|crash'
```

Khong ket luan service loi neu log chi den tu app va Binder descriptor van co
trong `service list`.
