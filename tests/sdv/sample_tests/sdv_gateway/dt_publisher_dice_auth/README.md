
## Test Execution

Read [SDV Testing instructions](/platform_testing/tests/sdv/README.md) for detailed information.

### Setup

```bash
#-----------------------------------------------------------------------------------------
# 1st Terminal
# Lunch and Build
source build/envsetup.sh && lunch sdv_ivi_cf-trunk_staging-userdebug
cvd reset -y ; (yes | cvd rm) ; cvd clear
m installclean ; m ; m catbox

# Create IVI VM
# For DT Publisher Dice Auth with UDS Certificate Test
cvd create --config=sdv_ivi_instance1 --extra_kernel_cmdline=androidboot.sdv.vvmfactorytrust=00

# Create IVI VM
# For DT Publisher Dice Auth with Factory Trust Test
cvd create  --config=sdv_ivi_instance1

#-----------------------------------------------------------------------------------------
# 2nd Terminal
# Lunch and Build
source build/envsetup.sh && lunch sdv_core_cf-trunk_staging-userdebug
m installclean ; m ; m catbox

# Create Core VM
# For DT Publisher Dice Auth with UDS Certificate Test
cvd create --config=sdv_core_instance2 --extra_kernel_cmdline=androidboot.sdv.vvmfactorytrust=00

# Create Core VM
# For DT Publisher Dice Auth with Factory Trust Test
cvd create  --config=sdv_core_instance2

```

### Mobly test execution

```bash
atest DtPublisherDiceAuthUdsCertTest
```

```bash
atest DtPublisherDiceAuthFactoryTrustTest
```

### CATBox test execution

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520,0.0.0.0:6521 ./tools/catbox-tradefed run commandAndExit \
    sdv-sample-dt-publisher-dice-auth-uds-cert-test \
    --{device1}serial 0.0.0.0:6520 --{device2}serial 0.0.0.0:6521
```

```bash
NOTIFY_AS_NATIVE=0.0.0.0:6520,0.0.0.0:6521 ./tools/catbox-tradefed run commandAndExit \
    sdv-sample-dt-publisher-dice-auth-factory-trust-test \
    --{device1}serial 0.0.0.0:6520 --{device2}serial 0.0.0.0:6521
```

## CI/CD execution

- Name: `sdv/sample/dt_publisher_dice_auth_uds_cert_test`
- Name: `sdv/sample/dt_publisher_dice_auth_factory_trust_test`
