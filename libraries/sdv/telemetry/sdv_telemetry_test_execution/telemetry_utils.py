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

from pathlib import Path
import re
import shlex
from typing import Any, List, Optional

from google.protobuf import text_format
from google.protobuf.descriptor_pool import DescriptorPool
from google.protobuf.message_factory import GetMessageClass
from system.software_defined_vehicle.telemetry.proto.metrics_configuration.metrics_configuration_pb2 import MetricsConfig
from system.software_defined_vehicle.telemetry.proto.metrics_configuration.metrics_configuration_pb2 import MetricsReport


def shlex_join(args: List[str]) -> str:
    """Replicates shlex.join from Python, which is only available from Python 3.8."""
    return ' '.join([shlex.quote(arg) for arg in args])


def get_report_file_pattern(
    config_uuid: Optional[str] = None,
    report_name: Optional[str] = None,
    report_number: Optional[int] = None,
):
    """Returns a regex pattern for matching report files."""
    uuid = '.*' if config_uuid is None else re.escape(config_uuid)
    name = '.*' if report_name is None else re.escape(report_name)
    num = '.*' if report_number is None else re.escape(str(report_number))

    return f'^{uuid}_{name}_{num}_.*\\.pb$'


def parse_binary_report(file_path):
    """Parses a binary protobuf message from a file."""
    try:
        with open(file_path, 'rb') as f:
            binary_data = f.read()
            message = MetricsReport()
            message.ParseFromString(binary_data)
            return message
    except FileNotFoundError:
        print(f'Error: File not found: {file_path}')
        return None
    except Exception as e:
        print(f'Error parsing protobuf: {e}')
        return None


def parse_metrics_config(file_path: Path) -> MetricsConfig:
    """Parses a textproto `MetricsConfig` from a file."""
    return text_format.Parse(file_path.read_text(), MetricsConfig())


def parse_descriptor_protos(file_path: Path) -> Any:
    """Parses a textproto `MetricsConfig` and returns its descriptor protos."""
    return parse_metrics_config(file_path).descriptor_protos


def decode_report_payload(descriptor_protos, report):
    # Create a descriptor pool and add the file descriptors from the metrics config
    descriptor_pool = DescriptorPool()
    for descriptor_proto in descriptor_protos:
        descriptor_pool.Add(descriptor_proto)

    # Get the message type from the Any message
    message_type_url = report.report_data.type_url
    message_type_name = message_type_url.split('/')[-1]

    # Get the message descriptor from the pool
    message_descriptor = descriptor_pool.FindMessageTypeByName(
        message_type_name
    )

    # Create a dynamic message using the descriptor
    report_payload = GetMessageClass(message_descriptor)()

    # Unpack the Any message into the dynamic message
    report.report_data.Unpack(report_payload)
    return report_payload
