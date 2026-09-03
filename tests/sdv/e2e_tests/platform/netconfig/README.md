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

# SDV Platform network configuration test

Test that network configuration is correct with following checks:

* Check for existence of VLAN 'sdv_rpc' in sdv_rpc_ns
* Check for existence of VLAN 'sdv_dt' in sdv_dt_ns
* Check for existence of VLAN 'sd_mesh' in sd_mesh_ns
* Check network namespaces for SD, DT, and RPC exist
* Verifying port range for RPC and DT

## Test Execution

Read [SDV Testing instructions](/vendor/google_testing/software_defined_vehicle/README.md) for detailed information.

### Mobly

```
atest SdvE2EPlatformNetconfigTest
```

### CATBox

```
NOTIFY_AS_NATIVE=0.0.0.0:6520 ./tools/catbox-tradefed run commandAndExit sdv-e2e-platform-netconfig-test --{device1}serial 0.0.0.0:6520
```

## CI/CD execution

Name: `sdv/e2e/netconfig_test`
