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

# E2E: Rlimits scheduling test

## Overview

This test automates
[the Rlimit enforcement service bundle sample](/system/software_defined_vehicle/samples/service_bundles_lifecycle/rlimit_enforcement/README.md)
that verifies Linux rlimit ceiling overrides (`CAP_SYS_NICE`) and unprivileged runtime two-way dynamic priority adjustments (`RLIMIT_NICE` and `RLIMIT_RTPRIO`).

> **Note**: This test suite and its test presets (`lifecycle_test_presets.textproto`) are designed for testing rlimit scenarios and are **not intended for production use**. OEMs should configure production presets tailored to their specific system limits.

## Prerequisites (Booting the VM)

To run this test successfully, the virtual machine or device must be booted with the `ro.boot.sdv.lifecycle.config_path` boot property pointing to the test presets configuration inside the sample APEX. Otherwise, the test will fail during setup.

When launching a Cuttlefish emulator locally using `cvd create`, provide the `--extra_kernel_cmdline` parameter with the `androidboot.` prefix (which init automatically translates into the `ro.boot.` system property):

```bash
cvd create --extra_kernel_cmdline="androidboot.sdv.lifecycle.config_path=/system/etc/scheduling/lifecycle_test_presets.textproto"
```

In CI environments, ensure the boot property `ro.boot.sdv.lifecycle.config_path` is configured to point to `/system/etc/scheduling/lifecycle_test_presets.textproto`.

## Test Execution

Read [SDV Testing instructions](/vendor/google_testing/software_defined_vehicle/README.md) for detailed information.

### Mobly

```bash
atest SdvE2EServiceBundleRlimitsSchedulingTest
```

### CATBox

```bash
NOTIFY_AS_NATIVE=127.0.0.1:6520 catbox-tradefed run commandAndExit \
    sdv-e2e-service-bundle-rlimits-scheduling-test \
    --{device1}serial 127.0.0.1:6520
```

## CI/CD execution

- Name: `sdv/e2e/service_bundle_rlimits_scheduling_test`
