# Python Flag Helper for Tests

This directory contains the Python implementation of the Android platform
flag-helper framework for Python tests. It allows Python tests to conditionally
skip test cases based on `aconfig` feature flags, similar to the Java
`CheckFlagsRule`.

## How It Works

The flag helper determines flag values based on their permissions (read-only
versus read-write) and conditionally skips decorated test cases.

### 1. Read-Only Flags

Values are read from static `aconfig` proto files bundled with the Python
executable. Flag values are determined at build time.

### 2. Read-Write Flags

Values are dynamically queried from the connected Android device at runtime.

**Device Query Requirements**: The framework will only perform a dynamic query
on the connected device if **all** of the following conditions are met:

1.  The test must be executed with an active Mobly `AndroidDevice` object passed
    to the framework (typically as `self.dut` in a Mobly test class). Refer to
    [Specifying the Mobly Android Device](#mobly-android-device) for more
    details.
2.  The device SDK version must be 36 or higher (Android B+).
3.  The device's build type must not be `user` (it must be `userdebug` or `eng`)
    because executing `aflags list` requires root permission.

If any of these requirements are not met, the framework gracefully falls back to
the static default value parsed from the bundled proto resources.

### 3. Runner Compatibility

The framework automatically detects the active Python test runner and raises the
appropriate skip exception:

- **Under Mobly**: Raises `mobly.signals.TestSkip`.
- **Under standard `unittest`**: Raises standard `unittest.SkipTest`.

---

## Usage

### Step 1: Package Flags

To make flags available to the decorators at runtime, package them with the
Python executable using one of the following two approaches:

> [!NOTE] Always use a wrapper Python library in `Android.bp` to package the
> data files to ensure these files are not directly exposed in test suites.

#### Approach 1: Compile Real Aconfig Flags (Recommended)

Compile the real release configuration for Android and package it as a Python
host library:

1.  **Define an `aconfig_declarations` target and a `python_library_host` in
    `Android.bp`**:

    ```blueprint
    aconfig_declarations {
        name: "my_flags",
        package: "com.my.package",
        container: "system",
        srcs: ["my_flags.aconfig"],
    }

    java_aconfig_library {
        name: "my_flags_java",
        aconfig_declarations: "my_flags",
    }

    aconfig_declarations_group {
        name: "my-flags-group",
        java_aconfig_libraries: [
            "my_flags_java",
        ],
    }

    python_library_host {
        name: "my-flags-py-lib",
        device_common_data: [
            ":my-flags-group{.combined_proto}",
        ],
    }
    ```

2.  **Add the Python library as a dependency of your test**:

    ```blueprint
    python_test_host {
        name: "my-python-test",
        ...
        libs: [
            "my-flags-py-lib",
        ],
    }
    ```

---

#### Approach 2: Package `.textproto` Files in a Python Library (Test Only)

Directly write and bundle flags in a `.textproto` file if these flags are only
used for testing. These flags must be `READ_ONLY` because they cannot be
retrieved from a device.

1.  **Create a `.textproto` file** (e.g., `testdata/my-ro-flags.textproto`):

    ```protobuf
    parsed_flag {
      package: "com.my.package"
      name: "my_readonly_enabled_flag"
      namespace: "my_namespace"
      description: "A mock read-only flag for testing"
      bug: "<none>"
      state: ENABLED
      permission: READ_ONLY
    }
    ```

2.  **Define a Python wrapper library in `Android.bp` to package the data
    files**:

    ```blueprint
    python_library_host {
        name: "my-ro-flags-py-lib",
        data: [
            "testdata/my-ro-flags.textproto",
        ],
    }
    ```

3.  **Add the library dependency to your test target via `libs`**:

    ```blueprint
    python_test_host {
        name: "my-python-test",
        ...
        libs: [
            "my-ro-flags-py-lib",
        ],
    }
    ```

---

### Step 2: Decorating Your Tests

Decorate test methods with `@RequiresFlagsEnabled` or `@RequiresFlagsDisabled`
using the full flag name (`{package}.{name}`):

```python
from android.platform.test.flag import RequiresFlagsEnabled, RequiresFlagsDisabled
import unittest

class MyTestSuite(unittest.TestCase):

    @RequiresFlagsEnabled(["com.my.package.my_readonly_enabled_flag"])
    def test_feature_new_behavior(self):
        self.assertTrue(True)

    @RequiresFlagsDisabled(["com.my.package.my_readonly_enabled_flag"])
    def test_feature_legacy_behavior(self):
        self.assertTrue(True)
```

#### Specifying the Mobly Android Device {:mobly-android-device}

To query read-write flags from a connected device, the decorators look for the
`AndroidDevice` object on the test class instance (`self`):

1.  **Default Device Attribute**: By default, the decorators assume the
    `AndroidDevice` object is stored in an attribute named `dut` (i.e.,
    `self.dut`):

    ```python
    from android.platform.test.flag import RequiresFlagsEnabled
    from mobly import base_test

    class MyMoblyTest(base_test.BaseTestClass):

        def setup_class(self):
            # The decorator will automatically use self.dut
            self.dut = self.register_controller(android_device)[0]

        @RequiresFlagsEnabled(["com.my.package.readwrite_flag"])
        def test_dynamic_behavior(self):
            pass
    ```

2.  **Custom Device Attribute**: If your `AndroidDevice` object is stored under
    a different attribute name (e.g., `self.my_device` or `self.phone`), pass
    that attribute name to the `device_name` parameter:

    ```python
    from android.platform.test.flag import RequiresFlagsEnabled
    from mobly import base_test

    class MyMoblyTest(base_test.BaseTestClass):

        def setup_class(self):
            self.phone = self.register_controller(android_device)[0]

        @RequiresFlagsEnabled(
            ["com.my.package.readwrite_flag"],
            device_name="phone"
        )
        def test_dynamic_behavior(self):
            pass
    ```

## Running Tests

### Aflags Unit Tests

```bash
atest aflags-feature-flag-test
```

### Host Unit Tests (No Device Dependency)

Tests verifying static read-only flags:

```bash
atest python-flag-annotation-unittest
```

### Device Integration Tests (Mock Device)

Tests verifying dynamic read-write flags:

```bash
atest python-flag-annotation-test
```
