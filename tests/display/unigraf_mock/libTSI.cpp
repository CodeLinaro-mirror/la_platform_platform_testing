/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * Unigraf TSI (Test System Interface) Proxy Library for Android DUTs
 * ==================================================================
 *
 * Why we need this file:
 * ----------------------
 * Upstream IGT's Unigraf test suites (`unigraf_connectivity.c`, `unigraf_lt.c`)
 * link against Unigraf's proprietary C-API SDK (`libTSI.so`) to communicate
 * directly with UCD hardware. However, in Android testing environments, two
 * major hurdles prevent using the native SDK:
 *
 * 1. Platform & Architecture Compatibility: Unigraf's closed-source TSI library
 * is not distributed for Android Bionic libc or ARM/ARM64 target architectures.
 * 2. Hardware Topology: In automated lab setups (such as Mobly / PASIT), the
 * physical Unigraf UCD testbed device is connected via USB/Ethernet to the
 * *host test station* (Linux server), NOT directly to the Android DUT (Device
 * Under Test).
 *
 * Architectural Solution (Proxy Bridge):
 * --------------------------------------
 * This file compiles into a mock `libTSI.so` installed on the Android DUT. It
 * implements the necessary TSI C-API functions expected by IGT. When IGT
 * invokes a TSI function (e.g., asserting Hotplug Detect, changing DP lane
 * count, reading EDID), this proxy:
 *
 *   1. Intercepts the C-API call on the DUT.
 *   2. Formats the command into a lightweight JSON payload (e.g., `{"cmd":
 * "SET_LANES", "lanes": 4}`).
 *   3. Transmits the payload over a TCP socket to `127.0.0.1:5000`.
 *
 * On the host workstation, the Mobly test runner (`UcdProxyServer`) listens on
 * port 5000 (bridged to the DUT via ADB reverse port forwarding: `adb reverse
 * tcp:5000 tcp:5000`). The host server receives the JSON payload and translates
 * it into real UCD API / Passport commands to physically control the display
 * testbed.
 *
 * Design Notes:
 * -------------
 * - Stateless RPC: `send_receive()` opens and closes the TCP socket on every
 * command. While this adds negligible loopback latency, it ensures stateless
 * resilience across IGT `fork()` operations and subtest crashes without
 * managing complex connection reconnect logic.
 */

#include <android-base/unique_fd.h>
#include <android/log.h>
#include <arpa/inet.h>
#include <netinet/in.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

#include <algorithm>
#include <cstring>
#include <string>
#include <string_view>

#define LOG_TAG "libTSI_proxy"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

typedef unsigned int TSI_VERSION_ID;
typedef unsigned int TSI_SEARCH_OPTIONS;
typedef unsigned int TSI_DEVICE_CAPS;
typedef unsigned int TSI_CONFIG_ID;
typedef unsigned int TSI_DEVICE_ID;
typedef unsigned int TSI_INPUT_ID;
typedef int TSI_RESULT;
typedef void *TSI_HANDLE;
typedef int TSI_FLAGS;

#define TSI_SUCCESS 0

#define TSI_BASE_LEGACY_GENERIC(offset) (0x210 + (offset))
#define TSI_FORCE_HOT_PLUG_STATE_W TSI_BASE_LEGACY_GENERIC(0x2)

#define TSI_BASE_DPRX(offset) (0x50000000u + 0x21000 + (offset))
#define TSI_DPRX_HW_CAPS_R TSI_BASE_DPRX(0x4)
#define TSI_DPRX_MST_SINK_COUNT TSI_BASE_DPRX(0x9D)
#define TSI_DPRX_HPD_FORCE TSI_BASE_DPRX(0x12)
#define TSI_DPRX_LT_LANE_COUNT_R TSI_BASE_DPRX(0x0B)
#define TSI_DPRX_LT_RATE_R TSI_BASE_DPRX(0x0C)

#define TSI_BASE_LEGACY_DPRX(offset) (0x2b0 + (offset))
#define TSI_DPRX_MAX_LANES TSI_BASE_LEGACY_DPRX(0x10)
#define TSI_DPRX_MAX_LINK_RATE TSI_BASE_LEGACY_DPRX(0x11)
#define TSI_DPRX_LINK_FLAGS TSI_BASE_LEGACY_DPRX(0x12)
#define TSI_DPRX_STREAM_SELECT TSI_BASE_LEGACY_DPRX(0x13)

#define TSI_EDID_TE_INPUT 0x1100
#define TSI_EDID_SELECT_STREAM 0x1102

