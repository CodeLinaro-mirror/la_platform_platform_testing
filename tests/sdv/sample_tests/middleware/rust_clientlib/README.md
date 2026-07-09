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

# SDV Middleware Rust Clientlib Integration Test

## Overview

This test automates the scenarios described in the [SDV Middleware Rust Clientlib sample](/system/software_defined_vehicle/samples/middleware/rust_clientlib/README.md).

It validates cross-VM pub/sub and RPC communication between a Publisher and a Consumer using the Rust clientlib framework across an SDV Core VM and an SDV IVI VM.

## Test Execution

### Setup

To execute this test, you need to spin up two Cuttlefish Virtual Machines: one SDV Core VM and one SDV IVI VM, using different `OUT_DIR` variables to avoid port and image conflicts.

#### 1. Create SDV IVI VM (Device 1)

In a new terminal:

```bash
export OUT_DIR=out_ivi
source build/envsetup.sh
lunch sdv_ivi_cf-trunk_staging-userdebug

# Clean up any old cuttlefish instances
cvd reset -y ; (yes | cvd rm) ; cvd clear

# Build the system image
m

# Run the device
cvd create -base_instance_num=1 --config=sdv_ivi_instance1
```

#### 2. Create SDV Core VM (Device 2)

In a separate terminal, using a distinct output directory (the default one):

```bash
source build/envsetup.sh
lunch aosp_cf_x86_64_sdv_core-trunk_staging-userdebug

# Build the system image
m

# Run the device (applying graphical workaround for SwiftShader crashes on Core)
cvd create -base_instance_num=2 --config=sdv_core_instance2 --gpu_mode=guest_swiftshader
```

### Test Details

The test will automatically execute two test cases:

1. `test_consumer_native_core_and_producer_native_ivi`: Runs the consumer natively on Core and the producer natively on IVI.
2. `test_consumer_native_ivi_and_producer_sb_core`: Runs the consumer natively on IVI and the producer as a Service Bundle on Core.

### Mobly Test Execution

Once both VMs are booted and online, you can trigger the integration test from the SDV Core environment terminal:

```bash
atest SdvSampleMiddlewareRustClientlibTest
```

### CATBox Test Execution

```bash
NOTIFY_AS_NATIVE=127.0.0.1:6520,127.0.0.1:6521 catbox-tradefed run commandAndExit \
    sdv-sample-mw-rust-clientlib-test \
    --{device1}serial 127.0.0.1:6520 \
    --{device2}serial 127.0.0.1:6521
```

## CI/CD Execution

- Name: `v2/aaos-bi-engprod/vm_ivi_core/sdv/sample/middleware_rust_clientlib_test`
