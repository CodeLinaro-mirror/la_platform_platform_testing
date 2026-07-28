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

"""SDV CommStack Test common functions."""

import ast
import logging
import re
import time
from typing import Dict, List

from mobly import asserts
import numpy as np
from sdv_perf_dashboard import crystalball_exporter
from sdv_perfetto import perfetto_trace_processor

LATENCY_METRIC_POSTFIX = '#latency'
BUILT_IN_METRICS_POSTFIX = '#built_in_metrics'
COMM_STACK_PUB_COMMAND = (
    '/system/bin/sdv_comms_client_rs publish --instance-name publisher'
    ' --service-unit-name publication --message-size {} --quantity {}'
    ' --interval-msec {}'
)
PUBLISHER_QUANTITY = [1000, 200, 100, 40, 20]  # Message quantity for publisher
SUBSCRIBER_QUANTITY = [
    100,
    20,
    10,
    4,
    2,
]  # Message quantity for each subscriber
QUANTITY_LOCAL_PERF = [
    1000,
    10000,
    100000,
    1000000,
]  # Message Quantity for local perf
QUANTITY_PING_PONG = [100, 1000, 10000]  # Message quantity for ping pong
INTERVAL_MSEC = [10, 50, 100, 250, 500]  # Message interval for publisher
MESSAGE_SIZE = [1024, 3096, 10240, 32768]  # Message size for publisher
COMM_STACK_PUB_EXPECTED_RESULT = """
{{
    "Status":"Ok",
    "Result":{{
        "publisher_fqin":"instance\\d+:google.sdv.comms.CommsClientApp/publisher",
        "duration_msec":\\d+,
        "messages_written":{}
    }}
}}
"""
COMM_STACK_SUB_COMMAND = (
    '/system/bin/sdv_comms_client_rs subscribe --instance-name subscriber'
    ' --service-unit-name publication --quantity {}'
)
COMM_STACK_SUB_EXPECTED_RESULT = """
{{
    "Status":"Ok",
    "Result":{{
        "duration_msec":\\d+,
        "messages_read":{},
        "messages_missed":0,
        "messages_corrupted":0,
        "messages_out_of_order":0,
        "first_message":\\d+
    }}
}}
"""
LAST_MESSAGE_COMMAND = (
    '/system/bin/sdv_comms_client_rs get-last-message  --instance-name'
    ' instantreader --service-unit-name publication'
)
LAST_MESSAGE_EXPECTED_RESULT = """
    {{
        "Status":"Ok",
        "Result":{{
            "duration_msec":\\d+,
            "message_size":{},
            "message":\\[\\s*(\\d+,\\s*)*\\d+\\s*\\]
        }}
    }}
"""
LOCAL_PERF_COMMAND = (
    '/system/bin/sdv_comms_client_rs local-perf-test'
    ' --message-size={} --quantity={}'
)
LOCAL_PERF_EXPECTED_RESULT = """
    {{
        "Status":"Ok",
        "Result":{{
            "total_duration_msec":\\d+,
            "total_messages":{},
            "total_bytes":{},
            "avg_read_write_msg_nsec":\\d+,
            "avg_read_write_mbps":\\d+
        }}
    }}
"""

PING_PONG_SERVER_COMMAND = (
    '/system/bin/sdv_comms_client_rs ping-pong-server'
    ' --instance-name pingpongserver-messagesize{}-quantity{}'
    ' --service-unit-name pingpong-messagesize{}-quantity{}'
)
PING_PONG_CLIENT_COMMAND = (
    '/system/bin/sdv_comms_client_rs ping-pong-client'
    ' --instance-name pingpongclient-messagesize{}-quantity{}'
    ' --service-unit-name pingpong-messagesize{}-quantity{}'
    ' --quantity {}'
    ' --message-size={}'
)
PING_PONG_EXPECTED_SERVER_RESULT = """{{"Status":"Ok","Result":{{"total_duration_msec":\\d+,"messages_processed":{}}}}}"""
PING_PONG_EXPECTED_CLIENT_RESULT = """
    {{
        "Status":"Ok",
        "Result":{{
            "total_duration_msec":\\d+,
            "message_size": {},
            "messages_processed":{},
            "min_round_trip_time_usec":\\d+,
            "max_round_trip_time_usec":\\d+,
            "avg_round_trip_time_usec":\\d+,
            "total_round_trip_time_usec":\\d+,
            "total_transmitted_bytes":{}
        }}
    }}
"""

QUERY_COMMAND = """
  WITH subscriber_events AS (
    SELECT
        s.ts AS sub_msg_ts
    FROM slice s
    WHERE s.name LIKE '%subscriber::message%'
  ),
  publisher_messages AS (
      SELECT
          ts AS pub_msg_ts
      FROM slice
      WHERE name LIKE '%publisher::write_messages%'
  )
  SELECT
      se.sub_msg_ts,
      (
          SELECT MAX(pm.pub_msg_ts)
          FROM publisher_messages pm
          WHERE pm.pub_msg_ts < se.sub_msg_ts -- Closest publisher message before subscriber message
      ) AS pub_msg_ts,
      se.sub_msg_ts - (
          SELECT MAX(pm.pub_msg_ts)
          FROM publisher_messages pm
          WHERE pm.pub_msg_ts < se.sub_msg_ts
      ) AS latency
  FROM subscriber_events se
  ORDER BY se.sub_msg_ts;
  """


