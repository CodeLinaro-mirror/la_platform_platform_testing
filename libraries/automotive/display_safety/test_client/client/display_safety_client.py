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

import logging
from typing import Any


class DisplaySafetyClientError(Exception):
  """
    Base exception for Display Safety client errors.
  """

  pass


class DisplaySafetyClient:
  """
    A client for the Display Safety test service using on-device harry_rpc_client.
  """

  _LOG_TAG = 'DisplaySafetyClient'
  _DEFAULT_HOST_PORT = '50051'
  _DEFAULT_DEVICE_PORT = '50051'

  _singleton_instance: 'DisplaySafetyClient' = None
  _is_singleton_initialized: bool = False

  def __new__(cls, *args, **kwargs):
    if cls._singleton_instance is None:
      cls._singleton_instance = super().__new__(cls)
    return cls._singleton_instance

  def __init__(
      self,
      device,
      host_port: str = _DEFAULT_HOST_PORT,
      device_port: str = _DEFAULT_DEVICE_PORT,
  ):
    self._device = device
    self._device_port = device_port
    self._server_address = f'127.0.0.1:{device_port}'
    self._is_singleton_initialized = True

  def __enter__(self):
    logging.info(
        f'{self._LOG_TAG}: Ready to send RPCs to {self._server_address}'
    )
    return self

  def __exit__(self, exc_type, exc_val, exc_tb):
    logging.info(f'{self._LOG_TAG}: Client context closed.')

  def _make_rpc_call(self, cmd_args: str) -> Any:
    """
      Executes a harry_rpc_client command on the target device via ADB.
      Returns 1 (StatusOk) on success to maintain compatibility with existing tests.
    """
    command = (
        f'harry_rpc_client --address {self._server_address} {cmd_args}'
    )
    logging.debug(f'{self._LOG_TAG}: Executing shell command: {command}')
    try:
      output = self._device.adb.execute_shell_command(command)
      logging.debug(f'{self._LOG_TAG}: Received output: {output}')
      if 'Successfully sent request.' in output:
        return 1
      err_msg = (
          f'harry_rpc_client command "{command}" failed to publish. '
          f'Unexpected output: {output}'
      )
      logging.error(f'{self._LOG_TAG}: {err_msg}')
      raise DisplaySafetyClientError(err_msg)
    except DisplaySafetyClientError:
      raise
    except Exception as e:
      stdout = getattr(e, 'stdout', '')
      stderr = getattr(e, 'stderr', '')
      retcode = getattr(e, 'retcode', 'unknown')
      err_msg = (
          f'harry_rpc_client command "{command}" failed to publish.\n'
          f'Return code: {retcode}\n'
          f'stdout: {stdout}\n'
          f'stderr: {stderr}\n'
          f'Exception details: {e}'
      )
      logging.error(f'{self._LOG_TAG}: {err_msg}')
      raise DisplaySafetyClientError(err_msg) from e

  def post_vehicle_speed(self, topic: str, value: float) -> Any:
    return self._make_rpc_call(f'speed {value}')

  def post_telltale_status(self, topic: str, is_on: bool) -> Any:
    alert_str = 'true' if is_on else 'false'
    return self._make_rpc_call(f'telltale {topic} {alert_str}')

  def post_current_gear(self, topic: str, gear_value: str) -> Any:
    return self._make_rpc_call(f'gear {gear_value}')

  def post_tire_pressure(self, topic: str, value: int) -> Any:
    return self._make_rpc_call(f'tire-pressure {topic} {int(value)}')

  def post_engine_rpm(self, topic: str, value: int) -> Any:
    return self._make_rpc_call(f'engine-rpm {int(value)}')

  def move_buggy(self, x: float | int, y: float | int) -> Any:
    """Moves the buggy overlay to the given coordinates."""
    return self._make_rpc_call(f'move-buggy -x {int(x)} -y {int(y)}')