struct TSI_DPRX_HW_CAPS_R_s {
  bool mst : 1;
  bool hdcp_1_x : 1;
  bool hdcp_2_x : 1;
  bool fec_8_10_b : 1;
  bool dsc_8_10_b : 1;
  bool reserved_1 : 1;
  bool three_lanes : 1;
  bool edp_link_rates_supported : 1;
  uint8_t mst_stream_count : 3;
  uint8_t reserved_2 : 5;
  uint8_t max_link_rate;
  bool force_link_config : 1;
  bool reserved_3 : 1;
  bool power_provision : 1;
  bool aux_swing_voltage_control : 1;
  bool custom_dp_rate : 1;
  bool custom_bit_rate : 1;
  bool fec_128_132_b : 1;
  bool dsc_128_132_b : 1;
};

static std::string send_receive(std::string_view cmd) {
  android::base::unique_fd sock(socket(AF_INET, SOCK_STREAM, 0));
  struct sockaddr_in serv_addr;
  if (sock.get() < 0) {
    ALOGE("Socket creation error");
    return "";
  }

  int port = 5000;
  const char *port_env = getenv("TSI_PORT");
  if (port_env != nullptr) {
    port = atoi(port_env);
  }

  serv_addr.sin_family = AF_INET;
  serv_addr.sin_port = htons(port);

  if (inet_pton(AF_INET, "127.0.0.1", &serv_addr.sin_addr) <= 0) {
    ALOGE("Invalid address/ Address not supported");
    return "";
  }

  if (connect(sock.get(), (struct sockaddr *)&serv_addr, sizeof(serv_addr)) <
      0) {
    ALOGE("Connection Failed to 127.0.0.1 proxy");
    return "";
  }

  size_t total_sent = 0;
  while (total_sent < cmd.length()) {
    ssize_t sent =
        send(sock.get(), cmd.data() + total_sent, cmd.length() - total_sent, 0);
    if (sent <= 0) {
      ALOGE("Failed to send command");
      return "";
    }
    total_sent += sent;
  }

  std::string response;
  char buffer[4096];
  while (true) {
    ssize_t valread = read(sock.get(), buffer, sizeof(buffer));
    if (valread <= 0)
      break;
    response.append(buffer, valread);
    if (!response.empty() && response.back() == '\n')
      break;
  }

  return response;
}

static uint32_t current_edid_stream = 0;
static uint32_t current_mst_sink_count = 1;