def wait_for_condition(
    condition_checker,
    expected_result,
    timeout=30,
    poll_interval=1,
    error_message='Condition not met within timeout',
):
    """Args:

    condition_checker: A function that caller provides.
    expected_result: A string that the condition_checker should match.
    timeout: The maximum amount of time to wait for the condition to be met.
    poll_interval: The interval at which to check the condition.
    error_message: The error message to display if the condition is not met.
    """
    deadline = time.perf_counter() + timeout
    while time.perf_counter() < deadline:
        result = condition_checker()
        if is_log_matching(expected_result, result):
            return True
        time.sleep(poll_interval)
    asserts.fail(
        f'{error_message}: Expected "{expected_result}", but got'
        f' "{condition_checker()}"'
    )


def is_log_matching(expected_log, actual_log):
    match = re.search(expected_log, actual_log, re.VERBOSE)
    return match is not None


def percentiles(
    data: List[int], percentile_values: List[int]
) -> dict[int, int]:
    asserts.assert_not_equal(data, [], 'Data is empty')
    asserts.assert_not_equal(percentile_values, [], 'Percentiles is empty')
    result = {}
    data_np = np.array(data)
    for p in percentile_values:
        asserts.assert_greater_equal(
            p, 50, 'Percentile value should be greater than 50'
        )
        asserts.assert_less(p, 100, 'Percentile value should be less than 100')
        result[str(p)] = np.percentile(data_np, int(p))
    return result


def get_latency_data(
    trace_processor: perfetto_trace_processor.PerfettoTraceProcessor,
) -> list[int]:
    results = trace_processor.query(QUERY_COMMAND)
    latency_data = [r.latency for r in results]
    return latency_data


def list_to_dict_for_crystalball(
    latency_data: list[int], num_subscribers_multiplier: int = 1
) -> dict[str, int]:
    """Converts a list of latency data to a dictionary for CrystalBall export.

    This function calculates the min, max, avg, 90th, 95th, and 99th percentile
    latencies for each combination of message size, publisher quantity, and
    interval.

    Args:
        latency_data: List of latency data.
        num_subscribers_multiplier: Multiplier for subscriber-based scenarios.

    Returns:
        Dictionary of latency metrics for CrystalBall export.
    """
    metrics = {}
    for val in range(len(PUBLISHER_QUANTITY)):
        publisher_quantity = PUBLISHER_QUANTITY[val]
        subscriber_quantity = SUBSCRIBER_QUANTITY[val]
        total_subscriber_quantity = (
            subscriber_quantity * num_subscribers_multiplier
        )
        interval = INTERVAL_MSEC[val]
        for message_size in MESSAGE_SIZE:
            subscriber_latencies = []
            percentiles_metrics = {}
            if len(latency_data) >= total_subscriber_quantity:
                subscriber_latencies = [
                    latency_data.pop(0)
                    for _ in range(total_subscriber_quantity)
                ]
                subscriber_latencies = [
                    x for x in subscriber_latencies if x is not None
                ]
                if not subscriber_latencies:
                    logging.warning(
                        'All latency data is None for group'
                        f' {subscriber_quantity}'
                    )
                    continue
                percentiles_metrics = percentiles(
                    subscriber_latencies, [90, 95, 99]
                )
            else:
                logging.warning(
                    f'Not enough latency data for group {subscriber_quantity}'
                )
                continue

            if subscriber_latencies:
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_min'
                ] = min(subscriber_latencies)
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_max'
                ] = max(subscriber_latencies)
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_avg'
                ] = sum(subscriber_latencies) / len(subscriber_latencies)
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_90'
                ] = percentiles_metrics['90']
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_95'
                ] = percentiles_metrics['95']
                metrics[
                    f'Interval{interval}_messagesize{message_size}_quantity{publisher_quantity}_latency_99'
                ] = percentiles_metrics['99']
    return metrics


def export_performance_metrics(
    trace_file_path: str,
    output_dir: str,
    metrics_name: str,
    built_in_metrics_name: str,
    num_subscribers_multiplier: int = 1,
):
    """Exports performance metrics from a Perfetto trace file to CrystalBall.

    This function processes a Perfetto trace file to extract latency data,
    calculates percentiles and min/max/avg latencies, and exports them to
    CrystalBall. It also exports built-in Android CPU and memory metrics.

    Args:
        trace_file_path: Path to the Perfetto trace file.
        output_dir: Directory where CrystalBall output files will be saved.
        metrics_name: Name used for custom latency metrics.
        built_in_metrics_name: Name used for built-in Android metrics.
        num_subscribers_multiplier: Multiplier for subscriber-based scenarios.
    """
    logging.info(f'trace_file_path: {trace_file_path}')
    trace_processor = perfetto_trace_processor.PerfettoTraceProcessor(
        trace_file_path
    )
    metrics = list_to_dict_for_crystalball(
        get_latency_data(trace_processor), num_subscribers_multiplier
    )
    crystalball_exporter.export_to_crystalball(
        data={metrics_name: metrics},
        output_dir=output_dir,
        test_name=metrics_name,
        omit_base_name=False,
    )
    trace_processor.export_built_in_metrics_to_crystalball(
        metric_names=['android_cpu', 'android_mem'],
        output_dir=output_dir,
        test_name=built_in_metrics_name,
        omit_base_name=False,
    )


