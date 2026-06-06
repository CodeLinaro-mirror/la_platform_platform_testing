# Sample: CUJ-CORE-031

## Test Execution

Read [SDV Testing instructions](/platform_testing/tests/sdv/README.md) for detailed information.

### Setup

```bash
# Userdebug/Eng/User build flavors, select one or the other
source build/envsetup.sh && lunch sdv_core_cf-trunk_staging-userdebug # Userdebug
source build/envsetup.sh && lunch sdv_core_cf-trunk_staging-eng # Eng
source build/envsetup.sh && lunch sdv_core_cf-trunk_staging-user # User

# Clean up
cvd reset -y ; (yes | cvd rm) ; cvd clear

# Build up
m installclean ; m ; m catbox

# Create 2 VMs (The test script will handle orchestration config and rebooting)
cvd create --config=sdv_core_instance1 --extra_bootconfig_args="androidboot.sdv.boot_mode=unlocked androidboot.sdv.instance_name=instance1"
cvd create --config=sdv_core_instance2 --extra_bootconfig_args="androidboot.sdv.boot_mode=unlocked androidboot.sdv.instance_name=instance2"
```

### Mobly test execution

```bash
atest SdvSampleCujCore31Test
```

### CATBox test execution

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520,0.0.0.0:6521 catbox-tradefed run commandAndExit \
    sdv-sample-cuj-core-31-test \
    --{device1}serial 0.0.0.0:6520 --{device2}serial 0.0.0.0:6521
```
