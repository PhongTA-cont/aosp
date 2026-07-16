#include <stdio.h>
#include <GpioService.h>
#include <CanService.h>
#include <CalculatorService.h>

#include <android/binder_manager.h>
#include <android/binder_process.h>
#include <android/binder_auto_utils.h>
#include <android/binder_libbinder.h>

using namespace aidl::navis::gpio;
using namespace aidl::navis::can;
using namespace aidl::navis::calculator;
using namespace std;

void gpioTest()
{
    int value = 0;

    shared_ptr<GpioService> gpioService = ndk::SharedRefBase::make<GpioService>();
    gpioService->gpioOpen(17);

    printf("Connect 3.3VDC to GPIO 17 and press any key to continue...\n");
    gpioService->gpioRead(&value);
    printf("GPIO 17 value: %d\n", value);

    printf("Connect GND to GPIO 17 and press any key to continue...\n");
    gpioService->gpioRead(&value);
    printf("GPIO 17 value: %d\n", value);

    printf("Press any key to continue...\n");
    gpioService->gpioWriteHigh();

    printf("Press any key to continue...\n");
    gpioService->gpioWriteLow();

    printf("Press any key to continue...\n");

    gpioService->gpioClose();
    printf("GPIO test done\n");
}

void canTest()
{
    shared_ptr<CanService> canService = ndk::SharedRefBase::make<CanService>();
    bool result = false;
    canService->canOpen("can0", 500000, &result);
    if (result)
    {
        printf("CAN interface opened successfully\n");
        canService->canWrite(0x768, {0x03, 0x22, 0x01, 0x03, 0x00, 0x00, 0x00, 0x00}, false, &result);
        if (result)
        {
            printf("CAN frame written successfully\n");
        }else
        {
            printf("Failed to write CAN frame\n");
        }

        vector<uint8_t> data;
        int32_t byteRead = 0;
        canService->canRead(&data, &byteRead);
        if (byteRead != -1)
        {
            printf("CAN frame read successfully, bytes read: %d\n", byteRead);
            for (auto byte : data) {
                printf("%02X ", byte);
            }
            printf("\n");
        }else
        {
            printf("Failed to read CAN frame\n");
        }

        canService->canClose();
    }else
    {
        printf("Failed to open CAN interface\n");
    }
}

int main()
{
    ABinderProcess_setThreadPoolMaxThreadCount(0);
    shared_ptr<GpioService> gpioService = ndk::SharedRefBase::make<GpioService>();   
    string instanceName = string() + GpioService::descriptor + "/default";
    binder_status_t status = AServiceManager_addService(gpioService->asBinder().get(), instanceName.c_str()); 

    if (status != STATUS_OK) {
        printf("Failed to add gpio service: %d\n", status);
        return -1;
    }else
        printf("GPIO service added successfully\n");

    shared_ptr<CanService> canService = ndk::SharedRefBase::make<CanService>();   
    instanceName = string() + CanService::descriptor + "/default";
    status = AServiceManager_addService(canService->asBinder().get(), instanceName.c_str()); 

    if (status != STATUS_OK) {
        printf("Failed to add can service: %d\n", status);
        return -1;
    }else
        printf("CAN service added successfully\n");

    shared_ptr<CalculatorService> calculatorService = ndk::SharedRefBase::make<CalculatorService>();   
    instanceName = string() + CalculatorService::descriptor + "/default";
    status = AServiceManager_addService(calculatorService->asBinder().get(), instanceName.c_str()); 

    if (status != STATUS_OK) {
        printf("Failed to add calculator service: %d\n", status);
        return -1;
    }else
        printf("Calculator service added successfully\n");

    ABinderProcess_joinThreadPool();
    return 0;
}