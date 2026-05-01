import json
import logging
import time
from dataclasses import dataclass
from mobly.controllers.android_device import AndroidDevice

_LOG = logging.getLogger(__name__)

_REQUIRED_SCREEN_SIZES = [(1920, 1080), (3840, 2160)]

@dataclass(frozen=True)
class VkmsPreset:
    preset_name: str
    default_resolution: tuple[int, int]
    default_refresh_rate: float

@dataclass(frozen=True)
class VkmsScreen:
    preset_name: str
    enabled: str

@dataclass(frozen=True)
class VkmsConnectorStatus:
    display_name: str
    is_connected: bool

class VkmsController:
    """Controller for VKMS operations on the host."""

    def __init__(self, dut: AndroidDevice):
        self._dut = dut
        self._vkms_screens = self._query_vkms_screens()

    def _query_vkms_screens(self) -> list[VkmsScreen]:
        presets = self._get_vkms_presets()
        if not presets:
            raise RuntimeError("Failed to query VKMS presets or none available.")

        screens = []

        # Select default screen as the first screen in eDP connector type
        edp_presets = presets.get("eDP", [])
        if not edp_presets:
            raise RuntimeError("No presets found for eDP connector type.")

        default_preset = edp_presets[0]
        default_name = default_preset.preset_name
        screens.append(VkmsScreen(preset_name=default_name, enabled="true"))

        # Query additional screens based on required sizes
        for size in _REQUIRED_SCREEN_SIZES:
            preset_name = self._get_preset_name_for_size(presets, size, default_name)
            screens.append(VkmsScreen(preset_name=preset_name, enabled="false"))

        return screens

    def _get_preset_name_for_size(
        self,
        presets: dict[str, list[VkmsPreset]],
        size: tuple[int, int],
        default_name: str
    ) -> str:
        for type_presets in presets.values():
            for preset in type_presets:
                if preset.default_resolution == size and preset.preset_name != default_name:
                    return preset.preset_name
        raise RuntimeError(f"No matching preset found for required size: {size}")

    def setup_if_needed(self):
        """Sets up VKMS if not already set up. Returns True if a reboot was triggered."""
        try:
            connectors = self._get_vkms_connector_statuses()
        except Exception as e:
            _LOG.info(f"Failed to get VKMS connector statuses: {e}")
            connectors = None

        if connectors is None:
            _LOG.info("VKMS not available or vkms_controller missing.")
            return

        # Check if all required displays are already set up
        display_names = {connector.display_name for connector in connectors.values()}
        if all(screen.preset_name in display_names for screen in self._vkms_screens):
            _LOG.info("VKMS already setup")
            return

        _LOG.info("Setting up VKMS, device will reboot...")
        args = " ".join(
            [f"--screen=name={s.preset_name},enabled={s.enabled}" for s in self._vkms_screens]
        )

        self._dut.adb.shell(f"vkms_controller setup {args}")
        self._dut.adb.shell("stop")
        self._dut.adb.shell("setprop sys.boot_completed 0")
        self._dut.adb.shell("start")
        self._dut.wait_for_boot_completion()

    def teardown(self):
        """Teardown VKMS."""
        try:
            self._dut.adb.shell("vkms_controller reset")
        except Exception as e:
            _LOG.info(f"vkms_controller reset command exited: {e}")

    def _get_vkms_connector_statuses(self) -> dict[int, VkmsConnectorStatus]:
        output = self._dut.adb.shell("vkms_controller list-displays --json")
        if isinstance(output, bytes):
            output = output.decode('utf-8')
        data = json.loads(output)
        return {
            int(k): VkmsConnectorStatus(
                display_name=v.get("display_name", None),
                is_connected=v.get("status") == "Connected"
            )
            for k, v in data.get("displays", {}).items()
        }

    def _get_vkms_presets(self) -> dict[str, list[VkmsPreset]]:
        output = self._dut.adb.shell("vkms_controller list-presets --json")
        if isinstance(output, bytes):
            output = output.decode('utf-8')
        data = json.loads(output)

        presets = {}
        for connector, list_of_presets in data.items():
            presets[connector] = [
                VkmsPreset(
                    preset_name=p["preset_name"],
                    default_resolution=tuple(map(int, p["default_resolution"].split("x"))),
                    default_refresh_rate=float(p["default_refresh_rate"])
                )
                for p in list_of_presets
            ]
        return presets
