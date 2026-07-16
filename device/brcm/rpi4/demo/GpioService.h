#include <android/binder_manager.h>
#include <android/binder_process.h>
#include <android/binder_auto_utils.h>
#include <android/binder_libbinder.h>
#include "BnGpio.h"
#include <gpiod.h>
#include <stdio.h>
#include <stdint.h>

namespace aidl::navis::gpio
{
    enum GpioMode
    {
        INPUT = 0,
        OUTPUT = 1,
        UNKOWN = -1
    };

    class GpioService : public BnGpio
    {
        public:
            ndk::ScopedAStatus gpioOpen(int32_t gpioID) override;
            ndk::ScopedAStatus gpioRead(int32_t* _aidl_return) override;
            ndk::ScopedAStatus gpioWriteHigh() override;
            ndk::ScopedAStatus gpioWriteLow() override;
            ndk::ScopedAStatus gpioClose() override;

        private:
            gpiod_chip* chip = nullptr;
            gpiod_line* line = nullptr;
            int value = 0;
            GpioMode mode = UNKOWN;
    };
}