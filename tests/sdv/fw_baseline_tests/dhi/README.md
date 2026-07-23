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

# Device Host Interaction (DHI) tests

Created by EngProd team to verify the DHI interface works as intended.

Behind the scenes, the DHI interface interacts with the appropriate host to
handle the VM. Local, remote, and HW executions go through different paths.

However, the interface usage is completely transparent to the user and these
tests ensure it works in all supported environments.

1. Ensure all supported actions to handle the VM succeed.
2. Ensure devices retain their instance name when the VM has been re-booted.

## How to run locally?

Environment and devices must be started before running the tests. Launch SDV
environment. For `sdv_core_cf-trunk_staging-userdebug`:

```bash
source build/envsetup.sh
lunch sdv_core_cf-trunk_staging-userdebug
```

Create the number of VMs according to the ones required for the test.

### One VM

#### Atest

```
atest SdvFWBaselineDHIOneVMTest
```

#### CATBox

```
NOTIFY_AS_NATIVE=127.0.0.1:<PORT> out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-fw-baseline-dhi-1vm-test.xml --{device1}serial 127.0.0.1:<PORT> --mobly-config-file-name sdv_one_device_config_local.yaml
```

### Two VMs

#### Atest

```
atest SdvFWBaselineDHITwoVMTest
```

#### CATBox

```
NOTIFY_AS_NATIVE=127.0.0.1:<PORT_1>,127.0.0.1:<PORT_2> out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-fw-baseline-dhi-2vm-test.xml --{device1}serial 127.0.0.1:<PORT_1> --{device2}serial 127.0.0.1:<PORT_2> --mobly-config-file-name sdv_two_devices_config_local.yaml
```

## Test name in CI/CD

- `sdv/tfw_baseline/dhi_test`
