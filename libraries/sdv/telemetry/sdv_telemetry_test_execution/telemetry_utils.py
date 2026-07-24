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

from android.hardware.automotive.vehicle import VehiclePropertyStatus_pb2
from android.hardware.automotive.vehicle import VehiclePropValue_pb2
from google.protobuf import any_pb2
from google.protobuf import api_pb2
from google.protobuf import descriptor_pb2
from google.protobuf import duration_pb2
from google.protobuf import empty_pb2
from google.protobuf import field_mask_pb2
from google.protobuf import source_context_pb2
from google.protobuf import struct_pb2
from google.protobuf import text_format
from google.protobuf import timestamp_pb2
from google.protobuf import type_pb2
from google.protobuf import wrappers_pb2
from google.protobuf.descriptor_pb2 import FileDescriptorProto
from google.protobuf.descriptor_pool import DescriptorPool
from google.protobuf.message_factory import GetMessageClass
from system.software_defined_vehicle.telemetry.proto.metrics_configuration.metrics_configuration_pb2 import MetricsConfig
from system.software_defined_vehicle.telemetry.proto.metrics_configuration.metrics_configuration_pb2 import MetricsReport

WELL_KNOWN_DESCRIPTORS = [
    descriptor_pb2.DESCRIPTOR,
    any_pb2.DESCRIPTOR,
    api_pb2.DESCRIPTOR,
    duration_pb2.DESCRIPTOR,
    empty_pb2.DESCRIPTOR,
    field_mask_pb2.DESCRIPTOR,
    source_context_pb2.DESCRIPTOR,
    struct_pb2.DESCRIPTOR,
    timestamp_pb2.DESCRIPTOR,
    type_pb2.DESCRIPTOR,
    wrappers_pb2.DESCRIPTOR,
    VehiclePropValue_pb2.DESCRIPTOR,
    VehiclePropertyStatus_pb2.DESCRIPTOR,
]


def shlex_join(args: List[str]) -> str:
    """Replicates shlex.join from Python, which is only available from Python 3.8."""
    return ' '.join([shlex.quote(arg) for arg in args])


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

    for desc in WELL_KNOWN_DESCRIPTORS:
        file_proto = FileDescriptorProto()
        desc.CopyToProto(file_proto)
        descriptor_pool.Add(file_proto)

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
