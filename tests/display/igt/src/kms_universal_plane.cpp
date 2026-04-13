/*
 * Copyright (C) 2026 The Android Open Source Project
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

#include <cstdlib>

#include "include/igt_test_helper.h"

namespace igt {
namespace {

/**
 * TEST: kms universal plane
 * Category: Display
 * Description: Validates the Universal Plane API for unified control over all hardware planes
 * Functionality: kms_plane
 */

class KmsUniversalPlaneTests : public ::testing::Test,
                               public IgtTestHelper {
public:
  KmsUniversalPlaneTests() : IgtTestHelper("kms_universal_plane") {}
};

TEST_F(KmsUniversalPlaneTests, TestUniversalPlane) {
  std::string desc = "Validates the Universal Plane API for unified control over all hardware planes";
  std::string rationale = "foundation of modern display compositing";
  runTest(desc, rationale);
}

} // namespace
} // namespace igt
