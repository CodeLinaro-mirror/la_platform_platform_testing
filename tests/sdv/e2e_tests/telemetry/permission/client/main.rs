// Copyright (C) 2026 The Android Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

//! Minimal Rust client to verify Telemetry Service permission enforcement directly via AIDL.

use google_sdv_telemetry::aidl::google::sdv::telemetry::ITelemetryService::ITelemetryService;
use log::LevelFilter;
use log::info;
use std::io::Write;

const TELEMETRY_SERVICE_NAME: &str = "google.sdv.telemetry.ITelemetryService/default";
const EXIT_CODE_SUCCESS: i32 = 0;
const EXIT_CODE_SECURITY_DENIED: i32 = 1;
const EXIT_CODE_GENERIC_ERROR: i32 = 2;

const LOG_TAG: &str = "SdvTelemetryPermTest";

fn main() -> binder::Result<()> {
    logger::init(
        logger::Config::default().with_tag_on_device(LOG_TAG).with_max_level(LevelFilter::Trace),
    );

    binder::ProcessState::start_thread_pool();

    info!("Connecting directly to ITelemetryService via Binder");
    let service = binder::get_interface::<dyn ITelemetryService>(TELEMETRY_SERVICE_NAME)?;

    info!("Invoking removeAllMetricsConfigs(0) to verify permission check");
    match service.removeAllMetricsConfigs(0) {
        Ok(()) => {
            info!("Successfully executed removeAllMetricsConfigs with permission");
            let _ = std::io::stdout().flush();
            std::process::exit(EXIT_CODE_SUCCESS);
        }
        Err(status) => {
            info!("removeAllMetricsConfigs failed: {status:?}");
            if status.exception_code() == binder::ExceptionCode::SECURITY {
                let _ = std::io::stdout().flush();
                std::process::exit(EXIT_CODE_SECURITY_DENIED);
            } else {
                let _ = std::io::stderr().flush();
                std::process::exit(EXIT_CODE_GENERIC_ERROR);
            }
        }
    }
}
