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

# End-to-end test: ADB remount

This test verifies that `adb remount` functionality is working correctly on SDV devices.
It confirms that:
1. `adb remount` succeeds
2. Readonly partitions become writable (specifically `/system`).
3. Writes persist across reboots

## Test Execution

### atest

```
atest SdvE2EAdbRemountTest
```

### CATBox

```
m catbox && NOTIFY_AS_NATIVE=0.0.0.0:6520 $ANDROID_BUILD_TOP/out/host/linux-x86/catbox/android-catbox/tools/catbox-tradefed run commandAndExit sdv-e2e-adb-remount-test --{device1}serial 0.0.0.0:6520
```

### CI/CD

Name: `sdv/e2e/adb_remount_test`
