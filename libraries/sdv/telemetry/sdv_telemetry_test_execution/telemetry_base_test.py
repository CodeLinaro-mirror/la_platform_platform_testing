# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

import contextlib
from datetime import datetime, timedelta, timezone
import os
from pathlib import Path
import re
import tempfile
from typing import Any, Callable, ContextManager, Iterator, List, Optional, TypeVar
from typing import Dict, Union

from mobly import asserts
from mobly.controllers.android_device import AndroidDevice
from sdv_telemetry_test_execution.build_flags import ensure_build_flags_service_registered
from sdv_telemetry_test_execution.simulation_result import ParsedReport, ReportEntry, SimulationResult
from sdv_telemetry_test_execution.telemetry_utils import decode_report_payload, parse_binary_report, shlex_join
from sdv_test_fw.device import sdv_device
from sdv_test_fw.device.sdv_property import SdvDeviceProperty
from sdv_test_fw.test_execution import sdv_base_test

T = TypeVar('T')


class SdvTelemetryBaseTestClass(sdv_base_test.SdvBaseTestClass):
    TELEMETRY_SERVICE_LOG_TAG = 'SdvTelemetryService'

    CORE_SIMULATOR_BINARY = 'sdv_telemetry_simulator'
    IVI_SIMULATOR_BINARY = 'sdv_ivi_telemetry_simulator'

    DEFAULT_SIMULATION_DIR = Path('/data/local/tmp/')

    _class_resource_stack: Optional[contextlib.ExitStack] = None
    _test_resource_stack: Optional[contextlib.ExitStack] = None

    def setup_class(self) -> None:
        super().setup_class()

        self._class_resource_stack = contextlib.ExitStack()

        for device in self.get_device_list().values():
            ensure_build_flags_service_registered(device)

    def setup_test(self) -> None:
        super().setup_test()

        self._test_resource_stack = contextlib.ExitStack()

    def teardown_test(self) -> None:
        # `self._test_resource_stack` may be `None` if `setup_test` fails.
        if self._test_resource_stack is not None:
            self._test_resource_stack.close()
            self._test_resource_stack = None

        super().teardown_test()

    def teardown_class(self) -> None:
        # `self._class_resource_stack` may be `None` if `setup_class` fails.
        if self._class_resource_stack is not None:
            self._class_resource_stack.close()
            self._class_resource_stack = None

        super().teardown_class()

    def enter_class_context(self, cm: ContextManager[T]) -> T:
        """Enter the provided ContextManager and automatically close it during class teardown."""
        return self._class_resource_stack.enter_context(cm)

    def enter_context(self, cm: ContextManager[T]) -> T:
        """Enter the provided ContextManager and automatically close it during test teardown."""
        return self._test_resource_stack.enter_context(cm)

    def add_class_cleanup(self, callback: Callable[[], None]):
        """Run the provided callback during class teardown."""
        return self._class_resource_stack.callback(callback)

    def add_cleanup(self, callback: Callable[[], None]):
        """Run the provided callback during test teardown."""
        return self._test_resource_stack.callback(callback)

    @contextlib.contextmanager
    def create_temp_dir(
        self, device: sdv_device.SdvDevice, parent: Optional[Path] = None
    ) -> Iterator[Path]:
        """Creates a temporary directory.

        The directory is automatically deleted when it goes out of scope.

        Args:
          device: The device to create the directory on.
          parent: Optional parent directory on the device.

        Returns:
          A context manager that creates a directory and returns its path.
        """
        temp_dir = None
        try:
            cmd = ['mktemp', '-d']
            if parent:
                cmd.extend(['-p', str(parent)])
            temp_dir = Path(device.adb().execute_shell_command(shlex_join(cmd)))
            yield temp_dir
        finally:
            if temp_dir is not None:
                device.adb().execute_shell_command(
                    shlex_join(['rm', '-rf', str(temp_dir)])
                )

    @contextlib.contextmanager
    def create_host_temp_file(self) -> Iterator[Path]:
        """Creates a temporary file on the host.

        The file is automatically deleted when it goes out of scope.

        Returns:
          A context manager that creates a file and returns its path.
        """
        temp_file = None
        try:
            fd, temp_file = tempfile.mkstemp()
            os.close(fd)
            yield Path(temp_file)
        finally:
            if temp_file is not None:
                os.remove(temp_file)

    # TODO(b/395067075): Update all tests to work with authz enabled
    @contextlib.contextmanager
    def disable_authz(self, device: sdv_device.SdvDevice) -> Iterator[None]:
        """Disables authz.

        Authz status is automatically restored when the returned context manager
        exits.

        Returns:
          A context manager that disables authz while it is active.
        """

        original_value = None
        try:
            original_value = device.adb().prop.get(
                SdvDeviceProperty.AUTHZ_ENABLE
            )
            device.adb().log().info(
                f'Saving original {SdvDeviceProperty.AUTHZ_ENABLE.value} value:'
                f' {original_value}'
            )

            device.adb().prop.set(SdvDeviceProperty.AUTHZ_ENABLE, 'false')

            yield
        finally:
            if original_value is not None:
                device.adb().log().info(
                    f'Restoring {SdvDeviceProperty.AUTHZ_ENABLE.value} to'
                    f' {original_value}'
                )
                device.adb().prop.set(
                    SdvDeviceProperty.AUTHZ_ENABLE, original_value
                )

    def get_simulator_binary(self, device: sdv_device.SdvDevice) -> str:
        """Returns the simulator binary for the given device."""
        if device.info.is_ivi:
            return self.IVI_SIMULATOR_BINARY
        else:
            return self.CORE_SIMULATOR_BINARY

    def get_uptime(self, device: sdv_device.SdvDevice) -> timedelta:
        """Returns the device uptime as a timedelta."""
        # The file contains two numbers separated by a space, the first of which
        # is the uptime as a float.
        # https://man7.org/linux/man-pages/man5/proc_uptime.5.html
        uptime_file = device.adb().read_file('/proc/uptime')
        return timedelta(seconds=float(uptime_file.split(' ')[0]))

    def get_time(self, device: sdv_device.SdvDevice) -> datetime:
        """Returns the device UTC time as a datetime object."""
        epoch_str = device.adb().execute_shell_command('date +%s.%N')
        return datetime.fromtimestamp(float(epoch_str.strip()), tz=timezone.utc)

    def run_simulation(
        self,
        *,
        device: sdv_device.SdvDevice,
        simulation_dir: Path = DEFAULT_SIMULATION_DIR,
        simulation_time: timedelta,
        metrics_config_file_names: Optional[List[str]] = None,
        publisher_config_file_names: Optional[List[str]] = None,
        simulation_actions_file_name: Optional[str] = None,
        max_report_count: Optional[int] = None,
        parse_reports: bool = True,
        descriptor_protos: Optional[
            Union[List[Any], Dict[str, List[Any]]]
        ] = None,
    ) -> SimulationResult:
        """Constructs and runs the simulation command.

        Metrics configs, publisher configs and simulation actions provided
        should be stored in the simulation_dir.
        """
        if parse_reports and descriptor_protos is None:
            raise ValueError(
                'descriptor_protos must be provided when parse_reports is True'
            )

        cd_cmd = shlex_join(['cd', str(simulation_dir)])
        simulation_out_dir = self.enter_context(
            self.create_temp_dir(device, parent=simulation_dir)
        )

        if metrics_config_file_names and publisher_config_file_names:
            mode = 'full-simulation'
        elif metrics_config_file_names:
            mode = 'telemetry-client'
        elif publisher_config_file_names:
            mode = 'simulation-publishers'
        else:
            raise ValueError(
                'Must provide at least one of metrics_config_file_names or'
                ' publisher_config_file_names'
            )

        args = [
            self.get_simulator_binary(device),
            '--max-simulation-time',
            f'seconds:{simulation_time.total_seconds()}',
            mode,
            '--output-directory',
            str(simulation_out_dir),
        ]

        if metrics_config_file_names:
            args.extend(['--metrics-configs'] + metrics_config_file_names)

        if publisher_config_file_names:
            args.extend(['--publisher-configs'] + publisher_config_file_names)

        if simulation_actions_file_name:
            args.extend(['--simulation-actions', simulation_actions_file_name])

        if max_report_count is not None:
            args.extend(['--max-report-count', str(max_report_count)])

        cmd = shlex_join(args)
        full_cmd = f'{cd_cmd} && {cmd}'

        device.adb().log().info(f'Starting Simulator in {mode} mode')
        device.adb().execute_shell_command(full_cmd)
        device.adb().log().info('Simulation finished')

        return self._process_reports(
            device=device,
            simulation_out_dir=simulation_out_dir,
            parse_reports=parse_reports,
            descriptor_protos=descriptor_protos,
        )

    def _process_reports(
        self,
        device: sdv_device.SdvDevice,
        simulation_out_dir: Path,
        parse_reports: bool,
        descriptor_protos: Optional[
            Union[List[Any], Dict[str, List[Any]]]
        ] = None,
    ) -> SimulationResult:
        simulation_result = SimulationResult()

        reports_dir = simulation_out_dir / 'reports'
        ls_output = (
            device.adb()
            .execute_shell_command(shlex_join(['ls', '-1q', str(reports_dir)]))
            .strip()
        )
        all_files = ls_output.splitlines() if ls_output else []

        for f in all_files:
            if not f.endswith('.pb'):
                continue

            match = re.match(r'^([^_]+)_(.+)_([0-9]+)_([^_]+)[.]pb$', f)
            if not match:
                asserts.fail(f'Could not parse report filename: {f}')

            config_uuid, report_name, report_number, report_uuid = (
                match.group(1),
                match.group(2),
                int(match.group(3)),
                match.group(4),
            )

            if not parse_reports:
                simulation_result.reports[config_uuid][report_name].append(
                    ReportEntry(report_number=report_number, parsed_report=None)
                )
                continue

            path = reports_dir / f
            host_path = self.pull_file(device, path)
            report_msg = parse_binary_report(host_path)

            asserts.assert_equal(
                report_msg.metrics_config_uuid,
                config_uuid,
                f'Metrics report {f} contains mismatching metrics config uuid'
                f' {report_msg.metrics_config_uuid}',
            )
            asserts.assert_equal(
                report_msg.report_config_name,
                report_name,
                f'Metrics report {f} contains mismatching report name'
                f' {report_msg.report_config_name}',
            )
            asserts.assert_equal(
                report_msg.report_number,
                report_number,
                f'Metrics report {f} contains mismatching report number'
                f' {report_msg.report_number}',
            )
            asserts.assert_equal(
                report_msg.report_uuid,
                report_uuid,
                f'Metrics report {f} contains mismatching report uuid'
                f' {report_msg.report_uuid}',
            )

            if isinstance(descriptor_protos, dict):
                descriptors = descriptor_protos.get(config_uuid)
            else:
                descriptors = descriptor_protos

            payload = decode_report_payload(descriptors, report_msg)

            parsed_report = ParsedReport(report=report_msg, payload=payload)
            entry = ReportEntry(report_number, parsed_report)
            simulation_result.reports[config_uuid][report_name].append(entry)

        return simulation_result

    def _android_device(self, device: sdv_device.SdvDevice) -> AndroidDevice:
        """Access mobly's AndroidDevice controller directly.

        For methods not yet exposed by the SDV test framework, we need to access
        mobly's underlying AndroidDevice controller.
        """
        return device.adb()._SdvDeviceAdb__android_device

    def pull_file(
        self,
        device: sdv_device.SdvDevice,
        device_path: Path,
    ) -> Path:
        """Pulls file from the device to the test host machine.

        Returns:
          Path to the pulled temporary file on the host machine.
        """

        host_path = self.enter_class_context(self.create_host_temp_file())
        device.adb().pull([str(device_path), str(host_path)])
        return host_path
