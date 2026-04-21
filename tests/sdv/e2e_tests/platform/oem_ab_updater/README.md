<!--
  Copyright (C) 2026 The Android Open Source Project
  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at
      http://www.apache.org/licenses/LICENSE-2.0
  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# SDV E2E OEM A/B Updater tests

These tests verify the OEM A/B Updater flows.

## How to run locally?

Ensure that a sdv_core_cf VM is running before the test is started.

The environment and the device must be started before running the tests. Launch
the SDV environment. For `sdv_core_cf-trunk_staging-userdebug`:

```bash
. build/envsetup.sh
lunch sdv_core_cf-trunk_staging-userdebug
```

The `oem_ab.img` and `oem_ab_metadata.img` files can be pulled either from ab/
or built locally with `m`

Create 1 VM and mount the additional OEM partitions:

Note: Refer to [README](https://source.corp.google.com/h/googleplex-android/platform/superproject/main/+/main:system/software_defined_vehicle/samples/oem_partition_update_client/README.md;drc=ae5029f6768adf9f2b345e41aeb15b0692f1d3ad) for details on OEM AB partions. The `oem_ab.img` is mounted twice because the `oem_ab` update feature works with alternating updates between an `a` and a `b` partition. Hence the `oem_ab_metadata.img` must be mounted last since it is expected to have `/dev/block/by-name/custom_2`.

```bash
cvd create --custom_partition_path="$OUT/oem_ab_a.img;$OUT/oem_ab_b.img;$OUT/oem_ab_metadata.img"
```

### Atest

```bash
atest SdvE2EOemAbUpdaterTest

atest SdvE2EOemAbUpdaterRebootTest
```

### CATBox

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520 out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-e2e-oem-ab-updater-test --{device1}serial 0.0.0.0:6520

NOTIFY_AS_NATIVE=0.0.0.0:6520 out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-e2e-oem-ab-updater-reboot-test --{device1}serial 0.0.0.0:6520
```