extern "C" {

TSI_RESULT TSI_MISC_GetErrorDescription(TSI_RESULT /*ErrorCode*/,
                                        char * /*ErrorString*/,
                                        unsigned int /*StringMaxLen*/) {
  return 0;
}

TSI_RESULT TSI_Init(TSI_VERSION_ID /*ClientVersion*/) {
  ALOGI("TSI_Init called");
  return TSI_SUCCESS;
}

TSI_RESULT TSI_Clean(void) { return TSI_SUCCESS; }

TSI_RESULT TSIX_DEV_RescanDevices(TSI_SEARCH_OPTIONS /*SearchOptions*/,
                                  TSI_DEVICE_CAPS /*RequiredCaps*/,
                                  TSI_DEVICE_CAPS /*UnallowedCaps*/) {
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_DEV_GetDeviceCount(void) { return 1; }

TSI_RESULT TSIX_DEV_GetDeviceName(TSI_DEVICE_ID /*DeviceID*/,
                                  char *DevNameString,
                                  unsigned int NameStringMaxLength) {
  snprintf(DevNameString, NameStringMaxLength, "Proxy_UCD");
  return TSI_SUCCESS;
}

TSI_HANDLE TSIX_DEV_OpenDevice(TSI_DEVICE_ID /*DeviceID*/, TSI_RESULT *Result) {
  if (Result)
    *Result = TSI_SUCCESS;
  return reinterpret_cast<TSI_HANDLE>(1ULL);
}

TSI_RESULT TSIX_DEV_CloseDevice(TSI_HANDLE /*Device*/) { return TSI_SUCCESS; }

TSI_RESULT TSIX_DEV_GetDeviceRoleCount(TSI_HANDLE /*Device*/) { return 1; }

TSI_RESULT TSIX_DEV_GetDeviceRoleName(TSI_HANDLE /*Device*/, int /*RoleIndex*/,
                                      char *RoleNameString,
                                      unsigned int RoleStringMaxLength) {
  snprintf(RoleNameString, RoleStringMaxLength,
           "USB-C, DP Alt Mode Source and Sink");
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_DEV_SelectRole(TSI_HANDLE /*Device*/, int RoleIndex) {
  ALOGI("TSIX_DEV_SelectRole RoleIndex=%d", RoleIndex);
  std::string cmd = "{\"cmd\": \"SELECT_ROLE\", \"role\": " +
                    std::to_string(RoleIndex) + "}\n";
  send_receive(cmd);
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_VIN_GetInputCount(TSI_HANDLE /*Device*/) { return 1; }

TSI_RESULT TSIX_VIN_GetInputName(TSI_HANDLE /*Device*/,
                                 TSI_INPUT_ID /*InputID*/,
                                 char *InputNameString,
                                 unsigned int NameStringMaxLen) {
  snprintf(InputNameString, NameStringMaxLen, "DP RX");
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_VIN_Disable(TSI_HANDLE /*Device*/) { return TSI_SUCCESS; }

TSI_RESULT TSIX_VIN_Select(TSI_HANDLE /*Device*/, TSI_INPUT_ID /*InputID*/) {
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_VIN_Enable(TSI_HANDLE /*Device*/, TSI_FLAGS /*Flags*/) {
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_TS_GetConfigItem(TSI_HANDLE /*Device*/,
                                 TSI_CONFIG_ID ConfigItemID,
                                 void *ConfigItemData,
                                 unsigned int ItemMaxSize) {
  ALOGI("TSIX_TS_GetConfigItem id=0x%x", ConfigItemID);

  auto safe_copy = [&](const void *src, size_t size) {
    size_t copy_size = std::min(size, (size_t)ItemMaxSize);
    if (copy_size > 0 && ConfigItemData != nullptr) {
      memcpy(ConfigItemData, src, copy_size);
    }
  };

  switch (ConfigItemID) {
  case TSI_DPRX_HW_CAPS_R: {
    std::string resp = send_receive("{\"cmd\": \"GET_CAPS\"}\n");
    if (!resp.empty()) {
      struct TSI_DPRX_HW_CAPS_R_s caps;
      memset(&caps, 0, sizeof(caps));
      if (resp.find("\"mst\": true") != std::string::npos)
        caps.mst = true;

      size_t pos = resp.find("\"mst_stream_count\":");
      if (pos != std::string::npos) {
        caps.mst_stream_count = atoi(resp.substr(pos + 19).c_str());
      }

      pos = resp.find("\"max_link_rate\":");
      if (pos != std::string::npos) {
        caps.max_link_rate = atoi(resp.substr(pos + 16).c_str());
      }

      safe_copy(&caps, sizeof(caps));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_DPRX_MST_SINK_COUNT: {
    std::string resp = send_receive("{\"cmd\": \"GET_MST_COUNT\"}\n");
    if (!resp.empty()) {
      uint32_t val = 0;
      size_t pos = resp.find("\"count\":");
      if (pos != std::string::npos) {
        val = atoi(resp.substr(pos + 8).c_str());
      }
      safe_copy(&val, sizeof(val));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_DPRX_MAX_LANES: {
    std::string resp = send_receive("{\"cmd\": \"GET_CAPS\"}\n");
    if (!resp.empty()) {
      uint32_t val = 4;
      size_t pos = resp.find("\"max_lanes\":");
      if (pos != std::string::npos)
        val = atoi(resp.substr(pos + 12).c_str());
      safe_copy(&val, sizeof(val));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_DPRX_MAX_LINK_RATE: {
    std::string resp = send_receive("{\"cmd\": \"GET_CAPS\"}\n");
    if (!resp.empty()) {
      uint32_t val = 30;
      size_t pos = resp.find("\"max_link_rate\":");
      if (pos != std::string::npos)
        val = atoi(resp.substr(pos + 16).c_str());
      safe_copy(&val, sizeof(val));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_DPRX_LT_LANE_COUNT_R: {
    std::string resp = send_receive("{\"cmd\": \"GET_LT\"}\n");
    if (!resp.empty()) {
      uint32_t val = 4;
      size_t pos = resp.find("\"lanes\":");
      if (pos != std::string::npos)
        val = atoi(resp.substr(pos + 8).c_str());
      safe_copy(&val, sizeof(val));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_DPRX_LT_RATE_R: {
    std::string resp = send_receive("{\"cmd\": \"GET_LT\"}\n");
    if (!resp.empty()) {
      uint32_t val = 30;
      size_t pos = resp.find("\"rate\":");
      if (pos != std::string::npos)
        val = atoi(resp.substr(pos + 7).c_str());
      safe_copy(&val, sizeof(val));
      return TSI_SUCCESS;
    }
    break;
  }
  case TSI_EDID_TE_INPUT: {
    std::string req = "{\"cmd\": \"GET_EDID\", \"stream_id\": " +
                      std::to_string(current_edid_stream) + "}\n";
    std::string resp = send_receive(req);
    if (!resp.empty()) {
      size_t pos = resp.find("\"edid\":");
      if (pos != std::string::npos) {
        size_t start_quote = resp.find("\"", pos + 7);
        if (start_quote != std::string::npos) {
          size_t start = start_quote + 1;
          size_t end = resp.find("\"", start);
          if (end != std::string::npos) {
            std::string hex = resp.substr(start, end - start);
            size_t bytes_to_copy =
                std::min((size_t)ItemMaxSize, hex.length() / 2);
            if (ConfigItemData != nullptr) {
              for (size_t i = 0; i < bytes_to_copy; i++) {
                std::string byteString = hex.substr(i * 2, 2);
                ((uint8_t *)ConfigItemData)[i] =
                    (uint8_t)strtol(byteString.c_str(), NULL, 16);
              }
            }
            return TSI_SUCCESS;
          }
        }
      }
    }
    break;
  }
  default:
    break;
  }

  // Fallback to zeros for other items
  if (ConfigItemData != nullptr && ItemMaxSize > 0) {
    memset(ConfigItemData, 0, ItemMaxSize);
  }
  return TSI_SUCCESS;
}

TSI_RESULT TSIX_TS_SetConfigItem(TSI_HANDLE /*Device*/,
                                 TSI_CONFIG_ID ConfigItemID,
                                 const void *ItemData, unsigned int ItemSize) {
  ALOGI("TSIX_TS_SetConfigItem id=0x%x", ConfigItemID);

  auto getUInt32 = [&](uint32_t &out) -> bool {
    if (!ItemData || ItemSize < sizeof(uint32_t)) {
      ALOGE("TSIX_TS_SetConfigItem: Invalid data or size (%u) for uint32_t",
            ItemSize);
      return false;
    }
    std::memcpy(&out, ItemData, sizeof(uint32_t));
    return true;
  };

  switch (ConfigItemID) {
  case TSI_FORCE_HOT_PLUG_STATE_W: {
    uint32_t val;
    if (getUInt32(val)) {
      std::string cmd =
          val ? "{\"cmd\": \"HPD_ASSERT\"}\n" : "{\"cmd\": \"HPD_DEASSERT\"}\n";
      send_receive(cmd);
    }
    break;
  }
  case TSI_DPRX_HPD_FORCE: {
    uint32_t val;
    if (getUInt32(val)) {
      if (val == (3 << 2)) {
        send_receive("{\"cmd\": \"HPD_ASSERT\"}\n");
      } else if (val == (2 << 2)) {
        send_receive("{\"cmd\": \"HPD_DEASSERT\"}\n");
      }
    }
    break;
  }
  case TSI_DPRX_MST_SINK_COUNT: {
    uint32_t val;
    if (getUInt32(val)) {
      current_mst_sink_count = val;
      std::string cmd =
          "{\"cmd\": \"SET_MST\", \"count\": " + std::to_string(val) + "}\n";
      send_receive(cmd);
    }
    break;
  }
  case TSI_DPRX_LINK_FLAGS: {
    uint32_t val;
    if (getUInt32(val)) {
      if (val & 0x01) {
        std::string cmd = "{\"cmd\": \"SET_MST\", \"count\": " +
                          std::to_string(current_mst_sink_count) + "}\n";
        send_receive(cmd);
      } else {
        send_receive("{\"cmd\": \"SET_MST\", \"count\": 0}\n");
      }
    }
    break;
  }
  case TSI_DPRX_MAX_LANES: {
    uint32_t val;
    if (getUInt32(val)) {
      std::string cmd =
          "{\"cmd\": \"SET_LANES\", \"lanes\": " + std::to_string(val) + "}\n";
      send_receive(cmd);
    }
    break;
  }
  case TSI_DPRX_MAX_LINK_RATE: {
    uint32_t val;
    if (getUInt32(val)) {
      std::string cmd = "{\"cmd\": \"SET_LINK_RATE\", \"rate\": " +
                        std::to_string(val) + "}\n";
      send_receive(cmd);
    }
    break;
  }
  case TSI_EDID_SELECT_STREAM: {
    uint32_t val;
    if (getUInt32(val)) {
      current_edid_stream = val;
      ALOGI("TSIX_TS_SetConfigItem: Selected EDID stream %u",
            current_edid_stream);
    }
    break;
  }
  case TSI_EDID_TE_INPUT: {
    if (ItemData && ItemSize > 0) {
      const uint8_t *bytes = (const uint8_t *)ItemData;
      std::string hex;
      hex.reserve(ItemSize * 2);
      char buf[3];
      for (unsigned int i = 0; i < ItemSize; i++) {
        snprintf(buf, sizeof(buf), "%02X", bytes[i]);
        hex += buf;
      }
      std::string cmd = "{\"cmd\": \"SET_EDID\", \"stream_id\": " +
                        std::to_string(current_edid_stream) + ", \"edid\": \"" +
                        hex + "\"}\n";
      send_receive(cmd);
      ALOGI("TSIX_TS_SetConfigItem: Sent SET_EDID for stream %u, %u bytes",
            current_edid_stream, ItemSize);
    }
    break;
  }
  default:
    break;
  }

  return TSI_SUCCESS;
}

} // extern "C"
