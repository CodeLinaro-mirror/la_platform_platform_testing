# Sample: SDV Authorization Enforcement Integration Test

This integration test (`sdv_sample_authz_test.py`) verifies Authorization Enforcement (`sdv.authz.enable=true/false`) across the distributed Software Defined Vehicle Service Discovery Mesh on non-root `user` builds.

## Test Execution Architecture

Because this test verifies production `user` builds where `adb root` is disabled, service bundle startup is orchestrated directly by the internal OS kernel via prebuilt orchestrator configurations (`vm_authz_test_orch_config.textproto`).

### Setup & Compilation

```bash
source build/envsetup.sh && lunch aosp_cf_x86_64_sdv_core-trunk_staging-user

m installclean && m && m catbox
cvd reset -y
cvd clear
```

### Virtual Machine Launch (Unlocked Test Harness Mode)

```bash
cvd create \
      --report_anonymous_usage_stats=y \
      --config=sdv_core_instance1 \
      --display0=width=1920,height=720 \
      --gpu_mode=guest_swiftshader \
      --extra_bootconfig_args="androidboot.sdv.instance_name=instance1 androidboot.sdv.boot_mode=unlocked" \
      --extra_kernel_cmdline="androidboot.sdv.orchestrator_config_path=/product/etc/orch/vm_authz_test_orch_config.textproto"
```

### Running the Test via Atest (Mobly Runner)

```bash
atest SdvSampleAuthzTest
```

### Running the Test via CATBox (Automotive Test Suite)

```bash
NOTIFY_AS_NATIVE=127.0.0.1:6520 catbox-tradefed run commandAndExit \
  sdv-sample-authz-enforcement-test \
  --{device1}serial 127.0.0.1:6520
```