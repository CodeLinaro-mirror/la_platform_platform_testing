
/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
#include <gtest/gtest.h>
#include <log/log.h>

#include <string>

#include "hwc_tester.h"
#include "vkms_tester.h"

namespace {

using VkmsTester = cuttlefish::vkms_controller::VkmsTester;
using MonitorName = cuttlefish::vkms_controller::MonitorName;
using EdpMonitorName = cuttlefish::vkms_controller::EdpMonitorName;

class VkmsWritebackTest : public ::testing::Test {
 protected:
  void SetUp() override {
    auto builder = VkmsTester::VkmsConnectorBuilder::create();
    builder.withType(VkmsTester::ConnectorType::keDP)
        .withMonitor(MonitorName(EdpMonitorName::REDRIX));
    mVkmsTester = VkmsTester::CreateWithBuilders({std::move(builder)});
    ASSERT_TRUE(mVkmsTester) << "Failed to create VkmsTester";

    // Create HwcTester after VkmsTester is successfully initialized
    mHwcTester = std::make_unique<hcct::HwcTester>();
    if (!mHwcTester) {
      // Clean up VkmsTester if HwcTester creation fails
      mVkmsTester.reset();
      FAIL() << "Failed to create HwcTester";
    }
  }

  void TearDown() override {
    mHwcTester.reset();
    mVkmsTester.reset();
  }

  std::unique_ptr<VkmsTester> mVkmsTester;
  std::unique_ptr<hcct::HwcTester> mHwcTester;
};

TEST_F(VkmsWritebackTest, SimpleSolidColorReadback) {
  for (const libhwc_aidl_test::DisplayWrapper& display :
       mHwcTester->GetDisplays()) {
    auto readbackBuffer = mHwcTester->SetReadbackBufferToDisplaySize(display);
    ASSERT_TRUE(readbackBuffer.has_value())
        << "Failed to set readback buffer for display "
        << display.getDisplayId();

    std::vector<Color> expectedColors = mHwcTester->CreateColorVector(
        display.getDisplayId(), libhwc_aidl_test::RED);
    mHwcTester->DrawColorVectorToDisplay(display.getDisplayId(),
                                         expectedColors);

    EXPECT_NO_FATAL_FAILURE(
        readbackBuffer.value().checkReadbackBuffer(expectedColors, true));
  }
}

TEST_F(VkmsWritebackTest, FlipTest) {
  for (const libhwc_aidl_test::DisplayWrapper& display :
       mHwcTester->GetDisplays()) {
    std::vector<Color> expectedRed = mHwcTester->CreateColorVector(
        display.getDisplayId(), libhwc_aidl_test::RED);
    Color greenColor = {0.0f, 1.0f, 0.0f, 1.0f};
    std::vector<Color> expectedGreen = mHwcTester->CreateColorVector(
        display.getDisplayId(), greenColor);

    for (int i = 0; i < 10; ++i) {
      auto readbackBuffer = mHwcTester->SetReadbackBufferToDisplaySize(display);
      ASSERT_TRUE(readbackBuffer.has_value())
          << "Failed to set readback buffer for display "
          << display.getDisplayId();

      if (i % 2 == 0) {
        mHwcTester->DrawColorVectorToDisplay(display.getDisplayId(), expectedRed);
        EXPECT_NO_FATAL_FAILURE(
            readbackBuffer.value().checkReadbackBuffer(expectedRed, true));
      } else {
        mHwcTester->DrawColorVectorToDisplay(display.getDisplayId(), expectedGreen);
        EXPECT_NO_FATAL_FAILURE(
            readbackBuffer.value().checkReadbackBuffer(expectedGreen, true));
      }
    }
  }
}

}  // namespace
