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

# VVM Trust Store Partition Test

This test verifies that the `/vvmtruststore` block devices that are expected in
SDV VMs run with Cuttlefish are present.

Note: the `/vvmtruststore` partition is not yet supported in CI/CD and this test
has been created to verify that the infrastructure works once supported. It will
be moved to E2E once it has been completed and enabled.

## Setup

The test requires a single Cuttlefish VM. SDV Core, SDV Media or IVI.

Read
[SDV Testing instructions](/vendor/google_testing/software_defined_vehicle/README.md)
for detailed information.

### Run with atest

```bash
atest SdvE2EVVMTrustStorePartitionTest
```

### Run with CATBox

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520 ./out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-e2e-vvmtruststore-partition-test --{device1}serial 0.0.0.0:6520
```

### Test in CI/CD

TODO: This test does not run in CI/CD yet, it will be used to verify the
vvmtrustore setup once supported. (See b/371919385)
