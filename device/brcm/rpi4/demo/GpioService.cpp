#include <GpioService.h>

namespace aidl::navis::gpio
{
    ndk::ScopedAStatus GpioService::gpioOpen(int32_t gpioID)
    {
        if (line != NULL)
        {
            gpiod_line_release(line);
            gpiod_chip_close(chip);
            line = NULL;
            chip = NULL;
            mode = UNKOWN;
        }

        chip = gpiod_chip_open("/dev/gpiochip0");
        line = gpiod_chip_get_line(chip, gpioID);
        gpiod_line_request_input(line, "navis_gpio");
        mode = INPUT;
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus GpioService::gpioRead(int32_t* _aidl_return)
    {
        if (mode == OUTPUT)
        {
            *_aidl_return = value;
        }
        else 
        {
            if (line == NULL)
            {
                return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
            }else
            {
                gpiod_line_request_input(line, "navis_gpio");
                *_aidl_return = gpiod_line_get_value(line);
            }
        }

        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus GpioService::gpioWriteHigh()
    {
        if (line == NULL)
        {
            return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
        }else
        {
            if (mode == INPUT)
            {
                gpiod_line_release(line);
            }
            
            int ret = gpiod_line_request_output(line, "navis_gpio", 1);
            if (ret < 0) {
                printf("Failed: errno=%d (%s)\n", errno, strerror(errno));
                return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
            }else
            {
                value = 1;
                mode = OUTPUT;
                return ndk::ScopedAStatus::ok();
            }
        }
    }

    ndk::ScopedAStatus GpioService::gpioWriteLow()
    {
        if (line == NULL)
        {
            return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
        }else
        {
            if (mode == INPUT)
            {
                gpiod_line_release(line);
            }

            int ret = gpiod_line_request_output(line, "navis_gpio", 0);
            if (ret < 0) {
                printf("Failed: errno=%d (%s)\n", errno, strerror(errno));
                return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
            }else
            {
                value = 0;
                mode = OUTPUT;
                return ndk::ScopedAStatus::ok();
            }
        }
    }

    ndk::ScopedAStatus GpioService::gpioClose()
    {
        if (line == NULL)
        {
            return ndk::ScopedAStatus::fromExceptionCode(EX_SERVICE_SPECIFIC);
        }else
        {
            gpiod_line_release(line);
            gpiod_chip_close(chip);
            line = NULL;
            chip = NULL;
            mode = UNKOWN;
            return ndk::ScopedAStatus::ok();
        }
    }
}