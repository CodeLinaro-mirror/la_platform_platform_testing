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
# Baseline: Process Terminate tests

## Overview

This test used to verify the termination of subprocess is working as expected:

1. Ensure devices are online and have booted successfully.
2. Run subprocess in device and kill the process.
3. Verify process is removed and pid is also gone.

## Test Execution

Read [SDV Testing instructions](/vendor/google_testing/software_defined_vehicle/README.md) for detailed information.

#### Atest

```
atest SdvFWBaselineProcessTerminateTest
```

#### CATBox

```
NOTIFY_AS_NATIVE=0.0.0.0:6520 ./tools/catbox-tradefed run commandAndExit sdv-fw-baseline-process-terminate-test --{device1}serial 0.0.0.0:6520
```

## Test name in CI/CD

- `sdv/tfw_baseline/process_terminate_test`