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
 * TEST: kms explicit fence multiplane
 * Category: Display
 * Description: Test explicit fencing with multiple planes and mixed fence states
 * Mega feature: General Display Features
 */

class KmsExplicitFenceTests : public ::testing::TestWithParam<IgtSubtestParams>,
                        public IgtTestHelper {
public:
  KmsExplicitFenceTests() : IgtTestHelper("kms_explicit_fence") {}
};

IgtSubtestParams subtests[] = {
    // Fundamental Validation tests.
    {.name = "multiplane-atomic-fence-wait",
     .desc = "Test atomic commit with 3 planes (1 primary, 2 overlay) "
	     "where 2 planes have signaled fences and 1 plane has an "
	     "unsignaled fence. Validates that display does not update "
	     "any plane until all fences are signaled",
     .rationale = "explicit fence"},
};

TEST_P(KmsExplicitFenceTests, RunSubTests) { runSubTest(GetParam()); }

INSTANTIATE_TEST_SUITE_P(KmsExplicitFenceTests, KmsExplicitFenceTests,
                         ::testing::ValuesIn(subtests),
                         IgtTestHelper::generateGTestName);

} // namespace
} // namespace igt
