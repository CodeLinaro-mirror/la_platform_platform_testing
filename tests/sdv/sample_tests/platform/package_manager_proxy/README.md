# Sample: Package Manager Proxyd Test

## Test Execution

Read [SDV Testing instructions](/platform_testing/tests/sdv/README.md) for detailed information.

### Setup

```bash
source build/envsetup.sh && lunch sdv_ivi_cf-trunk_staging-userdebug

# Clean up
cvd reset -y ; (yes | cvd rm) ; cvd clear

# Build up
m installclean ; m ; m catbox

# Create an IVI VM
cvd create --config=sdv_ivi_instance1
```

### Mobly test execution

```bash
atest SdvSamplePackageManagerProxydTest
```

### CATBox test execution

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520 catbox-tradefed run commandAndExit \
    sdv-sample-package-manager-proxyd-test \
    --{device1}serial 0.0.0.0:6520
```
