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
 * TEST: kms cursor crc
 * Category: Display
 * Description: Pixel-perfect validation of cursor rendering using hardware CRC
 * Functionality: cursor
 */

class KmsCursorCrcTests : public ::testing::Test,
                          public IgtTestHelper {
public:
  KmsCursorCrcTests() : IgtTestHelper("kms_cursor_crc") {}
};

TEST_F(KmsCursorCrcTests, TestCursorCrc) {
  std::string desc = "Pixel-perfect validation of cursor rendering using hardware CRC";
  std::string rationale = "flickering or broken cursor is a P0 issue";
  runTest(desc, rationale);
}

} // namespace
} // namespace igt
