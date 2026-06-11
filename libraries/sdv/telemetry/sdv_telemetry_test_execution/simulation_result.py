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

from collections import defaultdict
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Dict, List, Optional

from mobly import asserts
from system.software_defined_vehicle.telemetry.proto.metrics_configuration.metrics_configuration_pb2 import MetricsReport


@dataclass(frozen=True)
class ParsedReport:
    report: MetricsReport
    payload: Any


@dataclass(frozen=True)
class ReportEntry:
    report_number: int
    parsed_report: Optional[ParsedReport] = None

    def assert_is_parsed(self, config_uuid: str, report_name: str) -> None:
        asserts.assert_is_not_none(
            self.parsed_report,
            f"Report {report_name} number {self.report_number} for config"
            f" {config_uuid} was generated but not parsed. Ensure"
            " parse_reports=True was used when running the simulation.",
        )


class SimulationResult:

    def __init__(self, simulation_out_dir: Path):
        self.simulation_out_dir = simulation_out_dir
        # reports[config_uuid][report_name] = List[ReportEntry]
        self.reports: defaultdict[str, defaultdict[str, List[ReportEntry]]] = (
            defaultdict(lambda: defaultdict(list))
        )

    def get_total_report_count(self) -> int:
        """Returns the total number of reports generated across all metrics configs."""
        return sum(
            len(entries)
            for by_report_name in self.reports.values()
            for entries in by_report_name.values()
        )

    def get_report_count(self, config_uuid: str, report_name: str) -> int:
        """Returns the total number of reports generated for a given config and name"""
        return len(self.reports[config_uuid][report_name])

    def get_reports_all(
        self,
        config_uuid: str,
        report_name: str,
        expected_count: Optional[int] = None,
    ) -> List[ParsedReport]:
        """Returns a list of parsed reports for a given config and name.

        Optional parameter expected_count verifies there are exactly this many
        metrics reports.

        This method assumes that all reports for the given config and name
        were successfully parsed.
        """
        entries = self._get_parsed_entries(
            config_uuid, report_name, expected_count
        )
        return [entry.parsed_report for entry in entries]

    def get_reports(
        self,
        config_uuid: str,
        report_name: str,
        expected_count: Optional[int] = None,
    ) -> Dict[int, ParsedReport]:
        """Returns a dict of parsed reports for a given UUID and report name.

        Optional parameter expected_count verifies there are exactly this many
        metrics reports.

        This method assumes there exists a unique report for each report number
        generated for the given config UUID and report name.
        """
        entries = self._get_parsed_entries(
            config_uuid, report_name, expected_count
        )

        parsed_reports = {}
        for entry in entries:
            asserts.assert_not_in(
                entry.report_number,
                parsed_reports,
                f"Found multiple reports with number {entry.report_number} for"
                f" config {config_uuid} and name {report_name}. This usually"
                " happens when a config is deactivated and reactivated."
                " Consider using get_reports_all() instead.",
            )
            parsed_reports[entry.report_number] = entry.parsed_report

        # Standard dicts preserve insertion order (Python 3.7+), ensuring
        # callers can iterate over the returned reports deterministically.
        return dict(sorted(parsed_reports.items()))

    def get_report(
        self, config_uuid: str, report_name: str, report_number: int
    ) -> ParsedReport:
        """Returns a specific report based on config UUID, name, and report number.

        This method assumes there exists a unique report for the given config
        UUID, report name, and report number.
        """
        entries = self.reports[config_uuid][report_name]
        matching = [e for e in entries if e.report_number == report_number]

        asserts.assert_not_equal(
            len(matching),
            0,
            f"Report {report_name} number {report_number} for config"
            f" {config_uuid} was not generated.",
        )
        asserts.assert_equal(
            len(matching),
            1,
            f"Found {len(matching)} reports with number {report_number} for"
            f" {report_name}.",
        )

        entry = matching[0]
        entry.assert_is_parsed(config_uuid, report_name)
        return entry.parsed_report

    def _get_parsed_entries(
        self,
        config_uuid: str,
        report_name: str,
        expected_count: Optional[int] = None,
    ) -> List[ReportEntry]:
        """Returns a list of parsed entries for a given config and name."""
        entries = self.reports[config_uuid][report_name]

        if expected_count is not None:
            asserts.assert_equal(
                len(entries),
                expected_count,
                f"Expected exactly {expected_count} reports for {report_name},"
                f" found {len(entries)}",
            )

        for entry in entries:
            entry.assert_is_parsed(config_uuid, report_name)

        return entries
