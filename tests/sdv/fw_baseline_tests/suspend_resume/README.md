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

# Suspend Resume Baseline tests

Created for verifying the suspend/resume testing flow.

This test ensures the reliability and stability of the suspend/resume testing
infrastructure.

The test verifies:

  1. Basic suspend and resume functionality.
  2. Suspend and resume with a short idle period to ensure CI/CD support of
     complex scenarios.

These tests work on both HW and CF. They can be run locally and in CI/CD without
modifications.

### One VM

#### Atest

```
atest SdvFwBaselineSuspendResumeOneVMTest
```

#### CATBox

```
NOTIFY_AS_NATIVE=127.0.0.1:<PORT> out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-fw-baseline-suspend-resume-one-vm-test.xml --{device1}serial 127.0.0.1:<PORT> --mobly-config-file-name sdv_one_device_config_local.yaml
```

### Two VMs

#### Atest

```
atest SdvFwBaselineSuspendResumeTwoVMTest
```

#### CATBox

```
NOTIFY_AS_NATIVE=127.0.0.1:<PORT_1>,127.0.0.1:<PORT_2> out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-fw-baseline-suspend-resume-two-vm-test.xml --{device1}serial 127.0.0.1:<PORT_1> --{device2}serial 127.0.0.1:<PORT_2> --mobly-config-file-name sdv_two_devices_config_local.yaml
```

## Test name in CI/CD

- `sdv/tfw_baseline/suspend_resume_test`
- `sdv/tfw_baseline/suspend_resume_test`
