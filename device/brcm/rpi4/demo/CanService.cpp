#include "android/binder_auto_utils.h"
#include <CanService.h>
#include <linux/can.h>
#include <net/if.h>

namespace aidl::navis::can
{
    ndk::ScopedAStatus CanService::canOpen(const std::string& in_ifName, int32_t in_bitrate, bool* _aidl_return)
    {
        if (socket_fd != -1)
        {
            close(socket_fd);
            socket_fd = -1;
        }

        socket_fd = socket(PF_CAN, SOCK_RAW, CAN_RAW);
        if (socket_fd < 0) {
            printf("Error while opening socket: %s\n", strerror(errno));
            *_aidl_return = false;
            return ndk::ScopedAStatus::ok();
        }

        struct ifreq ifr;
        std::strncpy(ifr.ifr_name, in_ifName.c_str(), in_ifName.size());
        if (ioctl(socket_fd, SIOCGIFINDEX, &ifr) < 0) 
        {
            printf("Error getting interface index: %s\n", strerror(errno));
            close(socket_fd);
            socket_fd = -1;
            *_aidl_return = false;
            return ndk::ScopedAStatus::ok();
        }

        struct sockaddr_can addr;
        std::memset(&addr, 0, sizeof(addr));
        addr.can_family = AF_CAN;
        addr.can_ifindex = ifr.ifr_ifindex;

        if (bind(socket_fd, (struct sockaddr *)&addr, sizeof(addr)) < 0) {
            printf("Error in socket bind: %s\n", strerror(errno));
            close(socket_fd);
            socket_fd = -1;
            *_aidl_return = false;
            return ndk::ScopedAStatus::ok();
        }

        *_aidl_return = true;
        return ndk::ScopedAStatus::ok();   
    }

    ndk::ScopedAStatus CanService::canClose()
    {
        if (socket_fd != -1)
        {
            close(socket_fd);
            socket_fd = -1;
        }
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CanService::canWrite(int32_t in_canId, const std::vector<uint8_t>& in_data, bool in_extended, bool* _aidl_return)
    {
        if (socket_fd == -1)
        {
            *_aidl_return = false;
            return ndk::ScopedAStatus::ok();
        }

        struct can_frame frame;
        std::memset(&frame, 0, sizeof(frame));
        frame.can_id = in_canId;
        if (in_extended) {
            frame.can_id |= CAN_EFF_FLAG;
        }
        frame.can_dlc = in_data.size() > 8 ? 8 : in_data.size();
        std::memcpy(frame.data, in_data.data(), frame.can_dlc);

        ssize_t nbytes = write(socket_fd, &frame, sizeof(struct can_frame));
        if (nbytes != sizeof(struct can_frame)) {
            printf("Error writing to socket: %s\n", strerror(errno));
            *_aidl_return = false;
            return ndk::ScopedAStatus::ok();
        }

        *_aidl_return = true;
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CanService::canRead(std::vector<uint8_t>* out_data, int32_t* _aidl_return)
    {
        if (socket_fd == -1)
        {
            *_aidl_return = -1;
            return ndk::ScopedAStatus::ok();
        }

        struct can_frame frame;
        ssize_t nbytes = read(socket_fd, &frame, sizeof(struct can_frame));
        if (nbytes < 0) {
            printf("Error reading from socket: %s\n", strerror(errno));
            *_aidl_return = -1;
            return ndk::ScopedAStatus::ok();
        }

        out_data->assign(frame.data, frame.data + frame.can_dlc);
        *_aidl_return = nbytes;
        return ndk::ScopedAStatus::ok();
    }
}