# Topic-based ping-pong command templates
RS_TOPIC_PING_PONG_SERVER_COMMAND = (
    '/system/bin/sdv_comms_client_rs ping-pong-server --instance-name'
    ' pingpongserver-messagesize{message_size}-quantity{quantity}'
    ' --service-unit-name pingpong-messagesize{message_size}-quantity{quantity}'
    ' --topic {topic} --quantity {quantity}'
)
RS_TOPIC_PING_PONG_CLIENT_COMMAND = (
    '/system/bin/sdv_comms_client_rs ping-pong-client --instance-name'
    ' pingpongclient-messagesize{message_size}-quantity{quantity}'
    ' --service-unit-name pingpong-messagesize{message_size}-quantity{quantity}'
    ' --topic {topic} --quantity {quantity} --message-size={message_size}'
    ' --interval-msec 0'
)

CPP_TOPIC_PING_PONG_SERVER_COMMAND = (
    '/system/bin/sdv_comms_client_cpp server'
    ' --topic {topic}'
    ' --quantity {quantity}'
    ' --message_size {message_size}'
)
CPP_TOPIC_PING_PONG_CLIENT_COMMAND = (
    '/system/bin/sdv_comms_client_cpp client'
    ' --topic {topic}'
    ' --quantity {quantity}'
    ' --message_size {message_size}'
)


def run_topic_ping_pong_test(
    server_device,
    client_device,
    client_cmd_template: str,
    server_cmd_template: str,
    topic_name: str,
    metric_prefix: str,
) -> Dict[str, int]:
    """Runs topic-based ping-pong latency test between server and client devices."""
    metrics = {}
    quantity = 1000
    for message_size in [1024, 512 * 1024]:
        client_cmd = client_cmd_template.format(
            message_size=message_size,
            quantity=quantity,
            topic=topic_name,
        )
        client_cmd_tmp_file_path = (
            client_device.execute_shell_command_in_subprocess_log(client_cmd)
        )
        time.sleep(5)

        server_cmd = server_cmd_template.format(
            message_size=message_size,
            quantity=quantity,
            topic=topic_name,
        )
        try:
            server_cmd_result = server_device.execute_shell_command(server_cmd)
        except Exception as e:
            client_log = client_device.read_file(client_cmd_tmp_file_path)
            logging.error(f'Server failed. Client log:\n{client_log}')
            raise Exception(f'Server failed. Client log: {client_log}') from e

        server_expected = PING_PONG_EXPECTED_SERVER_RESULT.format(quantity)
        asserts.assert_true(
            is_log_matching(server_expected, server_cmd_result),
            f'Expected result: {server_expected} \n matching failed'
            f' with actual result: {server_cmd_result} \n command was:'
            f' {server_cmd}',
        )
        client_expected = PING_PONG_EXPECTED_CLIENT_RESULT.format(
            message_size, quantity, message_size * quantity
        )
        wait_for_condition(
            lambda: client_device.read_file(client_cmd_tmp_file_path),
            client_expected,
            error_message=(
                f'Condition not met within timeout. Command was {client_cmd}'
            ),
        )

        try:
            client_cmd_result = client_device.read_file(
                client_cmd_tmp_file_path
            )
            # Extract the JSON substring from client command output before parsing
            # with ast.literal_eval. This ensures C++ topic ping-pong client output,
            # which includes stdout logging lines before the JSON result, is parsed
            # correctly.
            json_match = re.search(
                r'\{.*"Status".*\}', client_cmd_result, re.DOTALL
            )
            raw_json = (
                json_match.group(0) if json_match else client_cmd_result.strip()
            )
            result_ping_pong_latency = ast.literal_eval(raw_json)

            def _parse_result_to_metrics(suffix_key: str) -> None:
                full_metric_key = f'{metric_prefix}_messagesize{message_size}_quantity{quantity}_{suffix_key}'
                metrics[full_metric_key] = result_ping_pong_latency['Result'][
                    suffix_key
                ]

            _parse_result_to_metrics('min_round_trip_time_usec')
            _parse_result_to_metrics('max_round_trip_time_usec')
            _parse_result_to_metrics('avg_round_trip_time_usec')
        except (ValueError, SyntaxError, KeyError) as e:
            logging.error(
                f'Failed to parse result from: {client_cmd_result.strip()},'
                f' error: {e}'
            )
            continue
    return metrics
